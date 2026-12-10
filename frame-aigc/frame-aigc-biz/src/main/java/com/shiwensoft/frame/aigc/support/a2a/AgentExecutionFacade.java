package com.shiwensoft.frame.aigc.support.a2a;

import cn.hutool.extra.servlet.JakartaServletUtil;
import com.shiwensoft.frame.aigc.entity.AiBillEntity;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.service.AiBillService;
import com.shiwensoft.frame.common.core.util.WebUtils;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.config.properties.A2aAgentProperties;
import com.shiwensoft.frame.aigc.constant.AgentRunStatus;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.util.NonWebTokenContextHolder;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import dev.langchain4j.model.output.TokenUsage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.util.HashMap;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static com.shiwensoft.frame.common.core.constant.CommonConstants.TENANT_ID;

/** 三个业务场景统一使用的 OpenCode 执行入口，保持原有事件及运行记录契约。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentExecutionFacade {

	private final A2aAgentProperties properties;

	private final AgentContextManager contextManager;

	private final AgentWorkspaceManager workspaceManager;

	private final AioAgentRuntime runtime;

	private final SkillAttachmentWorkspaceService attachmentWorkspaceService;

	private final ScenarioInstructionRenderer instructionRenderer;

	private final ModelProvider modelProvider;

	private final AiBillService billService;

	/**
	 * 捕获调用者身份，每次订阅异步准备工作区并执行一个 Agent 回合。 失败转换为 ERROR 和失败的 COMPLETED
	 * 事件；取消先请求远端停止，再按宽限时间回收容器。 上传和清理完成前保留用户占用，同用户重试返回忙碌事件。
	 * @param request 场景、业务上下文、模型及输入；无效请求返回失败事件
	 * @return 按执行顺序输出的事件流，取消订阅后不再向订阅者发送事件
	 */
	public Flux<AgentExecutionEvent> execute(AgentExecutionRequest request) {
		return execute(request, null);
	}

	/** 定时任务在释放工作区前归档本次执行目录中的文件。 */
	public Flux<AgentExecutionEvent> execute(AgentExecutionRequest request, BiConsumer<String, byte[]> archive) {
		long startedAt = System.currentTimeMillis();
		RequestAccess access = captureAccess(request);
		AgentExecutionRequest resolved;
		try {
			if (request == null || request.getScenario() == null) {
				throw new AgentExecutionException("Agent 执行场景不能为空");
			}
			if (StrUtil.isBlank(request.getContextId())) {
				throw new AgentExecutionException("Agent 业务上下文 ID 不能为空");
			}
			if (StrUtil.isBlank(access.username())) {
				throw new AgentExecutionException("无法确认 Agent 所属用户名");
			}
			AiModelEntity model = request.getModel() == null
					? modelProvider.resolveRuntimeModel(null, ModelTypeEnums.CHAT) : request.getModel();
			if (model == null || StrUtil.hasBlank(model.getModelName(), model.getBaseUrl(), model.getApiKey())) {
				throw new AgentExecutionException("所选模型不可用，请检查模型名、Base URL 和 API Key");
			}
			resolved = request.toBuilder().model(model).build();
		}
		catch (Exception error) {
			return failed(startedAt, error);
		}
		return Flux.defer(() -> {
			AtomicBoolean cancelled = new AtomicBoolean();
			AtomicReference<AgentExecutionContext> current = new AtomicReference<>();
			Flux<AgentExecutionEvent> execution = Flux.create(sink -> {
				sink.onCancel(() -> {
					cancelled.set(true);
					AgentExecutionContext context = current.getAndSet(null);
					if (context != null) {
						cancel(context);
					}
				});
				Schedulers.boundedElastic().schedule(() -> {
					AgentExecutionContext context = null;
					boolean success = false;
					try {
						if (cancelled.get()) {
							return;
						}
						Consumer<String> progress = phase -> {
							if (!cancelled.get()) {
								sink.next(AgentExecutionEvent.of(AgentEventType.STATUS, phase));
							}
						};
						progress.accept("SANDBOX_PREPARING");
						context = contextManager.acquire(resolved, access.username());
						current.set(context);
						if (cancelled.get()) {
							return;
						}
						AgentExecutionRequest executionRequest = resolved;
						contextManager.connect(context, executionRequest, progress);
						progress.accept("WORKSPACE_PREPARING");
						String instruction = prepareWorkspace(context, executionRequest, access);
						if (cancelled.get() || context.removed.get()) {
							return;
						}
						progress.accept("AGENT_RUNNING");
						if (cancelled.get() || context.removed.get()) {
							return;
						}
						context.client.prompt(context.conversationKey, instruction,
								sink::next, usage -> saveUsage(access, executionRequest, usage));
						if (archive != null) {
							runtime.archiveOutputs(context.worker, context.workspace, executionRequest.getContextId(), archive);
						}
						contextManager.finishTurn(context, executionRequest);
						success = true;
						sink.next(AgentExecutionEvent.terminal(AgentEventType.COMPLETED,
								context.agentInfo(AgentRunStatus.SUCCESS.getCode(), startedAt, null)));
					}
					catch (Exception error) {
						sink.error(error);
					}
					finally {
						// 清理阶段由本线程处理取消，防止迟到的回调回收已复用的 context。
						current.set(null);
						if (context != null) {
							if (!success || cancelled.get()) {
								contextManager.remove(context);
							}
							contextManager.release(context);
						}
						if (success) {
							sink.complete();
						}
					}
				});
			});
			// 覆盖整个回合的总时限，而不是收到一个分片就重置的空闲超时。
			return execution
				.takeUntilOther(reactor.core.publisher.Mono.delay(timeout(resolved))
					.flatMap(ignored -> reactor.core.publisher.Mono.error(new TimeoutException("Agent 执行超时"))))
				.onErrorResume(error -> archive != null && error instanceof AgentBusyException
						? Flux.error(error) : failed(startedAt, error));
		});
	}

	/**
	 * 异步删除当前用户的会话映射；会话正在执行时回收容器。 不等待清理完成，不删除用户持久工作区；缺少用户身份时不执行删除。
	 * @param conversationId 待删除的超级智能体业务会话 ID
	 */
	public void removeConversation(String conversationId) {
		String username = captureAccess(null).username();
		Schedulers.boundedElastic().schedule(() -> contextManager.removeConversation(conversationId, username));
	}

	public boolean isDockerAvailable() {
		return contextManager.isDockerAvailable();
	}

	public void replyQuestion(String id, java.util.List<java.util.List<String>> answers) throws Exception {
		var user = SecurityUtils.getUser();
		if (user == null || StrUtil.isBlank(user.getUsername()))
			throw new AgentExecutionException("请登录后回答问题");
		contextManager.replyQuestion(user.getUsername(), id, answers);
	}

	public byte[] download(String path) throws Exception {
		var user = SecurityUtils.getUser();
		if (user == null || StrUtil.isBlank(user.getUsername())) {
			throw new AgentExecutionException("请登录后下载文件");
		}
		return contextManager.download(user.getUsername(), path);
	}

	private void cancel(AgentExecutionContext context) {
		context.removed.set(true);
		Schedulers.boundedElastic().schedule(() -> {
			try {
				if (context.client != null) {
					context.client.cancel();
				}
			}
			catch (Exception ignored) {
				// 无 sessionId、连接中断或远端不响应时，下面的容器回收仍会终止执行。
			}
		});
		Schedulers.boundedElastic()
			.schedule(() -> contextManager.remove(context), properties.getCancelGracePeriod().toMillis(),
					TimeUnit.MILLISECONDS);
	}

	private Duration timeout(AgentExecutionRequest request) {
		if (request.getTimeout() != null) {
			return request.getTimeout();
		}
		A2aAgentProperties.ScenarioDefinition scenario = properties.getScenarios()
			.get(request.getScenario().getConfigKey());
		return scenario == null ? Duration.ofMinutes(10) : scenario.getPromptTimeout();
	}

	private String prepareWorkspace(AgentExecutionContext context, AgentExecutionRequest request, RequestAccess access)
			throws Exception {
		String previousToken = NonWebTokenContextHolder.getToken();
		Long previousTenant = TenantContextHolder.getTenantId();
		boolean previousSkip = TenantContextHolder.getTenantSkip();
		var previousSecurity = SecurityContextHolder.getContext();
		var currentSecurity = SecurityContextHolder.createEmptyContext();
		currentSecurity.setAuthentication(access.authentication());
		try {
			SecurityContextHolder.setContext(currentSecurity);
			NonWebTokenContextHolder.clear();
			if (StrUtil.isNotBlank(access.token())) {
				NonWebTokenContextHolder.setToken(access.token());
			}
			TenantContextHolder.clear();
			if (access.tenantId() != null) {
				TenantContextHolder.setTenantId(access.tenantId());
			}
			synchronized (context) {
				if (context.removed.get()) {
					throw new AgentExecutionException("Agent 会话已取消");
				}
				runtime.resetInput(context.worker, context.workspace);
				workspaceManager.prepareSkills(context, request.getSkills());
				attachmentWorkspaceService.transfer(request.getAttachments() == null
						? SkillAttachmentWorkspaceService.AttachmentSnapshot.empty() : request.getAttachments(),
						(path, bytes) -> runtime.uploadFiles(context.worker, context.workspace, java.util.Map.of(path, bytes)));
			}
			return instructionRenderer.render(request);
		}
		finally {
			SecurityContextHolder.setContext(previousSecurity);
			NonWebTokenContextHolder.clear();
			if (StrUtil.isNotBlank(previousToken)) {
				NonWebTokenContextHolder.setToken(previousToken);
			}
			TenantContextHolder.clear();
			if (previousTenant != null) {
				TenantContextHolder.setTenantId(previousTenant);
			}
			if (previousSkip) {
				TenantContextHolder.setTenantSkip();
			}
		}
	}

	private Flux<AgentExecutionEvent> failed(long startedAt, Throwable error) {
		String message = StrUtil.blankToDefault(error.getMessage(), "Agent 执行失败");
		AiMessageResultDTO.AgentInfo info = new AiMessageResultDTO.AgentInfo();
		info.setStatus(AgentRunStatus.FAILED.getCode());
		info.setEndTime(System.currentTimeMillis());
		info.setDurationMs(System.currentTimeMillis() - startedAt);
		info.setError(message);
		return Flux.just(AgentExecutionEvent.of(AgentEventType.ERROR, message),
				AgentExecutionEvent.terminal(AgentEventType.COMPLETED, info));
	}

	/** 用量已产生，账单写入失败只记录日志，不改变回合结果，与 ChatModelListener 的账单处理一致。 */
	private void saveUsage(RequestAccess access, AgentExecutionRequest request, OpenCodeAgentClient.ModelUsage usage) {
		var attributes = new HashMap<Object, Object>();
		attributes.put(TENANT_ID, access.tenantId());
		attributes.put(AiChatRecordEntity.Fields.username, access.username());
		attributes.put(AiChatRecordEntity.Fields.ip, access.ip());
		attributes.put(AiChatRecordEntity.Fields.recordId, request.getMessageKey());
		attributes.put(AiBillEntity.Fields.model, StrUtil.blankToDefault(usage.model(), request.getModel().getModelName()));
		attributes.put(AiBillEntity.Fields.reqid, usage.messageId());
		attributes.put(AiBillEntity.Fields.useTime, usage.durationMs());
		attributes.put(AiBillEntity.Fields.note, "OpenCode " + request.getContextId());
		try {
			billService.saveBill(attributes, new TokenUsage(usage.input(), usage.output(), usage.total()));
		}
		catch (RuntimeException error) {
			log.warn("OpenCode 用量账单保存失败, contextId={}, messageId={}", request.getContextId(), usage.messageId(), error);
		}
	}

	private RequestAccess captureAccess(AgentExecutionRequest request) {
		String token = SecurityUtils.getToken();
		if (StrUtil.isBlank(token)) {
			token = NonWebTokenContextHolder.getToken();
		}
		Long tenant = TenantContextHolder.getTenantId();
		var user = SecurityUtils.getUser();
		String username = user == null ? (request == null ? null : request.getUsername()) : user.getUsername();
		var servletRequest = WebUtils.getRequest();
		String ip = Objects.isNull(servletRequest) ? null : JakartaServletUtil.getClientIP(servletRequest);
		return new RequestAccess(token, tenant, username, ip, SecurityUtils.getAuthentication());
	}

	private record RequestAccess(String token, Long tenantId, String username, String ip, Authentication authentication) {
	}

}
