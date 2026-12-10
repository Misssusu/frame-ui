package com.shiwensoft.frame.aigc.service.impl;

import java.time.Duration;
import java.util.*;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.aigc.constant.AgentRunStatus;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiAutomationRunEntity;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.mapper.AiAutomationRunMapper;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.aigc.support.a2a.*;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

@Component
@RequiredArgsConstructor
public class AutomationRunner {

	private static final Duration CANCEL_POLL = Duration.ofSeconds(5);

	private static final int MAX_LOG_LINES = 50;

	private final AiAutomationRunMapper runs;

	private final AutomationArtifacts artifacts;

	private final AiSkillsService skills;

	private final ModelProvider models;

	private final AgentExecutionFacade agent;

	private final TransactionTemplate transactions;

	/** 心跳丢失时只重取尚未开始的记录。 */
	boolean recover(String id) {
		runs.interruptRunning(id, System.currentTimeMillis(), "执行节点中断，结果未确认");
		runs.recoverWaiting(id);
		var run = findRun(id);
		return run != null && "WAITING".equals(run.getStatus());
	}

	private AiAutomationRunEntity findRun(String id) {
		return runs.selectOne(Wrappers.<AiAutomationRunEntity>lambdaQuery().eq(AiAutomationRunEntity::getId, id));
	}

	boolean execute(String id) {
		var run = findRun(id);
		if (run == null || !"WAITING".equals(run.getStatus()))
			return false;
		String executor = run.getExecutor();
		String first = runs.firstPending(executor);
		String claim = UUID.randomUUID().toString();
		if (!id.equals(first))
			return true;
		try {
			if (runs.claim(id, claim) == 0)
				return false;
		}
		catch (DuplicateKeyException occupied) {
			return true;
		}
		long tenant = run.getTenantId();
		try {
			return TenantBroker.applyAs(tenant, unused -> executeClaimed(run, claim));
		}
		catch (RuntimeException error) {
			// 数据库无法确认终态或线程被关闭时，由调度器按持久化状态恢复。
			if (Thread.currentThread().isInterrupted()
					|| ExceptionUtil.getCausedBy(error, DataAccessException.class) != null)
				throw error;
			finish(id, claim, "FAILED", Objects.toString(error.getMessage(), "执行失败"));
			return false;
		}
	}

	private boolean executeClaimed(AiAutomationRunEntity run, String claim) {
		String id = run.getId();
		try {
			var ids = run.getSkills();
			List<Long> selected = ids.isEmpty() ? List.of() : Arrays.stream(ids.split(",")).map(Long::valueOf).toList();
			var enabled = skills.list(Wrappers.<AiSkillsEntity>lambdaQuery()
				.eq(AiSkillsEntity::getSkillEnabled, YesNoEnum.YES.getCode())
				.in(!selected.isEmpty(), AiSkillsEntity::getSkillId, selected));
			if (!selected.isEmpty() && selected.size() != enabled.size())
				throw new IllegalStateException("所选 Skill 已停用或不存在");
			var model = models.resolveRuntimeModel(null, ModelTypeEnums.CHAT);
			if (model == null)
				throw new IllegalStateException("默认聊天模型不可用");
			runs.recordModel(id, claim, model.getModelName());
			String instruction = "执行自动化任务，交付文件时在 outputs/" + id + "/ 下生成本轮文件并提供下载链接。";
			if (!selected.isEmpty()) {
				instruction += "本次任务指定使用 Skill："
						+ String.join("、", enabled.stream().map(AiSkillsEntity::getName).toList()) + "。";
			}
			var request = AgentExecutionRequest.builder()
				.scenario(AgentScenario.SUPER_AGENT)
				.contextId(id)
				.closeAfterTurn(true)
				.username(run.getExecutor())
				.model(model)
				.skills(enabled)
				.scenarioInstruction(instruction)
				.userPrompt(run.getPrompt())
				.build();
			var text = new StringBuilder();
			var log = new ArrayList<String>();
			var last = agent.execute(request, (path, bytes) -> {
				if (!path.startsWith(id + "/"))
					throw new IllegalArgumentException("文件不属于本次执行");
				String file = UUID.randomUUID().toString();
				artifacts.write(run.getTenantId(), id, file, bytes);
				if (!appendFile(id, claim, file, path.substring(id.length() + 1))) {
					artifacts.remove(run.getTenantId(), id, file);
					throw new IllegalStateException("执行记录已被回收");
				}
			}).doOnNext(event -> {
				if (event.type() == AgentEventType.STATUS && "AGENT_RUNNING".equals(event.content())) {
					if (runs.startRun(id, claim, System.currentTimeMillis()) != 1)
						throw new IllegalStateException("执行记录已被回收");
				}
				if (event.type() == AgentEventType.MESSAGE)
					text.append(event.content());
				if (event.type() == AgentEventType.MODEL_RETRY && log.size() < MAX_LOG_LINES)
					log.add(DateUtil.formatTime(new Date()) + StrUtil.SPACE + event.content());
			})
				// 取消可能由其他节点发起，只能通过数据库中的认领令牌感知。
				.takeUntilOther(Flux.interval(CANCEL_POLL, Schedulers.boundedElastic())
					.filter(tick -> !runs.holdsClaim(id, claim)))
				.blockLast();
			if (last == null || last.agentInfo() == null)
				finish(id, claim, "UNKNOWN", withLog("未收到执行终态", log));
			else if (AgentRunStatus.SUCCESS.getCode().equals(last.agentInfo().getStatus()))
				finish(id, claim, "SUCCESS", text.toString());
			else
				finish(id, claim, "FAILED", withLog(last.agentInfo().getError(), log));
			return false;
		}
		catch (AgentBusyException busy) {
			runs.releaseWaiting(id, claim);
			return true;
		}
	}

	/** 超时等失败只给出终态原因，附上期间的模型重试记录便于定位第三方模型问题。 */
	private static String withLog(String error, List<String> log) {
		return log.isEmpty() ? error : error + "\n\n执行日志：\n" + String.join(StrUtil.LF, log);
	}

	private boolean appendFile(String id, String claim, String file, String name) {
		return Boolean.TRUE.equals(transactions.execute(tx -> {
			var run = runs.lockFiles(id, claim);
			if (run == null)
				return false;
			var files = run.getFiles() == null ? JSONUtil.createArray() : JSONUtil.parseArray(run.getFiles());
			files.add(Map.of("id", file, "name", name));
			return runs.updateFiles(id, claim, files.toString()) == 1;
		}));
	}

	private void finish(String id, String claim, String status, String result) {
		runs.finish(id, claim, status, result, System.currentTimeMillis());
	}

}
