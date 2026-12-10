package com.shiwensoft.frame.aigc.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.aigc.dto.AiSuggestionFieldResultDTO;
import com.shiwensoft.frame.aigc.constant.AiDataObjectTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiDataFieldEntity;
import com.shiwensoft.frame.aigc.entity.AiDataTableEntity;
import com.shiwensoft.frame.aigc.mapper.AiDataFieldMapper;
import com.shiwensoft.frame.aigc.mapper.AiDataTableMapper;
import com.shiwensoft.frame.aigc.service.AiAssistantService;
import com.shiwensoft.frame.aigc.service.AiDataFieldService;
import com.shiwensoft.frame.aigc.service.AiDataService;
import com.shiwensoft.frame.aigc.service.AiDatasourceService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import dev.langchain4j.model.chat.ChatModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.anyline.metadata.Column;
import org.anyline.metadata.Table;
import org.anyline.metadata.View;
import org.anyline.data.param.init.DefaultConfigStore;
import org.anyline.proxy.ServiceProxy;
import org.apache.commons.lang3.tuple.Triple;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.shiwensoft.frame.common.data.tenant.TenantBroker;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * AI数据字段管理服务实现类
 * <p>
 * 管理数据库表字段的元数据信息 支持字段同步、注释优化和AI智能评估 提供虚拟注释功能增强字段可读性
 *
 * @author frame
 * @date 2025-03-26 21:49:03
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiDataFieldServiceImpl extends ServiceImpl<AiDataFieldMapper, AiDataFieldEntity>
		implements AiDataFieldService {

	/**
	 * 数据源服务
	 */
	private final AiDatasourceService datasourceService;

	/**
	 * 数据表数据访问层
	 */
	private final AiDataTableMapper aiDataTableMapper;

	/**
	 * 模型提供者 用于获取AI模型进行字段评估
	 */
	private final ModelProvider modelProvider;

	/**
	 * 数据服务（延迟加载） 避免循环依赖
	 */
	@Lazy
	private final AiDataService aiDataService;

	/**
	 * 字段数据访问层
	 */
	private final AiDataFieldMapper aiDataFieldMapper;

	/**
	 * 获取表字段信息
	 * <p>
	 * 如果字段信息不存在则自动同步 确保返回最新的字段元数据
	 * @param dsName 数据源名称
	 * @param tableName 物理表或视图名称
	 * @return 字段信息列表
	 */
	@Override
	public List<AiDataFieldEntity> getOrSync(String dsName, String tableName) {

		AiDataTableEntity dataTableEntity = aiDataTableMapper.selectOne(Wrappers.<AiDataTableEntity>lambdaQuery()
			.eq(AiDataTableEntity::getDsName, dsName)
			.eq(AiDataTableEntity::getTableName, tableName));

		List<AiDataFieldEntity> fieldEntityList = baseMapper.selectList(Wrappers.<AiDataFieldEntity>lambdaQuery()
			.eq(AiDataFieldEntity::getTableId, dataTableEntity.getTableId()));

		if (fieldEntityList.isEmpty()) {
			// 字段列表为空，执行同步操作
			syncTableField(dataTableEntity.getDsName(), dataTableEntity.getTableName());
			// 同步完成后重新查询
			fieldEntityList = baseMapper.selectList(Wrappers.<AiDataFieldEntity>lambdaQuery()
				.eq(AiDataFieldEntity::getTableId, dataTableEntity.getTableId()));
		}
		return fieldEntityList;
	}

	/**
	 * 同步物理表或视图的字段元数据
	 * <p>
	 * 从数据库获取最新字段信息并更新本地缓存 保留已有的自定义注释，仅更新系统注释
	 * @param dsName 数据源名称
	 * @param tableName 物理表或视图名称
	 * @return 同步成功返回true
	 */
	public boolean syncTableField(String dsName, String tableName) {
		// 查询数据表实体
		AiDataTableEntity dataTableEntity = aiDataTableMapper.selectOne(Wrappers.<AiDataTableEntity>lambdaQuery()
			.eq(AiDataTableEntity::getDsName, dsName)
			.eq(AiDataTableEntity::getTableName, tableName));

		// 手动切换数据源
		if (dataTableEntity == null || !datasourceService.registerDataSource(dsName)) {
			throw new IllegalStateException("数据表不存在或数据源连接失败");
		}
		try {
			Table<?> object = AiDataObjectTypeEnums.VIEW.name().equals(dataTableEntity.getObjectType())
					? new View(tableName) : new Table<>(tableName);
			List<Column> columnList = ServiceProxy.service(dsName)
				.metadata()
				.<Column>columns(object, new DefaultConfigStore().IS_THROW_SQL_QUERY_EXCEPTION(true))
				.values()
				.stream()
				.toList();
			if (columnList.isEmpty()) {
				throw new IllegalStateException("未读取到字段，保留已有字段配置，请检查对象及读取权限");
			}
			Set<String> columnNames = columnList.stream().map(Column::getName).collect(Collectors.toSet());

			List<Long> deletedFieldIds = getDeletedFields(
					baseMapper.selectList(Wrappers.<AiDataFieldEntity>lambdaQuery()
						.eq(AiDataFieldEntity::getTableId, dataTableEntity.getTableId())),
					columnNames)
				.stream()
				.map(AiDataFieldEntity::getFieldId)
				.toList();
			if (!deletedFieldIds.isEmpty()) {
				this.removeByIds(deletedFieldIds);
			}

			for (Column column : columnList) {
				AiDataFieldEntity fieldEntity = new AiDataFieldEntity();
				fieldEntity.setTableId(dataTableEntity.getTableId());
				fieldEntity.setDsName(dataTableEntity.getDsName());
				fieldEntity.setDbType(dataTableEntity.getDsType());
				fieldEntity.setFieldName(column.getName());
				fieldEntity.setFieldComment(column.getComment());
				fieldEntity.setFieldType(column.getOriginType());
				fieldEntity.setModifyStatus(YesNoEnum.NO.getCode());

				this.getOneOpt(Wrappers.<AiDataFieldEntity>lambdaQuery()
					.eq(AiDataFieldEntity::getTableId, dataTableEntity.getTableId())
					.eq(AiDataFieldEntity::getFieldName, fieldEntity.getFieldName()), false).ifPresentOrElse(entity -> {
						// 字段已存在，仅更新系统注释
						entity.setFieldComment(fieldEntity.getFieldComment());
						entity.setFieldType(fieldEntity.getFieldType());
						baseMapper.updateById(entity);
					}, () -> baseMapper.insert(fieldEntity)); // 字段不存在，新增记录
			}

			return true;
		}
		finally {
			datasourceService.destroyDataSource(dsName);
		}
	}

	static List<AiDataFieldEntity> getDeletedFields(List<AiDataFieldEntity> localFields, Set<String> remoteFieldNames) {
		return localFields.stream().filter(field -> !remoteFieldNames.contains(field.getFieldName())).toList();
	}

	/**
	 * 使用AI评估表字段质量
	 * <p>
	 * 异步分析表结构和字段信息 生成优化建议和改进的字段注释 更新虚拟注释供开发参考
	 * @param dsName 数据源名称
	 * @param tableName 物理表或视图名称
	 * @param tenantId 租户ID
	 */
	@Override
	@Async
	public void assessTableField(String dsName, String tableName, Long tenantId) {
		TenantBroker.runAs(tenantId, t -> {
			Triple<ChatModel, AiAssistantService, String> jsonAssistantTriple = modelProvider.getAiJSONAssistant(null);

			AiDataTableEntity dataTableEntity = aiDataTableMapper.selectOne(Wrappers.<AiDataTableEntity>lambdaQuery()
				.eq(AiDataTableEntity::getDsName, dsName)
				.eq(AiDataTableEntity::getTableName, tableName));

			String dataSchema = aiDataService.queryTableSchema(List.of(dataTableEntity));
			AiSuggestionFieldResultDTO aiSuggestionFieldResultDTO = jsonAssistantTriple.getMiddle()
				.assessTableField(dataSchema);
			log.info("评估表字段结果：{}", aiSuggestionFieldResultDTO);

			for (AiSuggestionFieldResultDTO.AiSuggestionFieldDTO suggestion : aiSuggestionFieldResultDTO
				.getSuggestions()) {
				AiDataFieldEntity aiDataFieldEntity = new AiDataFieldEntity();
				aiDataFieldEntity.setModifyStatus(YesNoEnum.YES.getCode());
				aiDataFieldEntity.setModifyTime(LocalDateTime.now());
				aiDataFieldEntity.setVirtualComment(suggestion.getFieldSuggestionComment());

				// 更新字段的虚拟注释
				aiDataFieldMapper.update(aiDataFieldEntity,
						Wrappers.<AiDataFieldEntity>lambdaQuery()
							.eq(AiDataFieldEntity::getTableId, dataTableEntity.getTableId())
							.eq(AiDataFieldEntity::getFieldName, suggestion.getFieldName()));
			}

			// 更新表的虚拟注释
			dataTableEntity.setVirtualComment(aiSuggestionFieldResultDTO.getTableSuggestionComment());
			aiDataTableMapper.updateById(dataTableEntity);
		});
	}

}
