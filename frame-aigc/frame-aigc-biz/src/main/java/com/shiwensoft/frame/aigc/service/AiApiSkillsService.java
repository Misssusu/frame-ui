package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.aigc.dto.AiGenerateSkillsDTO;
import com.shiwensoft.frame.aigc.entity.AiApiSkills;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;
import java.util.Map;

/**
 * 接口技能服务：管理接口描述、生成技能内容并读取受控来源的 OpenAPI 文档。 调用方负责登录与业务权限校验，本服务负责文档来源校验，不接受任意 URL。
 *
 * @author frame
 * @date 2026-03-23
 */
public interface AiApiSkillsService extends IService<AiApiSkills> {

	/**
	 * 查询本应用或注册中心中提供接口文档的服务。 单体返回本应用；微服务仅返回至少一个实例声明 spring-doc 元数据的服务。
	 * 此列表不保证文档端点当前可读，也不按用户过滤，调用方须先完成权限校验。
	 * @return 非 null 的服务列表；单体仅含 local，微服务按服务标识排序且可能为空
	 * @throws IllegalStateException 微服务模式未启用服务发现
	 * @throws RuntimeException 注册中心查询失败
	 */
	List<SchemaService> listServices();

	/**
	 * 读取指定服务的 OpenAPI 文档，仅接受已知服务标识，不接受客户端 URL。 单体复用本应用 SpringDoc，微服务访问注册实例的内部文档端点，不经过公网
	 * Nginx。
	 * @param serviceId 非 null 的服务标识：单体必须为 local，微服务必须为注册中心中已知的服务 id
	 * @param request 非 null 的当前 HTTP 请求，单体模式据此计算文档地址与语言，微服务模式不使用
	 * @return 非 null 的 OpenAPI 3 文档，保留来源中的 paths、components 和 servers
	 * @throws IllegalArgumentException 服务标识未知或没有可用文档实例
	 * @throws IllegalStateException 服务发现或文档未启用、文档响应非 200、解析失败或格式无效
	 * @throws RuntimeException 注册中心查询或内部 HTTP 通信失败
	 */
	Map<String, Object> getSchema(String serviceId, HttpServletRequest request);

	/**
	 * 接口技能可选择的文档服务，不包含内部网络地址。
	 *
	 * @param id 文档读取标识：单体为 local，微服务为注册中心服务 id
	 * @param name 展示名称：单体为应用名称，微服务为注册中心服务 id
	 */
	record SchemaService(String id, String name) {
	}

	/**
	 * 根据 method 和 path 查询接口描述
	 * @param method HTTP方法
	 * @param path 接口路径
	 * @return 接口描述
	 */
	AiApiSkills getByMethodAndPath(String method, String path);

	/**
	 * 批量查询接口描述
	 * @param requests 请求列表，包含 method 和 path
	 * @return Map<"method:path", AiApiSkills>
	 */
	Map<String, AiApiSkills> batchGetByMethodAndPath(List<Map<String, String>> requests);

	/**
	 * 保存或更新接口描述（upsert）
	 * @param apiSkills 接口描述
	 * @return 是否成功
	 */
	boolean saveOrUpdateByMethodAndPath(AiApiSkills apiSkills);

	/**
	 * 根据 method 和 path 删除接口描述
	 * @param method HTTP方法
	 * @param path 接口路径
	 * @return 是否成功
	 */
	boolean deleteByMethodAndPath(String method, String path);

	/**
	 * 生成 Skills Markdown 文档
	 * @param request 包含接口列表、OpenAPI components、baseUrl
	 * @return FreeMarker 渲染后的 Markdown 字符串
	 */
	String generateSkillsMarkdown(AiGenerateSkillsDTO request);

}
