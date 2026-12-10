package com.shiwensoft.frame.flow.service.impl;

import cn.hutool.extra.spring.SpringUtil;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.flow.dto.Node;
import com.shiwensoft.frame.flow.dto.NodeUser;
import com.shiwensoft.frame.flow.dto.ProcessNodeDataDto;
import com.shiwensoft.frame.flow.entity.Process;
import com.shiwensoft.frame.flow.mapper.ProcessNodeDataMapper;
import com.shiwensoft.frame.flow.service.IProcessService;
import com.shiwensoft.frame.flow.service.IProcessStarterService;
import com.shiwensoft.frame.flow.support.node.MultiInstanceHandler;
import com.shiwensoft.frame.flow.support.node.impl.AssignUserFixedStrategyImpl;
import com.shiwensoft.frame.flow.support.utils.ModelUtil;
import com.shiwensoft.frame.flow.support.utils.NodeUtil;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.reflection.MetaObject;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.ProcessEngineConfiguration;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.flowable.task.api.Task;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class ProcessNodeVersionTests {

	private ProcessEngine engine;

	private ProcessNodeDataServiceImpl nodes;

	private GenericApplicationContext context;

	private DataSourceTransactionManager transactions;

	private JdbcTemplate jdbc;

	private ApplicationContext previousContext;

	private ConfigurableListableBeanFactory previousBeanFactory;

	@BeforeEach
	void setUp() throws Exception {
		previousContext = SpringUtil.getApplicationContext();
		previousBeanFactory = (ConfigurableListableBeanFactory) ReflectionTestUtils.getField(SpringUtil.class,
				"beanFactory");
		TenantContextHolder.setTenantId(1L);
		JdbcDataSource dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
		dataSource.setUser("sa");
		jdbc = new JdbcTemplate(dataSource);
		jdbc.execute("create table process_node_data(id bigint primary key, flow_id varchar(255), "
				+ "process_definition_id varchar(64), tenant_id bigint, node_id varchar(50), data clob, "
				+ "del_flag varchar(1) default '0', create_time timestamp, update_time timestamp, "
				+ "unique(tenant_id, process_definition_id, node_id))");
		transactions = new DataSourceTransactionManager(dataSource);
		SpringProcessEngineConfiguration configuration = new SpringProcessEngineConfiguration();
		configuration.setDataSource(dataSource);
		configuration.setTransactionManager(transactions);
		configuration.setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_TRUE);
		configuration.setDisableIdmEngine(true);
		configuration.setDisableEventRegistry(true);
		configuration.setAsyncExecutorActivate(false);
		Map<Object, Object> beans = new HashMap<>();
		configuration.setBeans(beans);
		engine = configuration.buildProcessEngine();

		MybatisConfiguration mybatis = new MybatisConfiguration();
		mybatis.setMapUnderscoreToCamelCase(true);
		mybatis.setEnvironment(new Environment("test", new SpringManagedTransactionFactory(), dataSource));
		GlobalConfig global = new GlobalConfig();
		global.setDbConfig(new GlobalConfig.DbConfig());
		global.setMetaObjectHandler(new MetaObjectHandler() {
			@Override
			public void insertFill(MetaObject metaObject) {
				setFieldValByName("delFlag", "0", metaObject);
			}

			@Override
			public void updateFill(MetaObject metaObject) {
			}
		});
		GlobalConfigUtils.setGlobalConfig(mybatis, global);
		mybatis.addMapper(ProcessNodeDataMapper.class);
		var factory = new MybatisSqlSessionFactoryBuilder().build(mybatis);
		nodes = new ProcessNodeDataServiceImpl(engine.getRepositoryService());
		ReflectionTestUtils.setField(nodes, "baseMapper",
				new SqlSessionTemplate(factory).getMapper(ProcessNodeDataMapper.class));
		beans.put("multiInstanceHandler", new MultiInstanceHandler(nodes,
				Map.of("1AssignUserStrategy", new AssignUserFixedStrategyImpl(null)), new ObjectMapper()));
		context = new GenericApplicationContext();
		context.getBeanFactory().registerSingleton("processNodeDataService", nodes);
		context.refresh();
		SpringUtil spring = new SpringUtil();
		spring.setApplicationContext(context);
		spring.postProcessBeanFactory(context.getBeanFactory());
	}

	@AfterEach
	void tearDown() {
		// SpringUtil 优先使用静态 BeanFactory，必须与 ApplicationContext 一起恢复，避免污染后续测试。
		SpringUtil spring = new SpringUtil();
		spring.setApplicationContext(previousContext);
		spring.postProcessBeanFactory(previousBeanFactory);
		TenantContextHolder.clear();
		if (engine != null) {
			engine.close();
		}
		if (context != null) {
			context.close();
		}
		if (jdbc != null) {
			jdbc.execute("shutdown");
		}
	}

	@Test
	void oldInstanceKeepsPublishedApproverAndPermissionsAfterRepublish() {
		ProcessDefinition a = publish("leave", 1001L, "R");
		ProcessInstance old = start("leave");
		ProcessDefinition b = publish("leave", 2002L, "E");

		assertThat(engine.getRuntimeService()
			.createProcessInstanceQuery()
			.processInstanceId(old.getId())
			.singleResult()
			.getProcessDefinitionId()).isEqualTo(a.getId());
		assertThat(advance(old).getAssignee()).isEqualTo("1001");
		assertThat(advance(start("leave")).getAssignee()).isEqualTo("2002");
		assertThat(nodes.getPublishedNode(a.getId(), "approve").getData().getFormPerms()).containsEntry("amount", "R");
		assertThat(nodes.getPublishedNode(b.getId(), "approve").getData().getFormPerms()).containsEntry("amount", "E");
		assertThat(NodeUtil.publishedFormPermissions(nodes.getPublishedNode(a.getId(), "approve").getData(),
				"[{\"field\":\"amount\"},{\"children\":[{\"field\":\"extra\"}]}]"))
			.containsEntry("amount", "R")
			.containsEntry("extra", "H");
		assertThat(NodeUtil.publishedFormPermissions(nodes.getPublishedNode(a.getId(), "root").getData(),
				"[{\"field\":\"amount\"},{\"field\":\"layout\",\"children\":[{\"field\":\"nested\"},{\"field\":\"extra\"}]}]"))
			.containsEntry("amount", "E")
			.containsEntry("layout", "E")
			.containsEntry("nested", "E")
			.containsEntry("extra", "H");
		assertThat(nodes.getPublishedNode(a.getId(), "start").getData()).isNull();
		jdbc.update("delete from process_node_data where process_definition_id = ? and node_id = ?", a.getId(),
				"approve");
		assertThatThrownBy(() -> nodes.getPublishedNode(a.getId(), "approve")).isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("缺少节点版本快照：approve");
		assertThat(nodes.saveNodeData(new ProcessNodeDataDto()).getCode()).isEqualTo(1);
		assertThatThrownBy(() -> nodes.getPublishedNode("leave:0:missing", "approve"))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("缺少节点版本快照");
	}

	@Test
	void failureAfterSnapshotRollsBackDeploymentAndNodesWithoutChangingOldVersion() throws Exception {
		ProcessDefinition a = publish("leave", 1001L, "R");
		long before = jdbc.queryForObject("select count(*) from process_node_data", Long.class);
		ProcessServiceImpl target = new ProcessServiceImpl(mock(IProcessStarterService.class),
				engine.getRepositoryService(), nodes, new ObjectMapper(), null, null, null) {
			@Override
			public Process getByFlowId(String flowId) {
				return null;
			}

			@Override
			public boolean saveOrUpdate(Process process) {
				assertThat(jdbc.queryForObject("select count(*) from process_node_data", Long.class))
					.isGreaterThan(before);
				ProcessDefinition published = engine.getRepositoryService()
					.createProcessDefinitionQuery()
					.processDefinitionKey("leave")
					.latestVersion()
					.singleResult();
				assertThat(published.getId()).isNotEqualTo(a.getId());
				assertThat(nodes.getPublishedNode(published.getId(), "root").getData().getFormPerms())
					.containsEntry("amount", "E")
					.containsEntry("layout", "E")
					.containsEntry("nested", "E");
				assertThat(nodes.getPublishedNode(published.getId(), "approve").getData().getFormPerms())
					.containsEntry("amount", "R")
					.containsEntry("secret", "H")
					.containsEntry("layout", "E")
					.containsEntry("nested", "E");
				throw new IllegalStateException("simulated metadata write failure");
			}
		};
		TransactionInterceptor interceptor = new TransactionInterceptor();
		interceptor.setTransactionManager(transactions);
		interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
		ProxyFactory proxy = new ProxyFactory(target);
		proxy.addAdvice(interceptor);
		IProcessService service = (IProcessService) proxy.getProxy();
		Process request = new Process();
		request.setFlowId("leave");
		request.setName("Leave B");
		Node requestedRoot = tree(2002L, "R");
		requestedRoot.getChildren().setFormPerms(Map.of("amount", "R", "secret", "H"));
		request.setProcess(new ObjectMapper().writeValueAsString(requestedRoot));
		request.setFormItems(
				"[{\"field\":\"amount\"},{\"field\":\"secret\"},{\"field\":\"layout\",\"children\":[{\"field\":\"nested\"}]}]");
		request.setAdminList("[{\"id\":9000,\"type\":\"user\"}]");

		assertThatThrownBy(() -> service.create(request)).isInstanceOf(IllegalStateException.class)
			.hasMessage("simulated metadata write failure");
		assertThat(engine.getRepositoryService().createProcessDefinitionQuery().processDefinitionKey("leave").count())
			.isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from process_node_data", Long.class)).isEqualTo(before);
		assertThat(advance(start("leave")).getAssignee()).isEqualTo("1001");
		assertThat(nodes.getPublishedNode(a.getId(), "approve").getData().getFormPerms()).containsEntry("amount", "R");
	}

	private ProcessDefinition publish(String key, long approver, String permission) {
		return new TransactionTemplate(transactions).execute(status -> {
			Node root = tree(approver, permission);
			NodeUtil.snapshotFormPermissions(root,
					"[{\"field\":\"amount\"},{\"field\":\"layout\",\"children\":[{\"field\":\"nested\"}]}]");
			BpmnModel model = ModelUtil.buildBpmnModel(root, key, key);
			// 隔离通知/业务记录依赖；保留真实多实例表达式和节点配置读写。
			model.getMainProcess().setEventListeners(new ArrayList<>());
			for (var element : model.getMainProcess().getFlowElements()) {
				if (element instanceof UserTask task) {
					task.setTaskListeners(new ArrayList<>());
					if ("root".equals(task.getId())) {
						task.setAssignee("9000");
					}
				}
			}
			var deployment = engine.getRepositoryService()
				.createDeployment()
				.addBpmnModel(key + ".bpmn20.xml", model)
				.tenantId("1")
				.deploy();
			ProcessDefinition definition = engine.getRepositoryService()
				.createProcessDefinitionQuery()
				.deploymentId(deployment.getId())
				.singleResult();
			nodes.savePublishedNodes(definition, root);
			return definition;
		});
	}

	private Node tree(long approver, String permission) {
		Node root = new Node();
		root.setId("root");
		root.setType(0);
		root.setName("Start");
		Node approval = new Node();
		approval.setId("approve");
		approval.setName("Approve");
		approval.setType(1);
		approval.setAssignedType(1);
		approval.setMultipleMode(1);
		approval.setNodeUserList(List.of(NodeUser.builder().id(approver).type("user").build()));
		approval.setFormPerms(Map.of("amount", permission));
		root.setChildren(approval);
		return root;
	}

	private ProcessInstance start(String key) {
		return engine.getRuntimeService()
			.startProcessInstanceByKeyAndTenantId(key,
					Map.of("root", List.of(Map.of("id", 9000L, "name", "Starter", "type", "user"))), "1");
	}

	private Task advance(ProcessInstance instance) {
		Task waiting = engine.getTaskService().createTaskQuery().processInstanceId(instance.getId()).singleResult();
		engine.getTaskService().complete(waiting.getId());
		return engine.getTaskService().createTaskQuery().processInstanceId(instance.getId()).singleResult();
	}

}
