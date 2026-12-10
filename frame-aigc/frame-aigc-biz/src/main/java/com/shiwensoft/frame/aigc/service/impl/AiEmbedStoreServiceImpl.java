package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiEmbedStoreEntity;
import com.shiwensoft.frame.aigc.mapper.AiDatasetMapper;
import com.shiwensoft.frame.aigc.mapper.AiEmbedStoreMapper;
import com.shiwensoft.frame.aigc.service.AiEmbedStoreService;
import com.shiwensoft.frame.aigc.service.EmbeddingStoreService;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collection;
import java.util.List;

/**
 * 向量库配置服务实现类
 * <p>
 * 管理向量数据库的配置信息 支持向量库更新时级联清理相关数据 确保向量库配置变更后数据一致性
 *
 * @author frame
 * @date 2025-02-11 15:07:46
 */
@Service
@RequiredArgsConstructor
public class AiEmbedStoreServiceImpl extends ServiceImpl<AiEmbedStoreMapper, AiEmbedStoreEntity>
		implements AiEmbedStoreService {

	/**
	 * 向量存储服务 用于管理向量数据库操作
	 */
	private final EmbeddingStoreService embeddingStoreService;

	/**
	 * 数据集数据访问层 查询使用该向量库的数据集
	 */
	private final AiDatasetMapper aiDatasetMapper;

	/**
	 * 更新向量库配置
	 * <p>
	 * 清理所有使用该向量库的数据集 删除相关的向量数据确保重新初始化 使用事务保证数据一致性
	 * @param aiEmbedStore 向量库配置实体
	 * @return 更新成功返回true
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public Boolean updateEmbedStore(AiEmbedStoreEntity aiEmbedStore) {
		setDefaultStore(aiEmbedStore);
		this.updateById(aiEmbedStore);
		// 查询所有使用该向量库的数据集
		List<AiDatasetEntity> datasetEntityList = aiDatasetMapper.selectList(
				Wrappers.<AiDatasetEntity>lambdaQuery().eq(AiDatasetEntity::getStoreId, aiEmbedStore.getStoreId()));
		if (CollUtil.isNotEmpty(datasetEntityList)) {
			// 清理每个数据集的向量数据
			datasetEntityList.forEach(datasetEntity -> {
				embeddingStoreService.deleteEmbeddingStore(datasetEntity.getCollectionName());
			});
		}
		return true;
	}

	/**
	 * 批量逻辑删除向量库配置，提交后失效关联知识库的进程内缓存。
	 * <p>
	 * 保留向量数据和知识库绑定，后续访问由存储服务报告配置不存在；事务回滚不失效缓存。
	 * @param list 待删除的配置 ID 集合，空集合不执行删除
	 * @return 至少删除一条配置时返回 true，空集合或没有匹配配置时返回 false
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public boolean removeBatchByIds(Collection<?> list) {
		if (CollUtil.isEmpty(list)) {
			return false;
		}
		List<AiDatasetEntity> datasets = aiDatasetMapper.selectList(Wrappers.<AiDatasetEntity>lambdaQuery()
			.select(AiDatasetEntity::getCollectionName)
			.in(AiDatasetEntity::getStoreId, list));
		if (baseMapper.deleteByIds(list) == 0) {
			return false;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				datasets.forEach(dataset -> embeddingStoreService.evictEmbeddingStore(dataset.getCollectionName()));
			}
		});
		return true;
	}

	/**
	 * 设置默认向量库
	 * <p>
	 * 当新向量库设为默认时 自动取消其他默认向量库 确保全局只有一个默认向量库
	 *
	 * @param aiEmbedStore 待设置的向量库配置
	 */
	private void setDefaultStore(AiEmbedStoreEntity aiEmbedStore) {
		if (YesNoEnum.YES.getCode().equals(aiEmbedStore.getDefaultStore())) {
			AiEmbedStoreEntity update = new AiEmbedStoreEntity();
			update.setDefaultStore(YesNoEnum.NO.getCode());
			baseMapper.update(update, Wrappers.<AiEmbedStoreEntity>lambdaUpdate()
					.eq(AiEmbedStoreEntity::getDefaultStore, YesNoEnum.YES.getCode()));
		}
	}

}
