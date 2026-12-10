package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.RequestMetadata;
import org.springframework.http.ResponseEntity;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 标准 OpenAI 协议反向代理服务。
 *
 * @author frame
 * @date 2026/08/14
 */
public interface OpenAIProxyService {

	/**
	 * 按请求中的原始模型名解析当前租户厂商配置，经额度治理后透明转发对话请求。
	 * @param requestBody 原始 JSON 请求体，必须包含 model
	 * @param metadata 客户端 IP 与 User-Agent，允许字段为 null，写入账本
	 * @return 上游或网关错误的状态、响应头与响应数据流
	 */
	Mono<ResponseEntity<Flux<byte[]>>> chatCompletions(byte[] requestBody, RequestMetadata metadata);

	/**
	 * 解析图片模型配置并转发统一 OpenAI 超集图片请求；带 image 参考图时按厂商协议转换后转发，
	 * 未带 model 时使用当前租户默认图片模型并回填上游请求。
	 * @param requestBody 原始 JSON 请求体，model 可省略
	 * @param metadata 客户端 IP 与 User-Agent
	 * @return 上游或网关错误的状态、响应头与响应数据流
	 */
	Mono<ResponseEntity<Flux<byte[]>>> imageGenerations(byte[] requestBody, RequestMetadata metadata);

}
