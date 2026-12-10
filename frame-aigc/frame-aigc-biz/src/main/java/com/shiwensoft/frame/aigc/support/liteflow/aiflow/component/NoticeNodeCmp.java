package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import com.shiwensoft.frame.admin.api.dto.MessageHookDTO;
import com.shiwensoft.frame.admin.api.feign.RemoteMessageService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiNoticeNode;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 消息通知节点 LiteFlow 组件
 * <p>
 * 用于在流程中发送消息通知，支持模板变量替换
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.NOTICE)
public class NoticeNodeCmp extends AbstractAiFlowNodeComponent {

    private final RemoteMessageService remoteMessageService;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) throws Exception {
        try {
            // 节点配置验证
            AiNoticeNode config = node.getNoticeParams();
            if (config == null || config.getTemplateCode() == null) {
                throw FlowException.invalidParam("消息节点配置无效");
            }

            // 获取输入参数
            Dict variables = getInputVariables(node, context);

            // 构建消息 Hook DTO
            MessageHookDTO messageHookDTO = new MessageHookDTO();
            messageHookDTO.setBizCode(config.getTemplateId());

            // 使用模板引擎渲染消息内容
            String render = FreeMarkerKit.render(config.getTemplateCode(), variables);
            messageHookDTO.setMessageContent(render);
            messageHookDTO.setMessageType("text");

            log.info("消息节点[{}]开始发送通知: templateId={}", node.getId(), config.getTemplateId());

            // 发送消息
            remoteMessageService.sendHook(messageHookDTO);

            log.info("消息节点[{}]通知发送成功", node.getId());

            // 返回结果
            return Dict.create()
                    .set(FlowConstant.RESULT, true)
                    .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());

        } catch (FlowException e) {
            throw e;
        } catch (Exception e) {
            log.error("消息节点[{}]执行失败", node.getId(), e);
            throw FlowException.nodeError(node.getId(), "[消息节点] -> " + e.getMessage());
        }
    }

}
