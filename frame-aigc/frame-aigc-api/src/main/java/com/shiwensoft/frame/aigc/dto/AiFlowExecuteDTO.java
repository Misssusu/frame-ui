package com.shiwensoft.frame.aigc.dto;

import cn.hutool.core.lang.Dict;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.util.List;

/**
 * AI流程执行数据传输对象
 * <p>
 * 用于AI工作流的执行控制，支持流式处理标记和嵌套流程递归校验
 *
 * @author frame
 * @date 2026-04-24
 */
@Data
public class AiFlowExecuteDTO {

    /**
     * 流程ID 需要执行的AI工作流唯一标识
     */
    private Long id;

    /**
     * 会话ID 用于关联同一次对话的多轮交互
     */
    private String conversationId;

    /** 服务端从发起流程的 HTTP 请求读取，供异步节点记账。 */
    @JsonIgnore
    private String clientIp;

    /**
     * 外部访问密钥 用于公开流程执行时的安全校验
     */
    private String accessKey;

    /**
     * 执行参数 流程执行所需的输入参数集合
     */
    private Dict params;

    /**
     * 环境配置 流程执行的环境变量配置
     */
    private Dict envs;

    /**
     * 是否流式处理 true：流式返回结果，false：等待完整结果
     */
    private boolean stream;

    /**
     * 嵌套流程调用链 按父到子的顺序记录已进入的流程ID，用于运行时递归校验
     */
    private List<Long> flowChainIds;

    /**
     * 画布 DSL 设计器试运行时携带的未保存画布内容；为空时执行数据库中的已保存版本。
     * 仅允许有编辑权限的内部用户使用，执行过程不写库。
     */
    private String dsl;

}
