package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.entity.AiDataFieldEntity;
import com.shiwensoft.frame.aigc.entity.AiDataTableEntity;
import org.junit.jupiter.api.Test;
import com.shiwensoft.frame.aigc.entity.AiDatasourceEntity;
import com.shiwensoft.frame.aigc.mapper.AiDataTableMapper;
import com.shiwensoft.frame.aigc.mapper.AiDataFieldMapper;
import com.shiwensoft.frame.aigc.mapper.AiDataMapper;
import com.shiwensoft.frame.aigc.service.AiDatasourceService;
import org.anyline.metadata.Table;
import org.anyline.metadata.View;
import org.anyline.data.param.ConfigStore;
import org.anyline.adapter.EnvironmentWorker;
import org.anyline.util.ConfigTable;
import org.anyline.service.AnylineService;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.LinkedHashMap;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AiDataMetadataSyncTests {

	@Test
	void getDeletedTablesReturnsLocalTablesMissingFromRemoteMetadata() {
		AiDataTableEntity user = table(1L, "sys_user");
		AiDataTableEntity dept = table(2L, "sys_dept");

		List<AiDataTableEntity> deletedTables = AiDataTableServiceImpl.getDeletedTables(List.of(user, dept),
				Set.of("sys_user"));

		assertThat(deletedTables).containsExactly(dept);
	}

	@Test
	void removeDeletedTableNamesFiltersDatasetReferences() {
		// 命中已删除表时返回过滤后的数组
		assertThat(AiDataTableServiceImpl.removeDeletedTableNames(new String[] { "sys_user", "sys_dept" },
				Set.of("sys_dept")))
			.containsExactly("sys_user");
		// 无变更时返回 null，避免无效更新
		assertThat(AiDataTableServiceImpl.removeDeletedTableNames(new String[] { "sys_user" }, Set.of("sys_dept")))
			.isNull();
		assertThat(AiDataTableServiceImpl.removeDeletedTableNames(null, Set.of("sys_dept"))).isNull();
	}

	@Test
	void getDeletedFieldsReturnsLocalFieldsMissingFromRemoteMetadata() {
		AiDataFieldEntity username = field(1L, "username");
		AiDataFieldEntity phone = field(2L, "phone");

		List<AiDataFieldEntity> deletedFields = AiDataFieldServiceImpl.getDeletedFields(List.of(username, phone),
				Set.of("username"));

		assertThat(deletedFields).containsExactly(phone);
	}

	@Test
	void syncImportsViewsAlongsideTablesAndPreservesExistingViewIdentity() {
		AiDatasourceService datasource = mock(AiDatasourceService.class);
		AiDataTableMapper mapper = mock(AiDataTableMapper.class);
		AiDataTableServiceImpl service = spy(
				new AiDataTableServiceImpl(datasource, mock(AiDataFieldMapper.class), mock(AiDataMapper.class)));
		ReflectionTestUtils.setField(service, "baseMapper", mapper);
		AiDatasourceEntity source = new AiDatasourceEntity();
		source.setDsType("mysql");
		when(datasource.getOne(any())).thenReturn(source);
		when(datasource.registerDataSource("test")).thenReturn(true);
		AiDataTableEntity existingView = table(8L, "v_orders");
		existingView.setObjectType("VIEW");
		existingView.setVirtualComment("每行一条明细");
		doReturn(List.of(existingView)).when(service).list(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
		doReturn(Optional.empty(), Optional.of(existingView)).when(service).getOneOpt(any(), eq(false));
		AnylineService anyline = mock(AnylineService.class);
		AnylineService.MetaDataService metadata = mock(AnylineService.MetaDataService.class);
		when(anyline.metadata()).thenReturn(metadata);
		LinkedHashMap<String, Table> tables = new LinkedHashMap<>();
		tables.put("orders", new Table("orders"));
		LinkedHashMap<String, View> views = new LinkedHashMap<>();
		views.put("v_orders", new View("v_orders"));
		doReturn(tables).when(metadata).tables(any(ConfigStore.class));
		doReturn(views).when(metadata).views(any(ConfigStore.class));
		EnvironmentWorker previousEnvironment = ConfigTable.environment;
		EnvironmentWorker environment = mock(EnvironmentWorker.class);
		when(environment.containsBean(anyString())).thenReturn(true);
		when(environment.getBean(anyString())).thenReturn(anyline);
		ConfigTable.environment = environment;
		try {
			assertThat(service.sync("test")).isTrue();
		}
		finally {
			ConfigTable.environment = previousEnvironment;
		}
		ArgumentCaptor<AiDataTableEntity> inserted = ArgumentCaptor.forClass(AiDataTableEntity.class);
		verify(mapper).insert(inserted.capture());
		assertThat(inserted.getValue().getObjectType()).isEqualTo("TABLE");
		ArgumentCaptor<ConfigStore> tableConfig = ArgumentCaptor.forClass(ConfigStore.class);
		ArgumentCaptor<ConfigStore> viewConfig = ArgumentCaptor.forClass(ConfigStore.class);
		verify(metadata).tables(tableConfig.capture());
		verify(metadata).views(viewConfig.capture());
		assertThat(tableConfig.getValue()).isNotSameAs(viewConfig.getValue());
		verify(mapper).updateById(existingView);
		assertThat(existingView.getObjectType()).isEqualTo("VIEW");
		assertThat(existingView.getVirtualComment()).isEqualTo("每行一条明细");
		verify(service, never()).removeByIds(anyCollection());
		verify(datasource).destroyDataSource("test");
	}

	@Test
	void failedViewReadDoesNotCleanUpLocalMetadataOrReportSuccess() {
		AiDatasourceService datasource = mock(AiDatasourceService.class);
		AiDataTableMapper mapper = mock(AiDataTableMapper.class);
		AiDataFieldMapper fields = mock(AiDataFieldMapper.class);
		AiDataMapper datasets = mock(AiDataMapper.class);
		AiDataTableServiceImpl service = spy(new AiDataTableServiceImpl(datasource, fields, datasets));
		ReflectionTestUtils.setField(service, "baseMapper", mapper);
		when(datasource.getOne(any())).thenReturn(new AiDatasourceEntity());
		when(datasource.registerDataSource("test")).thenReturn(true);
		AnylineService anyline = mock(AnylineService.class);
		AnylineService.MetaDataService metadata = mock(AnylineService.MetaDataService.class);
		when(anyline.metadata()).thenReturn(metadata);
		doReturn(new LinkedHashMap<>()).when(metadata).tables(any(ConfigStore.class));
		doReturn(new LinkedHashMap<>()).when(metadata).views(any(ConfigStore.class));
		AiDataTableEntity existingView = table(8L, "v_orders");
		existingView.setObjectType("VIEW");
		doReturn(List.of(existingView)).when(service).list(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
		EnvironmentWorker previousEnvironment = ConfigTable.environment;
		EnvironmentWorker environment = mock(EnvironmentWorker.class);
		when(environment.containsBean(anyString())).thenReturn(true);
		when(environment.getBean(anyString())).thenReturn(anyline);
		ConfigTable.environment = environment;
		try {
			assertThatThrownBy(() -> service.sync("test")).isInstanceOf(IllegalStateException.class);
		}
		finally {
			ConfigTable.environment = previousEnvironment;
		}
		verifyNoInteractions(mapper, fields, datasets);
		verify(datasource).destroyDataSource("test");
	}

	private AiDataTableEntity table(Long tableId, String tableName) {
		AiDataTableEntity entity = new AiDataTableEntity();
		entity.setTableId(tableId);
		entity.setTableName(tableName);
		return entity;
	}

	private AiDataFieldEntity field(Long fieldId, String fieldName) {
		AiDataFieldEntity entity = new AiDataFieldEntity();
		entity.setFieldId(fieldId);
		entity.setFieldName(fieldName);
		return entity;
	}

}
