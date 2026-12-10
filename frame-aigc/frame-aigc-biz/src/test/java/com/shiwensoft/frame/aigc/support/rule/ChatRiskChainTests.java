package com.shiwensoft.frame.aigc.support.rule;

import com.yomahub.liteflow.builder.el.LiteFlowChainELBuilder;
import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.core.NodeBooleanComponent;
import com.yomahub.liteflow.core.NodeComponent;
import com.yomahub.liteflow.enums.NodeTypeEnum;
import com.yomahub.liteflow.flow.FlowBus;
import com.yomahub.liteflow.property.LiteflowConfig;
import com.yomahub.liteflow.spi.spring.SpringAware;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;

import javax.xml.parsers.DocumentBuilderFactory;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class ChatRiskChainTests {

	private static FlowExecutor executor;
	private static GenericApplicationContext context;

	@BeforeAll
	static void initialize() throws Exception {
		LiteflowConfig config = new LiteflowConfig();
		config.setPrintBanner(false);
		context = new GenericApplicationContext();
		context.registerBean(LiteflowConfig.class, () -> config);
		context.refresh();
		new SpringAware().setApplicationContext(context);
		FlowBus.cleanCache();
		executor = new FlowExecutor(config);
		FlowBus.addNode("isNoLimit", "isNoLimit", NodeTypeEnum.BOOLEAN, Whitelist.class);
		FlowBus.addNode("isInner", "isInner", NodeTypeEnum.BOOLEAN, Internal.class);
		for (String id : List.of("noLimit", "sensitive", "user", "ip", "tokens")) {
			FlowBus.addNode(id, id, NodeTypeEnum.COMMON, Check.class);
		}
		try (var stream = ChatRiskChainTests.class.getResourceAsStream("/rules/chat-rule.xml")) {
			String el = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stream)
				.getElementsByTagName("chain").item(0).getTextContent();
			LiteFlowChainELBuilder.createChain().setChainId("chat").setEL(el).build();
		}
	}

	@AfterAll
	static void cleanup() {
		FlowBus.cleanCache();
		context.close();
	}

	@Test
	void whitelistSkipsEveryRiskCheck() {
		var request = new Request(true);
		assertThat(executor.execute2Resp("chat", request).isSuccess()).isTrue();
		assertThat(request.visited).containsExactly("isNoLimit", "noLimit");
	}

	@Test
	void ordinaryUserStillFailsSensitiveCheck() {
		var request = new Request(false);
		assertThat(executor.execute2Resp("chat", request).isSuccess()).isFalse();
		assertThat(request.visited).containsExactly("isNoLimit", "sensitive");
	}

	private record Request(boolean whitelist, List<String> visited) {
		Request(boolean whitelist) {
			this(whitelist, new CopyOnWriteArrayList<>());
		}
	}

	public static class Whitelist extends NodeBooleanComponent {
		@Override
		public boolean processBoolean() {
			Request request = getRequestData();
			request.visited.add(getNodeId());
			return request.whitelist;
		}
	}

	public static class Internal extends NodeBooleanComponent {
		@Override
		public boolean processBoolean() {
			Request request = getRequestData();
			request.visited.add(getNodeId());
			return true;
		}
	}

	public static class Check extends NodeComponent {
		@Override
		public void process() {
			Request request = getRequestData();
			request.visited.add(getNodeId());
			if (!"noLimit".equals(getNodeId())) {
				throw new IllegalStateException("Simulated risk rejection: " + getNodeId());
			}
		}
	}

}
