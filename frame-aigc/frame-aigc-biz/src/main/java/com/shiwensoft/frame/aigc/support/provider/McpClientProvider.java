package com.shiwensoft.frame.aigc.support.provider;

import cn.hutool.core.util.EnumUtil;
import cn.hutool.core.util.StrUtil;
import com.github.houbb.heaven.util.util.OsUtil;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.McpDefaultCommandEnums;
import com.shiwensoft.frame.aigc.constant.McpTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiMcpConfigEntity;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.logging.DefaultMcpLogMessageHandler;
import dev.langchain4j.mcp.client.transport.McpTransport;
import dev.langchain4j.mcp.client.transport.http.StreamableHttpMcpTransport;
import dev.langchain4j.mcp.client.transport.stdio.StdioMcpTransport;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * MCP客户端提供者
 * <p>
 * 负责创建、缓存和管理MCP（Model Context Protocol）客户端实例 支持Streamable HTTP和STDIO通信方式，避免重复创建客户端，提升性能
 * 历史 SSE 配置按 Streamable HTTP 处理。提供客户端生命周期管理功能
 *
 * @author frame
 * @date 2025/07/11
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class McpClientProvider {

	private final AiKnowledgeProperties knowledgeProperties;

	/**
	 * MCP客户端缓存池 key为MCP配置ID，value为带引用计数的客户端实例
	 */
	private final ConcurrentMap<Long, ClientHolder> mcpClientMap = new ConcurrentHashMap<>();

	/**
	 * 获取或创建MCP客户端租约
	 * <p>
	 * 如果客户端已存在于缓存中则复用，否则创建新的客户端实例并缓存。租约关闭后才允许回收已退役客户端。
	 * @param mcpConfig MCP配置信息
	 * @return MCP客户端租约，创建失败时返回 {@code null}
	 */
	public McpClientLease acquireMcpClient(AiMcpConfigEntity mcpConfig) {
		Long cacheKey = Objects.requireNonNull(mcpConfig.getMcpId(), "MCP配置ID不能为空");
		ClientHolder holder = mcpClientMap.compute(cacheKey, (key, current) -> {
			ClientHolder available = current;
			if (available == null) {
				log.info("创建新的MCP客户端: {}", mcpConfig.getName());
				McpClient client = createMcpClient(mcpConfig);
				if (client == null) {
					return null;
				}
				available = new ClientHolder(client);
			}
			available.retain();
			return available;
		});
		return holder == null ? null : new McpClientLease(holder);
	}

	/**
	 * 移除指定的MCP客户端缓存
	 * <p>
	 * 用于配置更新或客户端失效时清理缓存
	 * @param mcpConfig MCP配置信息
	 */
	public void removeMcpClient(AiMcpConfigEntity mcpConfig) {
		if (mcpConfig == null || mcpConfig.getMcpId() == null) {
			return;
		}
		ClientHolder removed = mcpClientMap.remove(mcpConfig.getMcpId());
		if (removed != null) {
			removed.retire();
			log.info("移除并回收MCP客户端缓存: {}", mcpConfig.getName());
		}
	}

	/**
	 * 清空所有MCP客户端缓存
	 * <p>
	 * 用于系统重置或批量更新配置时使用
	 */
	public void clearAllMcpClients() {
		mcpClientMap.forEach((key, holder) -> {
			if (mcpClientMap.remove(key, holder)) {
				holder.retire();
			}
		});
		log.info("清空并回收所有MCP客户端缓存");
	}

	/**
	 * 应用关闭时释放所有 MCP 客户端。
	 */
	@PreDestroy
	public void destroy() {
		mcpClientMap.forEach((key, holder) -> {
			if (mcpClientMap.remove(key, holder)) {
				holder.close();
			}
		});
		log.info("关闭所有MCP客户端");
	}

	/**
	 * 创建MCP客户端实例
	 * <p>
	 * 根据配置的通信类型（Streamable HTTP或STDIO）创建对应的传输器和客户端。历史 SSE
	 * 配置按 Streamable HTTP 处理。
	 * @param mcpConfig MCP配置信息
	 * @return MCP客户端实例；传输器构建失败时返回 {@code null}
	 * @throws IllegalArgumentException 当 {@code mcpType} 不是 Streamable HTTP、历史 SSE 或 STDIO
	 * 时
	 */
	protected McpClient createMcpClient(AiMcpConfigEntity mcpConfig) {
		// 根据MCP类型创建适当的传输器
		McpTransport transport = null;
		try {
			if (McpTypeEnums.STEAMABLE.getType().equals(mcpConfig.getMcpType())
					|| McpTypeEnums.SSE.getType().equals(mcpConfig.getMcpType())) {
				transport = createStreamableTransport(mcpConfig);
			}
			else if (McpTypeEnums.STDIO.getType().equals(mcpConfig.getMcpType())) {
				transport = createStdioTransport(mcpConfig);
			}
			else {
				throw new IllegalArgumentException("不支持的 MCP 通信类型: " + mcpConfig.getMcpType());
			}
			transport = McpToolsListSchemaCompatTransport.wrap(transport);

			return new DefaultMcpClient.Builder().key(mcpConfig.getMcpId().toString()).transport(transport)
				.logHandler(new DefaultMcpLogMessageHandler())
				.build();
		}
		catch (Exception e) {
			closeTransport(transport);
			log.error("创建MCP客户端失败: {}, 错误信息: {}", mcpConfig.getName(), e.getMessage(), e);
			return null;
		}
	}

	private void closeTransport(McpTransport transport) {
		if (transport == null) {
			return;
		}
		try {
			transport.close();
		}
		catch (Exception ex) {
			log.warn("关闭 MCP transport 失败", ex);
		}
	}

	/**
	 * 创建Streamable HTTP传输的McpTransport对象
	 * @param mcpConfig Mcp配置实体
	 * @return Streamable HTTP传输的McpTransport对象
	 */
	private McpTransport createStreamableTransport(AiMcpConfigEntity mcpConfig) {
		Map<String, String> envMap = parseEnvironmentVariables(mcpConfig, ":");

		return new StreamableHttpMcpTransport.Builder().url(mcpConfig.getSseUrl())
			.customHeaders(envMap)
			.logRequests(knowledgeProperties.isShowLog())
			.logResponses(knowledgeProperties.isShowLog())
			.build();
	}

	/**
	 * 创建STDIO传输器
	 * <p>
	 * 用于标准输入输出的子进程通信方式
	 */
	private McpTransport createStdioTransport(AiMcpConfigEntity mcpConfig) {
		List<String> command = buildCommand(mcpConfig);
		Map<String, String> envMap = parseEnvironmentVariables(mcpConfig, "=");

		return new StdioMcpTransport.Builder().command(command)
			.environment(envMap)
			.logEvents(knowledgeProperties.isShowLog())
			.build();
	}

	/**
	 * 构建命令行参数列表
	 * <p>
	 * 根据操作系统和配置构建完整的命令行参数
	 */
	private List<String> buildCommand(AiMcpConfigEntity mcpConfig) {
		List<String> command = new ArrayList<>();

		// Windows系统需要通过cmd执行
		if (OsUtil.isWindows()) {
			command.add("cmd.exe");
			command.add("/c");
		}
		command.add(mcpConfig.getCommand());

		// 处理预定义的默认命令
		McpDefaultCommandEnums commandEnum = EnumUtil.fromStringQuietly(McpDefaultCommandEnums.class,
				mcpConfig.getCommand());

		if (Objects.nonNull(commandEnum)) {
			command.add(commandEnum.command);
		}

		// 添加额外的命令参数
		if (StrUtil.isNotBlank(mcpConfig.getParameters())) {
			List<String> paramsList = StrUtil.split(mcpConfig.getParameters(), StrUtil.LF);
			command.addAll(paramsList);
		}

		return command;
	}

	/**
	 * 解析环境变量配置
	 * <p>
	 * 将配置中的环境变量字符串解析为键值对映射
	 */
	private Map<String, String> parseEnvironmentVariables(AiMcpConfigEntity mcpConfig, String delimiter) {
		Map<String, String> envMap = new HashMap<>();

		if (StrUtil.isNotBlank(mcpConfig.getEnvironmentVariables())) {
			List<String> envList = StrUtil.split(mcpConfig.getEnvironmentVariables(), StrUtil.LF);
			for (String env : envList) {
				List<String> envPair = StrUtil.split(env, delimiter);
				if (envPair.size() >= 2) {
					envMap.put(envPair.get(0), envPair.get(1));
				}
			}
		}

		return envMap;
	}

	/**
	 * MCP 客户端使用租约。
	 * <p>
	 * 持有一次引用计数；{@link #close()} 只释放本租约，客户端在引用归零且已退役后才关闭。
	 */
	public static final class McpClientLease implements AutoCloseable {

		private final ClientHolder holder;

		private final AtomicBoolean closed = new AtomicBoolean();

		private McpClientLease(ClientHolder holder) {
			this.holder = holder;
		}

		/**
		 * 返回本次租约绑定的 MCP 客户端。
		 * @return 非 null 的共享客户端；关闭租约后仍可能被其他租约使用，不得在 {@link #close()} 之后继续调用
		 */
		public McpClient client() {
			return holder.client;
		}

		/**
		 * 释放本租约的引用计数。重复调用无效，不会关闭仍被其他租约持有的客户端。
		 */
		@Override
		public void close() {
			if (closed.compareAndSet(false, true)) {
				holder.release();
			}
		}
	}

	private static final class ClientHolder {

		private final McpClient client;

		private final AtomicInteger references = new AtomicInteger();

		private final AtomicBoolean retired = new AtomicBoolean();

		private final AtomicBoolean closed = new AtomicBoolean();

		private ClientHolder(McpClient client) {
			this.client = client;
		}

		private void retain() {
			references.incrementAndGet();
		}

		private void release() {
			int remaining = references.decrementAndGet();
			if (remaining < 0) {
				throw new IllegalStateException("MCP客户端租约被重复释放");
			}
			if (remaining == 0 && retired.get()) {
				close();
			}
		}

		private void retire() {
			retired.set(true);
			if (references.get() == 0) {
				close();
			}
		}

		private void close() {
			if (!closed.compareAndSet(false, true)) {
				return;
			}
			try {
				client.close();
			}
			catch (Exception ex) {
				log.warn("关闭 MCP 客户端失败: {}", client.key(), ex);
			}
		}
	}

}
