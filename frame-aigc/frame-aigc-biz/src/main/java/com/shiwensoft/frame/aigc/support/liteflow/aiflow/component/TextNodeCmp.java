package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiTextNode;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.extern.slf4j.Slf4j;

/**
 * 文本模板节点 LiteFlow 组件
 * <p>
 * 用于处理流程中的文本节点，返回固定文本内容，支持模板变量替换
 * 适用于需要输出静态提示信息、模板消息等场景
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@LiteflowComponent(AiFlowNodeConstants.TEXT)
public class TextNodeCmp extends AbstractAiFlowNodeComponent {

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) throws Exception {
        try {
            // 验证文本节点配置
            AiTextNode config = validateTextConfig(node);

            // 获取输入参数
            Dict variables = getInputVariables(node, context);

            // 处理文本内容，支持模板变量替换
            String processedContent = processTextContent(config.getContent(), variables);

            log.info("文本节点[{}]执行完成: content长度={}", node.getId(), processedContent.length());

            // 返回处理后的文本内容
            return Dict.create().set(FlowConstant.CONTENT, processedContent).set(FlowConstant.RESULT, processedContent).set(FlowConstant.TIMESTAMP, System.currentTimeMillis());

        } catch (FlowException e) {
            throw e;
        } catch (Exception e) {
            log.error("文本节点[{}]执行失败", node.getId(), e);
            throw FlowException.nodeError(node.getId(), "[文本节点] -> " + e.getMessage());
        }
    }

    /**
     * 验证文本节点配置的有效性
     */
    private AiTextNode validateTextConfig(AiNodeDefinition node) {
        AiTextNode config = node.getTextParams();
        if (config == null) {
            throw FlowException.invalidParam("文本节点配置无效");
        }

        if (StrUtil.isBlank(config.getContent())) {
            throw FlowException.invalidParam("文本节点内容不能为空");
        }

        return config;
    }

    /**
     * 处理文本内容，支持模板变量替换
     */
    private String processTextContent(String content, Dict variables) {
        try {
            // 如果文本中没有模板变量，直接返回原内容
            if (!content.contains("${")) {
                return content;
            }

            // 使用模板引擎进行变量替换
            return FreeMarkerKit.render(content, variables);
        } catch (Exception e) {
            log.warn("文本模板处理失败，返回原始内容: {}", e.getMessage());
            // 如果模板处理失败，返回原始内容
            return content;
        }
    }

}
