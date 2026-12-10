package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.aigc.dto.AiProofreadCheckRequest;
import com.shiwensoft.frame.aigc.dto.AiProofreadDimensionRequest;
import com.shiwensoft.frame.aigc.entity.AiProofreadCheckJobEntity;
import com.shiwensoft.frame.aigc.entity.AiProofreadCheckJobResultEntity;

import java.util.List;

/**
 * AI校对任务服务接口
 * <p>
 * 提供AI文档校对任务的核心业务逻辑,包括任务创建、异步执行、结果管理等功能。
 * 这是AI校对功能的核心服务,负责协调文档解析、AI分析、结果生成等各个环节。
 * </p>
 *
 * <p>核心功能：</p>
 * <ul>
 *   <li>任务创建与启动 - 创建任务记录并触发异步执行</li>
 *   <li>异步执行校对 - 调用AI模型进行文档分析</li>
 *   <li>敏感词检测 - 可选的敏感词快速检查</li>
 *   <li>领导人信息检查 - 可选的领导人姓名职务校验</li>
 *   <li>结果解析与存储 - 解析AI返回结果并保存到数据库</li>
 *   <li>任务状态管理 - 跟踪任务执行状态和进度</li>
 * </ul>
 *
 * @author lucent
 * @date 2025-11-17 11:15:52
 */
public interface AiProofreadCheckJobService extends IService<AiProofreadCheckJobEntity> {

    /**
     * 创建并启动AI校对任务
     * <p>
     * 这是启动校对流程的入口方法,负责创建任务记录、保存文件内容、执行敏感词检查(如果需要)、
     * 并异步触发AI校对流程。方法立即返回任务ID,实际校对过程在后台异步执行。
     * </p>
     *
     * <p>执行流程：</p>
     * <ol>
     *   <li>验证请求参数 - 确保文件内容不为空</li>
     *   <li>创建任务记录 - 初始化状态为"处理中"</li>
     *   <li>持久化文件内容 - 保存Markdown和HTML格式内容</li>
     *   <li>敏感词检查(可选) - 如果勾选了敏感词维度,先进行快速检查</li>
     *   <li>触发异步执行 - 调用executeProofreadJob方法异步执行AI校对</li>
     * </ol>
     *
     * <p>异常处理：</p>
     * <ul>
     *   <li>如果文件内容为空,抛出CheckedException</li>
     *   <li>如果保存文件内容失败,清理任务数据并抛出异常</li>
     *   <li>如果敏感词检查失败,清理任务数据并抛出异常</li>
     * </ul>
     *
     * @param request 校对请求对象,包含文件内容、文件名、选择的校对维度等信息
     * @return 新创建的任务ID,用于后续查询任务状态和结果
     * @throws com.shiwensoft.frame.common.core.exception.CheckedException 当请求参数无效或创建任务失败时
     */
    Long startProofreadJob(AiProofreadCheckRequest request);

	/**
	 * 从已保存的文档工作副本创建独立审校轮次。
	 */
	Long startProofreadRound(Long documentId, Integer roundNo, String fileName, String htmlContent,
			List<AiProofreadDimensionRequest> dimensions);

	/**
	 * 获取当前登录用户拥有的任务。
	 */
	AiProofreadCheckJobEntity getOwnedJob(Long jobId);

    /**
     * 异步执行AI校对任务
     * <p>
     * 这是校对任务的核心执行方法,在后台异步线程中运行。
     * 负责调用AI模型对文档进行分析,解析AI返回结果,并更新任务状态。
     * 方法使用@Async注解实现异步执行,不会阻塞主线程。
     * </p>
     *
     * <p>执行流程：</p>
     * <ol>
     *   <li>加载提示词模板 - 获取主校对模板和领导人检查模板(如需要)</li>
     *   <li>构建任务上下文 - 根据用户选择的维度构建校对任务列表</li>
     *   <li>获取文件内容 - 加载并清理HTML内容,去除样式和脚本</li>
     *   <li>加载提示词块 - 根据维度加载对应的提示词片段</li>
     *   <li>逐维度执行校对 - 遍历每个维度,构建提示词并调用AI模型</li>
     *   <li>领导人检查(可选) - 如果勾选了领导人维度,执行专门的领导人信息校验</li>
     *   <li>解析AI结果 - 将AI返回的JSON结果解析为结果对象</li>
     *   <li>保存结果并更新状态 - 批量保存所有结果,标记任务为完成</li>
     * </ol>
     *
     * <p>异常处理：</p>
     * <ul>
     *   <li>捕获所有异常,记录错误日志</li>
     *   <li>将任务状态更新为"失败"</li>
     *   <li>记录错误信息到任务记录中(限制500字符)</li>
     * </ul>
     *
     * @param jobId   任务ID,用于更新任务状态和保存结果
     * @param request 校对请求对象,包含文件内容和选择的维度等信息
     * @param tenantId 租户ID
     */
    void executeProofreadJob(Long jobId, AiProofreadCheckRequest request, Long tenantId);

    /**
     * 查询任务详情(文件内容返回HTML格式)
     * <p>
     * 获取任务的完整信息,并将文件内容字段替换为HTML格式,方便前端直接展示。
     * 如果任务记录中的文件内容不是HTML格式,会从文件内容表中加载HTML版本。
     * </p>
     *
     * @param jobId 任务ID
     * @return 任务实体对象,其中fileContent字段为HTML格式内容;如果任务不存在返回null
     */
    AiProofreadCheckJobEntity getJobDetailWithHtml(Long jobId);

    /**
     * 执行敏感词检查
     *
	 * @param id            任务ID
	 * @param storedContent 待检查的内容
	 * @return 待随整轮一起提交的敏感词命中
	 */
    List<AiProofreadCheckJobResultEntity> performSensitiveWordCheck(Long id, String storedContent);
}
