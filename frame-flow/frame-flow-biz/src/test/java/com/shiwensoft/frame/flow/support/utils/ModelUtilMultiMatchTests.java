package com.shiwensoft.frame.flow.support.utils;

import cn.hutool.extra.spring.SpringUtil;
import com.baomidou.mybatisplus.extension.conditions.update.LambdaUpdateChainWrapper;
import com.shiwensoft.frame.flow.entity.ProcessNodeRecord;
import com.shiwensoft.frame.flow.entity.ProcessNodeRecordAssignUser;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.flow.dto.Node;
import com.shiwensoft.frame.flow.dto.Refuse;
import com.shiwensoft.frame.flow.service.IProcessNodeDataService;
import com.shiwensoft.frame.flow.service.IProcessNodeRecordService;
import com.shiwensoft.frame.flow.service.IProcessNodeRecordAssignUserService;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.ExclusiveGateway;
import org.flowable.bpmn.model.InclusiveGateway;
import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.ProcessEngineConfiguration;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.context.ApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.flowable.spring.SpringProcessEngineConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 条件分支多选（包容网关）在真实 Flowable 引擎上的执行语义。
 */
class ModelUtilMultiMatchTests {

	private ProcessEngine engine;

	private IProcessNodeDataService nodes;

	private ApplicationContext previousContext;

	private GenericApplicationContext context;

	@BeforeEach
	void setUp() {
		JdbcDataSource dataSource = new JdbcDataSource();
		dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
		dataSource.setUser("sa");
		SpringProcessEngineConfiguration configuration = new SpringProcessEngineConfiguration();
		configuration.setDataSource(dataSource);
		configuration.setTransactionManager(new DataSourceTransactionManager(dataSource));
		configuration.setDatabaseSchemaUpdate(ProcessEngineConfiguration.DB_SCHEMA_UPDATE_TRUE);
		configuration.setDisableIdmEngine(true);
		configuration.setDisableEventRegistry(true);
		configuration.setAsyncExecutorActivate(false);
		engine = configuration.buildProcessEngine();

		nodes = mock(IProcessNodeDataService.class);
		previousContext = SpringUtil.getApplicationContext();
		context = new GenericApplicationContext();
		context.getBeanFactory().registerSingleton("runtimeService", engine.getRuntimeService());
		context.getBeanFactory().registerSingleton("processNodeDataService", nodes);
		// set/eq 泛型返回值擦除为 Object，RETURNS_SELF 不会返回自身；链式调用返回 mock，终结的 update 返回 true
		Answer<Object> chain = invocation -> "update".equals(invocation.getMethod().getName()) ? true
				: invocation.getMock();
		IProcessNodeRecordService records = mock(IProcessNodeRecordService.class);
		LambdaUpdateChainWrapper<ProcessNodeRecord> recordUpdate = mock(LambdaUpdateChainWrapper.class, chain);
		when(records.lambdaUpdate()).thenReturn(recordUpdate);
		IProcessNodeRecordAssignUserService assignments = mock(IProcessNodeRecordAssignUserService.class);
		LambdaUpdateChainWrapper<ProcessNodeRecordAssignUser> assignmentUpdate = mock(LambdaUpdateChainWrapper.class,
				chain);
		when(assignments.lambdaUpdate()).thenReturn(assignmentUpdate);
		context.getBeanFactory().registerSingleton("processNodeRecordService", records);
		context.getBeanFactory().registerSingleton("processNodeRecordAssignUserService", assignments);
		context.refresh();
		new SpringUtil().setApplicationContext(context);
	}

	@AfterEach
	void tearDown() {
		new SpringUtil().setApplicationContext(previousContext);
		context.close();
		engine.close();
	}

	@Test
	void multiMatchBuildsPairedInclusiveGateways() {
		BpmnModel model = ModelUtil.buildBpmnModel(tree(true, approval("a"), approval("b"), approval("other")), "f",
				"f");
		assertThat(model.getMainProcess().getFlowElement("gw")).isInstanceOf(InclusiveGateway.class);
		assertThat(model.getMainProcess().getFlowElement("gw_merge_gateway")).isInstanceOf(InclusiveGateway.class);

		BpmnModel single = ModelUtil.buildBpmnModel(tree(false, approval("a"), approval("b"), approval("other")), "f",
				"f");
		assertThat(single.getMainProcess().getFlowElement("gw")).isInstanceOf(ExclusiveGateway.class);
		assertThat(single.getMainProcess().getFlowElement("gw_merge_gateway")).isInstanceOf(ExclusiveGateway.class);
	}

	@Test
	void multiMatchRunsEveryHitBranchAndJoinsOnce() {
		ProcessInstance instance = submit(tree(true, approval("a"), approval("b"), approval("other")), 200, "it");

		assertThat(activeTaskKeys(instance)).containsExactlyInAnyOrder("a", "b");
		complete(instance, "a");
		assertThat(activeTaskKeys(instance)).containsExactly("b");
		complete(instance, "b");
		assertThat(activeTaskKeys(instance)).containsExactly("after");
	}

	@Test
	void multiMatchFallsBackToOtherBranchWhenNothingHits() {
		ProcessInstance instance = submit(tree(true, approval("a"), approval("b"), approval("other")), 1, "hr");

		assertThat(activeTaskKeys(instance)).containsExactly("other");
		complete(instance, "other");
		assertThat(activeTaskKeys(instance)).containsExactly("after");
	}

	@Test
	void multiMatchEmptyHitBranchGoesStraightToJoin() {
		ProcessInstance instance = submit(tree(true, approval("a"), null, approval("other")), 200, "it");

		assertThat(activeTaskKeys(instance)).containsExactly("a");
		complete(instance, "a");
		assertThat(activeTaskKeys(instance)).containsExactly("after");
	}

	@Test
	void multiMatchSupportsNestedConditionBranch() {
		Node nested = new Node();
		nested.setId("inner");
		nested.setType(4);
		nested.setName("inner");
		nested.setConditionNodes(List.of(branch("inner_hit", "amount > 100", approval("b1")),
				branch("inner_else", null, approval("b2"))));
		ProcessInstance instance = submit(tree(true, approval("a"), nested, approval("other")), 200, "it");

		assertThat(activeTaskKeys(instance)).containsExactlyInAnyOrder("a", "b1");
		complete(instance, "b1");
		complete(instance, "a");
		assertThat(activeTaskKeys(instance)).containsExactly("after");
	}

	@Test
	void singleMatchKeepsOnlyFirstHitBranch() {
		ProcessInstance instance = submit(tree(false, approval("a"), approval("b"), approval("other")), 200, "it");

		assertThat(activeTaskKeys(instance)).containsExactly("a");
	}

	@Test
	void rejectToStarterInsideMultiMatchDropsSiblingBranches() {
		Refuse refuse = new Refuse();
		refuse.setHandler("TO_START");
		Node rejectConfig = new Node();
		rejectConfig.setRefuse(refuse);
		when(nodes.getPublishedNode(anyString(), eq("a"))).thenReturn(R.ok(rejectConfig));
		ProcessInstance instance = submit(tree(true, approval("a"), approval("b"), approval("other")), 200, "it");

		engine.getTaskService().complete(task(instance, "a").getId(), Map.of("a_approve_condition", false));
		assertThat(activeTaskKeys(instance)).containsExactly("root");

		engine.getTaskService().complete(task(instance, "root").getId(), Map.of("a_approve_condition", true));
		assertThat(activeTaskKeys(instance)).containsExactlyInAnyOrder("a", "b");
		complete(instance, "a");
		assertThat(activeTaskKeys(instance)).containsExactly("b");
		complete(instance, "b");
		assertThat(activeTaskKeys(instance)).containsExactly("after");
	}

	@Test
	void rejectToStarterOnSinglePathStopsAtRoot() {
		Refuse refuse = new Refuse();
		refuse.setHandler("TO_START");
		Node rejectConfig = new Node();
		rejectConfig.setRefuse(refuse);
		when(nodes.getPublishedNode(anyString(), eq("a"))).thenReturn(R.ok(rejectConfig));
		Node root = tree(false, approval("x"), approval("y"), approval("z"));
		Node a = approval("a");
		a.setChildren(approval("after"));
		root.setChildren(a);
		ProcessInstance instance = submit(root, 200, "it");

		engine.getTaskService().complete(task(instance, "a").getId(), Map.of("a_approve_condition", false));
		assertThat(activeTaskKeys(instance)).containsExactly("root");
	}

	@Test
	void rejectToStarterAfterSiblingWaitsAtJoin() {
		Refuse refuse = new Refuse();
		refuse.setHandler("TO_START");
		Node rejectConfig = new Node();
		rejectConfig.setRefuse(refuse);
		when(nodes.getPublishedNode(anyString(), eq("a"))).thenReturn(R.ok(rejectConfig));
		ProcessInstance instance = submit(tree(true, approval("a"), approval("b"), approval("other")), 200, "it");
		complete(instance, "b");

		engine.getTaskService().complete(task(instance, "a").getId(), Map.of("a_approve_condition", false));
		assertThat(activeTaskKeys(instance)).containsExactly("root");

		engine.getTaskService().complete(task(instance, "root").getId(), Map.of("a_approve_condition", true));
		assertThat(activeTaskKeys(instance)).containsExactlyInAnyOrder("a", "b");
		complete(instance, "a");
		assertThat(activeTaskKeys(instance)).containsExactly("b");
		complete(instance, "b");
		assertThat(activeTaskKeys(instance)).containsExactly("after");
	}

	@Test
	void rejectToStarterInsideParallelDropsSiblingBranches() {
		Refuse refuse = new Refuse();
		refuse.setHandler("TO_START");
		Node rejectConfig = new Node();
		rejectConfig.setRefuse(refuse);
		when(nodes.getPublishedNode(anyString(), eq("a"))).thenReturn(R.ok(rejectConfig));
		Node root = tree(false, approval("a"), approval("b"), approval("other"));
		Node parallel = root.getChildren();
		parallel.setType(5);
		parallel.setConditionNodes(List.of(branch("ca", null, approval("a")), branch("cb", null, approval("b"))));
		ProcessInstance instance = submit(root, 200, "it");

		engine.getTaskService().complete(task(instance, "a").getId(), Map.of("a_approve_condition", false));
		assertThat(activeTaskKeys(instance)).containsExactly("root");

		engine.getTaskService().complete(task(instance, "root").getId(), Map.of("a_approve_condition", true));
		complete(instance, "a");
		assertThat(activeTaskKeys(instance)).containsExactly("b");
		complete(instance, "b");
		assertThat(activeTaskKeys(instance)).containsExactly("after");
	}

	/**
	 * root → gw(a: amount > 100 | b: dept == 'it' | 其他情况) → after → end
	 */
	private Node tree(boolean multiMatch, Node a, Node b, Node other) {
		Node gateway = new Node();
		gateway.setId("gw");
		gateway.setType(4);
		gateway.setName("gw");
		gateway.setMultiMatch(multiMatch);
		gateway.setConditionNodes(List.of(branch("ca", "amount > 100", a), branch("cb", "dept == 'it'", b),
				branch("cother", null, other)));
		gateway.setChildren(approval("after"));
		Node root = new Node();
		root.setId("root");
		root.setType(0);
		root.setName("root");
		root.setChildren(gateway);
		return root;
	}

	private Node branch(String id, String expression, Node child) {
		Node branch = new Node();
		branch.setId(id);
		branch.setType(3);
		branch.setName(id);
		branch.setConditionType(1);
		branch.setExpressionText(expression);
		branch.setChildren(child);
		return branch;
	}

	private Node approval(String id) {
		Node approval = new Node();
		approval.setId(id);
		approval.setType(1);
		approval.setName(id);
		approval.setMultipleMode(1);
		return approval;
	}

	/**
	 * 部署后发起并提交发起人节点；保留多实例执行树，隔离人员解析和业务监听器。
	 */
	private ProcessInstance submit(Node root, int amount, String dept) {
		BpmnModel model = ModelUtil.buildBpmnModel(root, "f", "f");
		model.getMainProcess().setEventListeners(new ArrayList<>());
		for (var element : model.getMainProcess().getFlowElements()) {
			if (element instanceof UserTask task) {
				task.setTaskListeners(new ArrayList<>());
				if (Objects.nonNull(task.getLoopCharacteristics())) {
					task.getLoopCharacteristics().setInputDataItem("${assignees}");
					task.getLoopCharacteristics().setCompletionCondition("${nrOfCompletedInstances == nrOfInstances}");
				}
				task.setAssignee("9000");
			}
		}
		engine.getRepositoryService().createDeployment().addBpmnModel("f.bpmn20.xml", model).deploy();
		ProcessInstance instance = engine.getRuntimeService()
			.startProcessInstanceByKey("f", Map.of("amount", amount, "dept", dept, "assignees", List.of("9000")));
		complete(instance, "root");
		return instance;
	}

	private void complete(ProcessInstance instance, String key) {
		engine.getTaskService().complete(task(instance, key).getId());
	}

	private Task task(ProcessInstance instance, String key) {
		return engine.getTaskService()
			.createTaskQuery()
			.processInstanceId(instance.getId())
			.taskDefinitionKey(key)
			.singleResult();
	}

	private List<String> activeTaskKeys(ProcessInstance instance) {
		return engine.getTaskService()
			.createTaskQuery()
			.processInstanceId(instance.getId())
			.list()
			.stream()
			.map(Task::getTaskDefinitionKey)
			.toList();
	}

}
