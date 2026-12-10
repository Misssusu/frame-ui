package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.support.flow.AiFlowAccessGuard;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.net.URLEncodeUtil;
import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.servlet.JakartaServletUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.admin.api.entity.SysUser;
import com.shiwensoft.frame.admin.api.feign.RemoteUserService;
import com.shiwensoft.frame.aigc.constant.AiResourceTypeEnum;
import com.shiwensoft.frame.aigc.dto.AiDatasetEntityDTO;
import com.shiwensoft.frame.aigc.dto.AiFlowDTO;
import com.shiwensoft.frame.aigc.dto.AiFlowExecuteDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetUserEntity;
import com.shiwensoft.frame.aigc.entity.AiFlowEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetUserMapper;
import com.shiwensoft.frame.aigc.mapper.AiFlowMapper;
import com.shiwensoft.frame.aigc.service.AiFlowService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.BlockingFlowOutputSink;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowOutputSink;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.SseFlowOutputSink;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowDSLDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowEvent;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiFlowExecuteResult;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiParamDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiSubFlowNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.processor.AiFlowProcessor;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.core.util.WebUtils;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * AI流程服务实现类
 * <p>
 * 管理和执行AI工作流 支持流式和非流式执行模式 提供流程复制和导出功能
 *
 * @author frame
 * @date 2026-04-24
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiFlowServiceImpl extends ServiceImpl<AiFlowMapper, AiFlowEntity> implements AiFlowService {

	private static final String INVALID_API_KEY_CODE = "INVALID_API_KEY";

	/**
	 * 流程执行上下文。
	 *
	 * @param flow 流程实体，包含基础配置和公开访问密码
	 * @param dsl 流程DSL定义，已从流程实体中的JSON反序列化
	 */
	private record FlowExecutionContext(AiFlowEntity flow, AiFlowDSLDefinition dsl) {
	}

	/**
	 * AI流程处理器 执行具体的流程逻辑
	 */
	private final AiFlowProcessor flowProcessor;

	/**
	 * 流程数据访问层
	 */
	private final AiFlowMapper aiFlowMapper;

	/**
	 * 可见范围关系数据访问层
	 */
	private final AiDatasetUserMapper aiDatasetUserMapper;

	/**
	 * 远程用户服务
	 */
	private final RemoteUserService remoteUserService;

	/**
	 * {@inheritDoc}
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public boolean removeFlows(List<Long> ids) {
		if (CollUtil.isEmpty(ids)) {
			return false;
		}
		boolean removed = removeBatchByIds(ids);
		if (removed) {
			aiDatasetUserMapper.delete(Wrappers.<AiDatasetUserEntity>lambdaQuery()
				.eq(AiDatasetUserEntity::getResourceType, AiResourceTypeEnum.FLOW.getCode())
				.in(AiDatasetUserEntity::getDatasetId, ids));
		}
		return removed;
	}

	/**
	 * 分页查询当前用户可见的流程。
	 * <p>
	 * 未设置可见用户的流程对所有内部用户可见；已设置可见用户的流程仅当前用户在可见范围内时返回。
	 * @param page 分页参数
	 * @param aiFlow 查询条件，当前支持按流程名称模糊匹配
	 * @return 当前用户可见的流程分页数据
	 */
	@Override
	public Page<AiFlowEntity> getAiFlowPage(Page<AiFlowEntity> page, AiFlowEntity aiFlow) {
		LambdaQueryWrapper<AiFlowEntity> wrapper = Wrappers.<AiFlowEntity>lambdaQuery()
			.like(StrUtil.isNotBlank(aiFlow.getName()), AiFlowEntity::getName, aiFlow.getName())
			.orderByDesc(AiFlowEntity::getCreateTime);
		Long userId = currentUserId();
		List<Long> restrictedFlowIds = aiDatasetUserMapper.selectDistinctDatasetId(AiResourceTypeEnum.FLOW, null);
		if (CollUtil.isNotEmpty(restrictedFlowIds)) {
			List<Long> userFlowIds = Objects.nonNull(userId)
					? aiDatasetUserMapper.selectDistinctDatasetId(AiResourceTypeEnum.FLOW, userId) : List.of();
			wrapper.and(query -> {
				query.notIn(AiFlowEntity::getId, restrictedFlowIds);
				if (CollUtil.isNotEmpty(userFlowIds)) {
					query.or().in(AiFlowEntity::getId, userFlowIds);
				}
			});
		}
		return this.page(page, wrapper);
	}

	/**
	 * 查询流程详情并组装可见用户列表。
	 * @param aiFlow 查询条件，通常包含流程ID或流程名称
	 * @return 流程详情，当前用户无权访问或安全密钥错误时返回失败响应，流程不存在时返回空成功响应
	 */
	@Override
	public R getAiFlow(AiFlowEntity aiFlow) {
		AiFlowEntity flow = aiFlowMapper.selectOne(Wrappers.<AiFlowEntity>lambdaQuery()
			.eq(Objects.nonNull(aiFlow.getId()), AiFlowEntity::getId, aiFlow.getId())
			.eq(StrUtil.isNotBlank(aiFlow.getName()), AiFlowEntity::getName, aiFlow.getName()), false);
		if (Objects.isNull(flow)) {
			return R.ok();
		}

		List<AiDatasetUserEntity> visibleUsers = listFlowVisibleUsers(flow.getId());
		AiFlowDTO aiFlowDTO = new AiFlowDTO();
		BeanUtils.copyProperties(flow, aiFlowDTO);
		aiFlowDTO.setVisibleUsers(buildVisibleUsers(visibleUsers));
		return R.ok(aiFlowDTO);
	}

	/**
	 * 查询公开流程信息。
	 * @param flowId 流程ID，不允许为空
	 * @return 流程实体；流程ID为空或流程不存在时返回失败响应
	 */
	@Override
	public R getFlowById(Long flowId) {
		if (Objects.isNull(flowId)) {
			return R.failed("目标流程ID不能为空");
		}
		AiFlowEntity flow = aiFlowMapper.selectById(flowId);
		if (Objects.isNull(flow)) {
			return R.failed("目标流程不存在");
		}
		return R.ok(flow);
	}

	/**
	 * 新增流程并保存可见用户范围。
	 * @param aiFlowDTO 流程保存参数，包含流程基础信息和可见用户列表
	 * @return 保存结果；可见用户为空时表示所有内部用户可见
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R saveFlow(AiFlowDTO aiFlowDTO) {
		AiFlowEntity aiFlow = new AiFlowEntity();
		BeanUtils.copyProperties(aiFlowDTO, aiFlow);
		this.save(aiFlow);
		setFlowVisible(aiFlowDTO, aiFlow);
		// 返回新流程 ID，前端创建后直接进入画布
		return R.ok(aiFlow.getId());
	}

	/**
	 * 修改流程，仅在传入可见用户列表时重置范围。
	 * @param aiFlowDTO 流程修改参数，包含流程基础信息和新的可见用户列表
	 * @return 修改结果；可见用户为 null 时保留原设置，空列表表示所有内部用户可见
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R updateFlow(AiFlowDTO aiFlowDTO) {
		AiFlowEntity aiFlow = new AiFlowEntity();
		BeanUtils.copyProperties(aiFlowDTO, aiFlow);
		this.updateById(aiFlow);
		return Objects.isNull(aiFlowDTO.getVisibleUsers()) ? R.ok() : setFlowVisible(aiFlowDTO, aiFlow);
	}

	/**
	 * 执行工作流
	 * <p>
	 * 支持流式和非流式两种执行模式 流式模式使用SSE推送执行过程数据 非流式模式直接返回执行结果
	 * @param executeDTO 工作流执行参数
	 * @return 执行结果
	 * @throws FlowException 当工作流不存在、DSL解析失败或执行出错时抛出
	 */
	@Override
	public R<AiFlowExecuteResult> executeFlow(AiFlowExecuteDTO executeDTO) {
		captureClientIp(executeDTO);
		executeDTO.setStream(false);
		try {
			BlockingFlowOutputSink sink = new BlockingFlowOutputSink();
			executeFlowInternal(executeDTO, sink);
			return R.ok(sink.collect());
		}
		catch (FlowException e) {
			if (INVALID_API_KEY_CODE.equals(e.getCode())) {
				return R.failed(e.getMessage());
			}
			throw e;
		}
		catch (Exception e) {
			log.error("执行工作流失败", e);
			throw FlowException.executeError(e.getMessage());
		}
	}

	/**
	 * 流式执行AI流程。
	 * <p>
	 * 该方法面向 SSE 接口返回领域事件流。实际事件由 End 节点通过 {@link SseFlowOutputSink} 输出， Service
	 * 仅负责恢复异步线程上下文并启动执行。
	 * </p>
	 * @param executeDTO 流程执行参数，包含流程ID、会话ID、输入参数、环境变量和访问凭证
	 * @return 流程执行事件流，包含内容片段、思考片段、节点完成、流程完成和错误事件
	 */
	@Override
	public Flux<AiFlowEvent> streamFlow(AiFlowExecuteDTO executeDTO) {
		captureClientIp(executeDTO);
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		Long tenantId = TenantContextHolder.getTenantId();
		Boolean tenantSkip = TenantContextHolder.getTenantSkip();
		SseFlowOutputSink sink = new SseFlowOutputSink(executeDTO.getId());

		CompletableFuture.runAsync(() -> {
			try {
				// Reactor 调度线程不会自动继承请求线程上下文，需要在权限和租户 SQL 处理前显式恢复。
				SecurityContextHolder.getContext().setAuthentication(authentication);
				restoreTenantContext(tenantId, tenantSkip);
				executeDTO.setStream(true);
				executeFlowInternal(executeDTO, sink);
			}
			catch (FlowException e) {
				sink.error(e.getMessage());
			}
			catch (Exception e) {
				log.error("流式执行工作流失败", e);
				sink.error(e.getMessage());
			}
			finally {
				clearThreadContexts();
			}
		});

		return sink.asFlux();
	}

	/**
	 * 内部执行AI流程。
	 * <p>
	 * 默认不发布流式事件，适用于非流式调用或不需要向父流程转发事件的内部执行场景。
	 * </p>
	 * @param executeDTO 流程执行参数，包含流程ID、输入参数和环境变量
	 * @return 流程完整执行结果，包含节点列表、变量、最终结果、耗时和错误信息
	 */
	@Override
	public AiFlowExecuteResult executeFlowInternal(AiFlowExecuteDTO executeDTO) {
		BlockingFlowOutputSink sink = new BlockingFlowOutputSink();
		executeFlowInternal(executeDTO, sink);
		return sink.collect();
	}

	@Override
	public AiFlowExecuteResult executeFlowInternal(AiFlowExecuteDTO executeDTO, FlowOutputSink sink) {
		FlowOutputSink outputSink = sink != null ? sink : new BlockingFlowOutputSink();
		normalizeExecuteDTO(executeDTO);
		validateFlowChain(executeDTO);
		FlowExecutionContext context = loadFlowExecutionContext(executeDTO);
		return flowProcessor.execute(context.flow(), context.dsl(), executeDTO, outputSink);
	}

	@Override
	public boolean save(AiFlowEntity entity) {
		validateSubFlowReferences(entity);
		return super.save(entity);
	}

	@Override
	public boolean updateById(AiFlowEntity entity) {
		validateSubFlowReferences(entity);
		return super.updateById(entity);
	}

	/**
	 * 加载流程执行上下文并完成执行权限校验。
	 * @param executeDTO 流程执行参数，必须包含流程ID，可携带外部访问密钥
	 * @return 流程执行上下文，包含流程实体和解析后的DSL定义
	 * @throws FlowException 流程不存在、无访问权限、密钥错误或DSL无效时抛出
	 */
	private FlowExecutionContext loadFlowExecutionContext(AiFlowExecuteDTO executeDTO) {
		AiFlowEntity flow = aiFlowMapper.selectById(executeDTO.getId());
		if (Objects.isNull(flow)) {
			throw FlowException.invalidFlow("未找到指定工作流");
		}

		Long userId = currentUserId();
		List<Long> visibleUserIds = listFlowVisibleUsers(flow.getId()).stream()
			.map(AiDatasetUserEntity::getUserId)
			.toList();
		AiFlowAccessGuard.assertExecutable(flow, Objects.nonNull(userId), userId, visibleUserIds,
				executeDTO.getAccessKey());

		String dslText = flow.getDsl();
		if (StrUtil.isNotBlank(executeDTO.getDsl())) {
			// 画布试运行：使用请求中的 DSL，不写库，数据库中的已保存版本保持不变
			AiFlowAccessGuard.assertCanvasExecutable(Objects.nonNull(userId), executeDTO.getAccessKey(),
					hasFlowEditPermission());
			dslText = executeDTO.getDsl();
			AiFlowEntity canvasFlow = new AiFlowEntity();
			canvasFlow.setId(flow.getId());
			canvasFlow.setDsl(dslText);
			validateSubFlowReferences(canvasFlow);
		}

		if (StrUtil.isBlank(dslText)) {
			throw FlowException.invalidDSL("工作流DSL不能为空");
		}

		AiFlowDSLDefinition dsl = JSONUtil.toBean(dslText, AiFlowDSLDefinition.class);
		if (dsl == null) {
			throw FlowException.invalidDSL("工作流DSL解析失败");
		}

		return new FlowExecutionContext(flow, dsl);
	}

	/**
	 * 判断当前登录用户是否具备流程编辑权限。
	 * @return 具备 {@link AiFlowAccessGuard#FLOW_EDIT_PERMISSION} 时返回 true
	 */
	private boolean hasFlowEditPermission() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		return Objects.nonNull(authentication) && authentication.getAuthorities()
			.stream()
			.map(GrantedAuthority::getAuthority)
			.anyMatch(AiFlowAccessGuard.FLOW_EDIT_PERMISSION::equals);
	}

	/**
	 * 获取当前登录用户ID。
	 * @return 当前用户ID；外部匿名调用或上下文中无用户时返回 null
	 */
	private Long currentUserId() {
		var user = SecurityUtils.getUser();
		return Objects.nonNull(user) ? user.getId() : null;
	}

	/**
	 * 查询流程可见用户关系。
	 * @param flowId 流程ID
	 * @return 流程可见用户关系列表，无限制时返回空列表
	 */
	private List<AiDatasetUserEntity> listFlowVisibleUsers(Long flowId) {
		return aiDatasetUserMapper.selectList(Wrappers.<AiDatasetUserEntity>lambdaQuery()
			.eq(AiDatasetUserEntity::getResourceType, AiResourceTypeEnum.FLOW.getCode())
			.eq(AiDatasetUserEntity::getDatasetId, flowId));
	}

	/**
	 * 根据可见用户关系组装前端展示用户信息。
	 * @param flowUserList 流程可见用户关系列表
	 * @return 可见用户展示列表；关系为空或远程用户查询无数据时返回空列表
	 */
	private List<AiDatasetEntityDTO.VisibleUser> buildVisibleUsers(List<AiDatasetUserEntity> flowUserList) {
		if (CollUtil.isEmpty(flowUserList)) {
			return List.of();
		}

		R<List<SysUser>> userListR = remoteUserService
			.getUserById(flowUserList.stream().map(AiDatasetUserEntity::getUserId).toList());
		if (Objects.isNull(userListR) || CollUtil.isEmpty(userListR.getData())) {
			return List.of();
		}

		return userListR.getData().stream().map(sysUser -> {
			AiDatasetEntityDTO.VisibleUser visibleUser = new AiDatasetEntityDTO.VisibleUser();
			visibleUser.setId(sysUser.getUserId());
			visibleUser.setName(sysUser.getName());
			visibleUser.setAvatar(sysUser.getAvatar());
			visibleUser.setType("user");
			return visibleUser;
		}).toList();
	}

	/**
	 * 重置流程可见用户范围。
	 * @param aiFlowDTO 流程参数，包含新的可见用户列表
	 * @param aiFlow 已保存的流程实体，必须包含流程ID
	 * @return 设置结果；可见用户为空时仅清空历史限制
	 */
	private R<Object> setFlowVisible(AiFlowDTO aiFlowDTO, AiFlowEntity aiFlow) {
		aiDatasetUserMapper.delete(Wrappers.<AiDatasetUserEntity>lambdaQuery()
			.eq(AiDatasetUserEntity::getResourceType, AiResourceTypeEnum.FLOW.getCode())
			.eq(AiDatasetUserEntity::getDatasetId, aiFlow.getId()));
		if (CollUtil.isEmpty(aiFlowDTO.getVisibleUsers())) {
			return R.ok();
		}

		List<AiDatasetUserEntity> flowUserEntities = aiFlowDTO.getVisibleUsers().stream().map(visibleUser -> {
			AiDatasetUserEntity aiDatasetUser = new AiDatasetUserEntity();
			aiDatasetUser.setResourceType(AiResourceTypeEnum.FLOW.getCode());
			aiDatasetUser.setDatasetId(aiFlow.getId());
			aiDatasetUser.setUserId(visibleUser.getId());
			return aiDatasetUser;
		}).toList();
		aiDatasetUserMapper.insert(flowUserEntities);
		return R.ok();
	}

	private void normalizeExecuteDTO(AiFlowExecuteDTO executeDTO) {
		if (executeDTO.getParams() == null) {
			executeDTO.setParams(Dict.create());
		}
		if (executeDTO.getEnvs() == null) {
			executeDTO.setEnvs(Dict.create());
		}
		if (executeDTO.getFlowChainIds() == null) {
			executeDTO.setFlowChainIds(new ArrayList<>());
		}
	}

	private void validateFlowChain(AiFlowExecuteDTO executeDTO) {
		if (executeDTO.getId() == null) {
			throw FlowException.invalidFlow("流程ID不能为空");
		}
		if (executeDTO.getFlowChainIds().contains(executeDTO.getId())) {
			throw FlowException
				.invalidFlow("检测到运行时递归调用: " + executeDTO.getFlowChainIds() + " -> " + executeDTO.getId());
		}
	}

	private void validateSubFlowReferences(AiFlowEntity entity) {
		if (entity == null || StrUtil.isBlank(entity.getDsl())) {
			return;
		}

		AiFlowDSLDefinition dsl = JSONUtil.toBean(entity.getDsl(), AiFlowDSLDefinition.class);
		Set<Long> path = new LinkedHashSet<>();
		if (entity.getId() != null) {
			path.add(entity.getId());
		}
		assertNoRecursiveSubFlow(dsl, path);
	}

	private void assertNoRecursiveSubFlow(AiFlowDSLDefinition dsl, Set<Long> path) {
		if (dsl == null || dsl.getNodes() == null || dsl.getNodes().isEmpty()) {
			return;
		}

		for (AiNodeDefinition node : flattenNodes(dsl.getNodes())) {
			AiSubFlowNode subFlowParams = node.getSubFlowParams();
			if (subFlowParams == null || subFlowParams.getFlowId() == null) {
				continue;
			}

			Long targetFlowId = subFlowParams.getFlowId();
			if (path.contains(targetFlowId)) {
				throw FlowException.invalidFlow("检测到递归子流程调用: " + path + " -> " + targetFlowId);
			}

			AiFlowEntity targetFlow = aiFlowMapper.selectById(targetFlowId);
			validateSubFlowTarget(targetFlow, targetFlowId);

			AiFlowDSLDefinition targetDsl = JSONUtil.toBean(targetFlow.getDsl(), AiFlowDSLDefinition.class);
			validateSubFlowMappings(subFlowParams, targetDsl);

			Set<Long> nextPath = new LinkedHashSet<>(path);
			nextPath.add(targetFlowId);
			assertNoRecursiveSubFlow(targetDsl, nextPath);
		}
	}

	private void validateSubFlowTarget(AiFlowEntity targetFlow, Long targetFlowId) {
		if (targetFlow == null) {
			throw FlowException.invalidFlow("子流程不存在: " + targetFlowId);
		}
		if (StrUtil.isBlank(targetFlow.getDsl())) {
			throw FlowException.invalidDSL("子流程DSL不能为空: " + targetFlow.getName());
		}
	}

	private void validateSubFlowMappings(AiSubFlowNode subFlowParams, AiFlowDSLDefinition targetDsl) {
		AiNodeDefinition startNode = findStartNode(targetDsl);
		if (startNode == null || startNode.getInputParams() == null || startNode.getInputParams().isEmpty()) {
			return;
		}

		List<AiParamDefinition> mappings = Optional.ofNullable(subFlowParams.getParamMappings()).orElse(List.of());
		for (AiParamDefinition inputParam : startNode.getInputParams()) {
			String paramName = StrUtil.blankToDefault(inputParam.getType(), inputParam.getName());
			AiParamDefinition mapping = mappings.stream()
				.filter(item -> StrUtil.equals(item.getName(), paramName))
				.findFirst()
				.orElse(null);
			if (mapping == null || StrUtil.isBlank(mapping.getType())) {
				throw FlowException.invalidParam("子流程参数映射不完整: " + paramName);
			}
		}
	}

	private AiNodeDefinition findStartNode(AiFlowDSLDefinition dsl) {
		if (dsl == null || dsl.getNodes() == null) {
			return null;
		}
		return flattenNodes(dsl.getNodes()).stream()
			.filter(node -> StrUtil.equalsIgnoreCase("start", node.getType()))
			.findFirst()
			.orElse(null);
	}

	private List<AiNodeDefinition> flattenNodes(List<AiNodeDefinition> nodes) {
		List<AiNodeDefinition> flatNodes = new ArrayList<>();
		if (nodes == null) {
			return flatNodes;
		}
		for (AiNodeDefinition node : nodes) {
			if (node == null) {
				continue;
			}
			flatNodes.add(node);
			if (node.getLoopParams() != null && node.getLoopParams().getChildNodes() != null) {
				flatNodes.addAll(flattenNodes(node.getLoopParams().getChildNodes()));
			}
		}
		return flatNodes;
	}

	/** 异步执行线程取不到 HTTP 请求，在请求线程中先记下客户端 IP 供节点记账。 */
	private void captureClientIp(AiFlowExecuteDTO executeDTO) {
		var request = WebUtils.getRequest();
		if (Objects.nonNull(request)) {
			executeDTO.setClientIp(JakartaServletUtil.getClientIP(request));
		}
	}

	/**
	 * 清理异步执行线程中的请求上下文，避免调度线程复用时串上下文。
	 */
	private void clearThreadContexts() {
		SecurityContextHolder.clearContext();
		TenantContextHolder.clear();
	}

	/**
	 * 恢复租户上下文，避免 Reactor 调度线程丢失请求租户。
	 * @param tenantId 请求线程捕获的租户ID
	 * @param tenantSkip 请求线程捕获的租户跳过标记
	 */
	private void restoreTenantContext(Long tenantId, Boolean tenantSkip) {
		TenantContextHolder.clear();
		if (tenantId != null) {
			TenantContextHolder.setTenantId(tenantId);
		}
		if (Boolean.TRUE.equals(tenantSkip)) {
			TenantContextHolder.setTenantSkip();
		}
	}

	/**
	 * 复制流程
	 * <p>
	 * 创建流程的副本，自动添加Copy后缀 新流程将获得新的ID
	 * @param id 原流程ID
	 * @return 复制成功返回成功响应
	 */
	@Override
	public R copyFlow(Long id) {
		AiFlowEntity aiFlowEntity = baseMapper.selectById(id);
		if (Objects.isNull(aiFlowEntity)) {
			return R.failed("未找到指定工作流");
		}
		aiFlowEntity.setId(null);
		aiFlowEntity.setName(aiFlowEntity.getName() + "Copy");
		aiFlowEntity.setPublicPassword(null);
		baseMapper.insert(aiFlowEntity);
		return R.ok();
	}

	/**
	 * 导出流程定义
	 * <p>
	 * 将流程配置导出为DSL文件 导出的文件可用于流程迁移或备份
	 * @param id 流程ID
	 * @param response HTTP响应对象
	 */
	@SneakyThrows
	@Override
	public void exportFlow(Long id, HttpServletResponse response) {
		AiFlowEntity aiFlowEntity = baseMapper.selectById(id);
		aiFlowEntity.setId(null);
		aiFlowEntity.setPublicPassword(null);
		String jsonPrettyStr = JSONUtil.toJsonPrettyStr(aiFlowEntity);

		// 将JSON转换为字节数组
		byte[] data = jsonPrettyStr.getBytes(StandardCharsets.UTF_8);

		response.reset();
		String encodedFileName = URLEncodeUtil.encode(aiFlowEntity.getName() + ".dsl");
		response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
				String.format("attachment; filename=\"%s\"; filename*=UTF-8''%s", encodedFileName, encodedFileName));
		response.addHeader(HttpHeaders.CONTENT_LENGTH, String.valueOf(data.length));
		response.setContentType("application/octet-stream; charset=UTF-8");
		IoUtil.write(response.getOutputStream(), false, data);
	}

}
