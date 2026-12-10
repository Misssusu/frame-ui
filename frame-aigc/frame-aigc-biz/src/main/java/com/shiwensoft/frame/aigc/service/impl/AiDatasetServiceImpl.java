package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.support.visibility.VisibilitySubjectResolver;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.admin.api.entity.SysUser;
import com.shiwensoft.frame.admin.api.feign.RemoteUserService;
import com.shiwensoft.frame.aigc.config.AiEmbedInitRunner;
import com.shiwensoft.frame.aigc.constant.AiResourceTypeEnum;
import com.shiwensoft.frame.aigc.dto.AiDatasetEntityDTO;
import com.shiwensoft.frame.aigc.dto.VisibilitySubject;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDatasetUserEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiDatasetUserMapper;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.aigc.support.handler.parse.AiDatasetParseModelResolver;
import com.shiwensoft.frame.common.core.constant.SecurityConstants;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.core.util.SpringContextHolder;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.jetbrains.annotations.NotNull;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * AI知识库服务实现类
 * <p>
 * 管理知识库的创建、查询和权限控制 支持公开和私有知识库的访问管理 提供用户级别的可见性设置
 *
 * @author pig
 * @date 2026-04-24
 */
@Service
@RequiredArgsConstructor
public class AiDatasetServiceImpl extends ServiceImpl<AiDatasetMapper, AiDatasetEntity> implements AiDatasetService {

	/**
	 * 远程用户服务 用于查询用户信息
	 */
	private final RemoteUserService remoteUserService;

	/**
	 * 知识库用户关联数据访问层
	 */
	private final AiDatasetUserMapper aiDatasetUserMapper;

	private final VisibilitySubjectResolver subjectResolver;

	/**
	 * 知识库解析模型解析器
	 */
	private final AiDatasetParseModelResolver parseModelResolver;

	/** 本地知识库集合的生命周期管理。 */
	private final EmbeddingStoreService embeddingStoreService;

	/**
	 * 分页查询知识库列表
	 * <p>
	 * 支持按条件筛选和分页
	 * @param page 分页参数
	 * @return 知识库分页数据
	 */
	@Override
	public Page<AiDatasetEntity> getAiDatasetPage(Page<AiDatasetEntity> page) {
		return baseMapper.getAiDatasetPage(page);
	}

	/**
	 * 根据ID查询公开知识库
	 * <p>
	 * 仅返回公开的知识库信息 私有知识库将返回访问失败
	 * @param datasetId 知识库ID
	 * @return 知识库信息或错误提示
	 */
	@Override
	public R getDatasetById(Long datasetId) {
		if (datasetId == null) {
			return R.failed("目标知识库ID不能为空");
		}

		AiDatasetEntity dataset = baseMapper.selectById(datasetId);
		if (Objects.isNull(dataset) || YesNoEnum.NO.getCode().equals(dataset.getPublicFlag())) {
			return R.failed(StrUtil.format("私有知识库，无法查看"));
		}

		return R.ok(dataset);
	}

	/**
	 * 创建新知识库
	 * <p>
	 * 先校验可见主体，再生成集合并保存；校验失败返回业务失败响应，不写库或发布初始化事件。
	 * @param aiDatasetEntityDTO 知识库创建参数
	 * @return 创建结果
	 * @throws Exception 创建失败时抛出
	 */
	@SneakyThrows
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R saveDataset(AiDatasetEntityDTO aiDatasetEntityDTO) {
		String visibilityError = validateVisibleUsers(aiDatasetEntityDTO.getVisibleUsers());
		if (StrUtil.isNotBlank(visibilityError)) {
			return R.failed(visibilityError);
		}
		AiDatasetEntity aiDataset = new AiDatasetEntity();
		BeanUtils.copyProperties(aiDatasetEntityDTO, aiDataset);
		String parseModelError = parseModelResolver.validate(aiDataset);
		if (StrUtil.isNotBlank(parseModelError)) {
			return R.failed(parseModelError);
		}
		this.save(aiDataset);
		aiDataset.setCollectionName(SecurityConstants.PIGX_PREFIX + aiDataset.getId());
		baseMapper.updateById(aiDataset);

		// 发布知识库初始化事件，异步触发向量数据初始化
		SpringContextHolder.publishEvent(new AiEmbedInitRunner.EmbedInitEvent(this));
		// 设置知识库的可见用户
		return setDatasetVisible(aiDatasetEntityDTO, aiDataset);
	}

	/**
	 * 更新知识库信息
	 * <p>
	 * 先校验可见主体，再更新基本信息和可见范围；校验失败返回业务失败响应，不写库或发布初始化事件。
	 * @param aiDatasetEntityDTO 知识库更新参数
	 * @return 更新结果
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R updateDataset(AiDatasetEntityDTO aiDatasetEntityDTO) {
		String visibilityError = validateVisibleUsers(aiDatasetEntityDTO.getVisibleUsers());
		if (StrUtil.isNotBlank(visibilityError)) {
			return R.failed(visibilityError);
		}
		AiDatasetEntity aiDataset = new AiDatasetEntity();
		BeanUtils.copyProperties(aiDatasetEntityDTO, aiDataset);
		String parseModelError = parseModelResolver.validate(aiDataset);
		if (StrUtil.isNotBlank(parseModelError)) {
			return R.failed(parseModelError);
		}
		this.updateById(aiDataset);

		SpringContextHolder.publishEvent(new AiEmbedInitRunner.EmbedInitEvent(this));
		// 设置知识库的可见用户
		return setDatasetVisible(aiDatasetEntityDTO, aiDataset);
	}

	/**
	 * 批量逻辑删除当前租户的知识库，提交后删除其本地向量集合并释放句柄。
	 * <p>
	 * 外部向量库数据和非标准命名集合保持既有保留策略；事务回滚不删除本地集合。
	 * @param ids 知识库 ID 集合；null 或空集合不执行删除
	 * @return 是否至少删除一条知识库记录
	 * @throws IllegalStateException 数据库提交后本地集合清理失败，数据库删除不会回滚
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public boolean removeBatchByIds(Collection<?> ids) {
		if (CollUtil.isEmpty(ids)) {
			return false;
		}
		List<AiDatasetEntity> datasets = baseMapper.selectList(Wrappers.<AiDatasetEntity>lambdaQuery()
			.select(AiDatasetEntity::getId, AiDatasetEntity::getCollectionName)
			.in(AiDatasetEntity::getId, ids)
			.isNull(AiDatasetEntity::getStoreId));
		if (baseMapper.deleteByIds(ids) == 0) {
			return false;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				for (AiDatasetEntity dataset : datasets) {
					// 仅清理按知识库 ID 生成的专属集合，不能清理共享路由或其他知识库的集合。
					if (StrUtil.equals(dataset.getCollectionName(), SecurityConstants.PIGX_PREFIX + dataset.getId())) {
						embeddingStoreService.deleteEmbeddingStore(dataset.getCollectionName());
					}
				}
			}
		});
		return true;
	}

	/**
	 * 查询知识库详细信息
	 * <p>
	 * 包含基本信息和可见用户列表 支持按ID或名称查询
	 * @param dataset 查询条件（ID或名称）
	 * @return 知识库详细信息
	 */
	@Override
	public R getAiDataset(AiDatasetEntity dataset) {
		AiDatasetEntityDTO aiDatasetEntityDTO = new AiDatasetEntityDTO();
		// 查询知识库基本信息
		AiDatasetEntity aiDatasetEntity = baseMapper.selectOne(Wrappers.<AiDatasetEntity>lambdaQuery()
			.eq(Objects.nonNull(dataset.getId()), AiDatasetEntity::getId, dataset.getId())
			.eq(StrUtil.isNotBlank(dataset.getName()), AiDatasetEntity::getName, dataset.getName()), false);

		if (Objects.isNull(aiDatasetEntity)) {
			return R.ok();
		}

		BeanUtils.copyProperties(aiDatasetEntity, aiDatasetEntityDTO);

		// 根据数据集ID查询可见用户
		List<AiDatasetUserEntity> datasetUserEntityList = aiDatasetUserMapper
			.selectList(Wrappers.<AiDatasetUserEntity>lambdaQuery()
				.eq(AiDatasetUserEntity::getResourceType, AiResourceTypeEnum.DATASET.getCode())
				.eq(AiDatasetUserEntity::getDatasetId, aiDatasetEntity.getId()));

		if (CollUtil.isEmpty(datasetUserEntityList)) {
			aiDatasetEntityDTO.setVisibleUsers(List.of());
			return R.ok(aiDatasetEntityDTO);
		}

		// 保留历史人员关系的名称回显；已删除的主体仍返回原始 ID，不能因查不到名称而丢失限制。
		Map<Long, SysUser> usersById = new LinkedHashMap<>();
		List<Long> userIds = datasetUserEntityList.stream()
			.filter(row -> "user".equals(row.getSubjectType()))
			.map(AiDatasetUserEntity::getUserId)
			.distinct()
			.toList();
		if (CollUtil.isNotEmpty(userIds)) {
			var response = remoteUserService.getUserById(userIds);
			if (Objects.nonNull(response) && response.isOk() && Objects.nonNull(response.getData())) {
				response.getData().forEach(user -> usersById.put(user.getUserId(), user));
			}
		}
		aiDatasetEntityDTO.setVisibleUsers(datasetUserEntityList.stream().map(row -> {
			AiDatasetEntityDTO.VisibleUser item = new AiDatasetEntityDTO.VisibleUser();
			item.setType(row.getSubjectType());
			item.setId(row.getUserId());
			item.setName(StrUtil.blankToDefault(row.getSubjectName(),
					row.getSubjectType() + StrUtil.SPACE + row.getUserId()));
			SysUser user = "user".equals(row.getSubjectType()) ? usersById.get(row.getUserId()) : null;
			if (Objects.nonNull(user)) {
				item.setName(StrUtil.blankToDefault(user.getName(), user.getUsername()));
				item.setAvatar(user.getAvatar());
			}
			return item;
		}).toList());
		return R.ok(aiDatasetEntityDTO);
	}

	/**
	 * 获取当前用户可访问的知识库列表
	 * <p>
	 * 包含公开知识库和用户私有知识库 按排序权重降序排列
	 * @return 可访问的知识库列表
	 */
	@Override
	public R listDataset() {
		List<AiDatasetEntity> datasets = listAccessibleDatasets(SecurityUtils.getUser().getId());
		return CollUtil.isEmpty(datasets) ? R.ok() : R.ok(datasets);
	}

	/**
	 * 获取当前租户下指定用户可访问的知识库，按排序值降序返回。
	 * @param userId 用户 ID；null 表示无身份
	 * @return 非 null 可访问列表，无身份或无权限资源时为空
	 */
	@Override
	public List<AiDatasetEntity> listAccessibleDatasets(Long userId) {
		if (Objects.isNull(userId))
			return List.of();
		List<AiDatasetEntity> datasetEntityList = baseMapper
			.selectList(Wrappers.<AiDatasetEntity>lambdaQuery().orderByDesc(AiDatasetEntity::getSortOrder));

		var subject = subjectResolver.forUser(userId);
		var relations = aiDatasetUserMapper.selectList(Wrappers.<AiDatasetUserEntity>lambdaQuery()
			.eq(AiDatasetUserEntity::getResourceType, AiResourceTypeEnum.DATASET.getCode()));
		var byDataset = relations.stream().collect(Collectors.groupingBy(AiDatasetUserEntity::getDatasetId));
		return datasetEntityList.stream().filter(dataset -> {
			var rows = byDataset.get(dataset.getId());
			return Objects.isNull(rows)
					|| rows.stream().anyMatch(row -> subject.matches(row.getSubjectType(), row.getUserId()));
		}).toList();
	}

	/**
	 * 校验当前租户下知识库的访问范围；匿名身份仅可访问已对外开放且未配置可见范围的知识库，登录身份匹配任一主体即可。
	 * @param datasetId 知识库 ID
	 * @param subject 服务端身份快照，不可为 null
	 * @return 知识库存在且允许访问时为 true；登录身份在未配置范围时可访问
	 */
	@Override
	public boolean canAccess(Long datasetId, VisibilitySubject subject) {
		var dataset = baseMapper.selectById(datasetId);
		if (Objects.isNull(dataset))
			return false;
		var rows = aiDatasetUserMapper.selectList(Wrappers.<AiDatasetUserEntity>lambdaQuery()
			.eq(AiDatasetUserEntity::getResourceType, AiResourceTypeEnum.DATASET.getCode())
			.eq(AiDatasetUserEntity::getDatasetId, datasetId));
		// 匿名流程同样不能访问设置了组织范围的知识库。
		if (Objects.isNull(subject.userId())) {
			return YesNoEnum.YES.getCode().equals(dataset.getPublicFlag()) && CollUtil.isEmpty(rows);
		}
		return CollUtil.isEmpty(rows)
				|| rows.stream().anyMatch(row -> subject.matches(row.getSubjectType(), row.getUserId()));
	}

	/** 在任何写库和事件发布之前校验可见主体，返回项目统一业务校验提示。 */
	private String validateVisibleUsers(List<AiDatasetEntityDTO.VisibleUser> items) {
		if (CollUtil.isEmpty(items)) {
			return StrUtil.EMPTY;
		}
		try {
			for (var item : items) {
				if (Objects.isNull(item)) {
					return "可见范围主体不能为空";
				}
				item.validate();
			}
			return StrUtil.EMPTY;
		}
		catch (IllegalArgumentException exception) {
			return exception.getMessage();
		}
	}

	/**
	 * 设置知识库的可见用户
	 * <p>
	 * 清空历史权限后重新设置 支持批量添加可见用户
	 * @param aiDatasetEntityDTO 包含可见用户列表的DTO
	 * @param aiDataset 知识库实体
	 * @return 设置结果
	 */
	@NotNull
	private R<Object> setDatasetVisible(AiDatasetEntityDTO aiDatasetEntityDTO, AiDatasetEntity aiDataset) {
		if (Objects.isNull(aiDatasetEntityDTO.getVisibleUsers()))
			return R.ok();
		// 清除历史权限记录
		aiDatasetUserMapper.delete(Wrappers.<AiDatasetUserEntity>lambdaQuery()
			.eq(AiDatasetUserEntity::getResourceType, AiResourceTypeEnum.DATASET.getCode())
			.eq(AiDatasetUserEntity::getDatasetId, aiDataset.getId()));
		// 如果没有设置可见用户，直接返回
		if (CollUtil.isEmpty(aiDatasetEntityDTO.getVisibleUsers())) {
			return R.ok();
		}

		List<AiDatasetUserEntity> datasetUserEntities = aiDatasetEntityDTO.getVisibleUsers()
			.stream()
			.map(visibleUser -> {
				// 创建用户权限关联记录
				AiDatasetUserEntity aiDatasetUser = new AiDatasetUserEntity();
				aiDatasetUser.setResourceType(AiResourceTypeEnum.DATASET.getCode());
				aiDatasetUser.setDatasetId(aiDataset.getId());
				aiDatasetUser.setUserId(visibleUser.getId());
				aiDatasetUser.setSubjectType(visibleUser.getType());
				aiDatasetUser.setSubjectName(visibleUser.getName());
				return aiDatasetUser;
			})
			.toList();

		// 批量插入权限记录
		var distinct = new LinkedHashMap<String, AiDatasetUserEntity>();
		datasetUserEntities.forEach(row -> distinct.put(row.getSubjectType() + StrUtil.COLON + row.getUserId(), row));
		aiDatasetUserMapper.insert(distinct.values());
		return R.ok();
	}

}
