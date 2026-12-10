package com.shiwensoft.frame.aigc.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.aigc.constant.AiDataObjectTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiDataEntity;
import com.shiwensoft.frame.aigc.entity.AiDataFieldEntity;
import com.shiwensoft.frame.aigc.entity.AiDataTableEntity;
import com.shiwensoft.frame.aigc.entity.AiDatasourceEntity;
import com.shiwensoft.frame.aigc.mapper.AiDataFieldMapper;
import com.shiwensoft.frame.aigc.mapper.AiDataMapper;
import com.shiwensoft.frame.aigc.mapper.AiDataTableMapper;
import com.shiwensoft.frame.aigc.service.AiDataTableService;
import com.shiwensoft.frame.aigc.service.AiDatasourceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.anyline.metadata.Table;
import org.anyline.metadata.View;
import org.anyline.data.param.init.DefaultConfigStore;
import org.anyline.proxy.ServiceProxy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * AI数据表和视图管理服务实现类
 * <p>
 * 同步和管理数据源中的物理表及视图元数据，为 AI SQL 生成提供结构信息。
 *
 * @author frame
 * @date 2025-03-26 21:48:16
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiDataTableServiceImpl extends ServiceImpl<AiDataTableMapper, AiDataTableEntity>
		implements AiDataTableService {

	private final AiDatasourceService datasourceService;

	private final AiDataFieldMapper aiDataFieldMapper;

	private final AiDataMapper aiDataMapper;

	/**
	 * 同步指定数据源的物理表和视图信息
	 * <p>
	 * 读取表和视图清单，更新或新增元数据并保留自定义注释；读取失败或清单不完整时回滚本次同步。
	 * @param dsName 数据源名称
	 * @return 同步成功返回true
	 * @throws IllegalStateException 数据源不存在、连接失败、元数据读取或同步失败时
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public boolean sync(String dsName) {

		AiDatasourceEntity datasourceEntity = datasourceService
			.getOne(Wrappers.<AiDatasourceEntity>lambdaQuery().eq(AiDatasourceEntity::getName, dsName));

		// 注册数据源

		if (datasourceEntity == null || !datasourceService.registerDataSource(dsName)) {
			throw new IllegalStateException("数据源不存在或连接失败");
		}
		try {
			// 获取数据源下的物理表和视图
			// 两类元数据均读取成功后才能清理旧记录；查询失败必须向上抛出。
			// AnyLine 会修改查询条件，每类对象必须使用独立的 ConfigStore。
			var metadata = ServiceProxy.service(dsName).metadata();
			List<Table> tableList = new ArrayList<>(
					metadata.tables(new DefaultConfigStore().IS_THROW_SQL_QUERY_EXCEPTION(true)).values());
			tableList.addAll(metadata.views(new DefaultConfigStore().IS_THROW_SQL_QUERY_EXCEPTION(true)).values());
			Set<String> tableNames = tableList.stream().map(Table::getName).collect(Collectors.toSet());

			List<AiDataTableEntity> localTables = this
				.list(Wrappers.<AiDataTableEntity>lambdaQuery().eq(AiDataTableEntity::getDsName, dsName));
			// 当前 AnyLine 的元数据层可能吞掉异常并返回空/部分结果，不能据此删除视图配置。
			if ((!localTables.isEmpty() && tableList.isEmpty()) || localTables.stream()
				.anyMatch(table -> AiDataObjectTypeEnums.VIEW.name().equals(table.getObjectType())
						&& !tableNames.contains(table.getTableName()))) {
				throw new IllegalStateException("元数据清单不完整，已保留原配置；若视图已删除，请手动移除对应问数配置后重试");
			}
			List<AiDataTableEntity> deletedTables = getDeletedTables(localTables, tableNames);
			if (!deletedTables.isEmpty()) {
				List<Long> deletedTableIds = deletedTables.stream().map(AiDataTableEntity::getTableId).toList();
				aiDataFieldMapper.delete(
						Wrappers.<AiDataFieldEntity>lambdaQuery().in(AiDataFieldEntity::getTableId, deletedTableIds));
				this.removeByIds(deletedTableIds);

				// 同步清理数据集中已删除表的引用
				Set<String> deletedTableNames = deletedTables.stream()
					.map(AiDataTableEntity::getTableName)
					.collect(Collectors.toSet());
				for (AiDataEntity dataset : aiDataMapper
					.selectList(Wrappers.<AiDataEntity>lambdaQuery().eq(AiDataEntity::getDsName, dsName))) {
					String[] remainingTableNames = removeDeletedTableNames(dataset.getTableName(), deletedTableNames);
					if (remainingTableNames != null) {
						dataset.setTableName(remainingTableNames);
						aiDataMapper.updateById(dataset);
					}
				}
			}

			for (Table table : tableList) {
				AiDataTableEntity tableEntity = new AiDataTableEntity();
				tableEntity.setDsName(dsName);
				tableEntity.setTableName(table.getName());
				tableEntity.setObjectType(table instanceof View ? AiDataObjectTypeEnums.VIEW.name()
						: AiDataObjectTypeEnums.TABLE.name());
				tableEntity.setTableComment(table.getComment());
				tableEntity.setDsType(datasourceEntity.getDsType());

				// 检查表是否已存在，存在则更新注释，不存在则新增
				this.getOneOpt(Wrappers.<AiDataTableEntity>lambdaQuery()
					.eq(AiDataTableEntity::getDsName, dsName)
					.eq(AiDataTableEntity::getTableName, table.getName()), false).ifPresentOrElse(entity -> {
						entity.setTableComment(table.getComment());// 更新表注释
						entity.setObjectType(tableEntity.getObjectType());
						baseMapper.updateById(entity);
					}, () -> baseMapper.insert(tableEntity));
			}

		}
		catch (Exception e) {
			log.warn("同步数据源 {} 表和视图失败", dsName, e);
			throw new IllegalStateException("表和视图同步失败：" + e.getMessage(), e);
		}
		finally {
			// 销毁数据源
			datasourceService.destroyDataSource(dsName);
		}
		return true;
	}

	static List<AiDataTableEntity> getDeletedTables(List<AiDataTableEntity> localTables, Set<String> remoteTableNames) {
		return localTables.stream().filter(table -> !remoteTableNames.contains(table.getTableName())).toList();
	}

	/**
	 * 过滤数据集关联表名中已删除的表
	 * @return 过滤后的表名数组，无需变更时返回 null
	 */
	static String[] removeDeletedTableNames(String[] datasetTableNames, Set<String> deletedTableNames) {
		if (datasetTableNames == null || datasetTableNames.length == 0) {
			return null;
		}
		String[] remaining = Arrays.stream(datasetTableNames)
			.filter(name -> !deletedTableNames.contains(name))
			.toArray(String[]::new);
		return remaining.length == datasetTableNames.length ? null : remaining;
	}

}
