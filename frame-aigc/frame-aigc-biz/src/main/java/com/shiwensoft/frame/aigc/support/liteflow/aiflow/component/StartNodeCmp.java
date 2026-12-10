package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

/**
 * 开始节点 LiteFlow 组件
 * <p>
 * 流程的入口节点，负责初始化流程参数
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@LiteflowComponent(AiFlowNodeConstants.START)
public class StartNodeCmp extends AbstractAiFlowNodeComponent {

    /**
     * 执行开始节点逻辑
     * <p>
     * 获取上下文中的参数并传递给后续节点
     *
     * @param node    节点定义
     * @param context 执行上下文
     * @return 包含输入参数的结果
     */
    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) {
        log.info("流程开始执行: flowId={}", context.getFlowId());

        // 获取流程输入参数
        Map<String, Object> params = context.getParameters();

        // 返回参数作为开始节点的输出
        return Dict.create().set(FlowConstant.RESULT, params).set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
    }

}
