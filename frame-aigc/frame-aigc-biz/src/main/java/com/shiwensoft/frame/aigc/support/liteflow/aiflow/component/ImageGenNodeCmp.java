package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.dto.AiImageCompletionsDTO;
import com.shiwensoft.frame.aigc.service.AiCompletionsService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiImageGenNode;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.shiwensoft.frame.common.core.util.R;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;

/**
 * 图像生成节点 LiteFlow 组件
 * <p>
 * 支持文生图和图生图，调用 AI 图像生成服务
 *
 * @author frame
 * @date 2025/12/26
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.IMAGE_GEN)
public class ImageGenNodeCmp extends AbstractAiFlowNodeComponent {

    private final AiCompletionsService aiCompletionsService;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) {
        return processImageGen(node, context);
    }

    /**
     * 执行图像生成
     */
    private Dict processImageGen(AiNodeDefinition node, AiFlowContext context) {
        // 验证节点配置
        AiImageGenNode config = node.getImageGenParams();
        if (config == null) {
            throw FlowException.invalidParam("图像生成节点配置无效: 缺少 imageGenParams 配置");
        }

        if (StrUtil.isBlank(config.getModel())) {
            throw FlowException.invalidParam("图像生成节点配置无效: 必须选择图像生成模型");
        }

        // 从输入参数获取 prompt 和 image（可选，用于图生图）
        Dict variables = getInputVariables(node, context);
        String prompt = variables.getStr("prompt");
        String image = variables.getStr("image");

        // 如果输入参数没有 prompt，使用配置的提示词模板，并渲染其中的 ${变量}
        if (StrUtil.isBlank(prompt)) {
            prompt = FreeMarkerKit.render(config.getPrompt(), variables);
        }

        // 验证 prompt
        if (StrUtil.isBlank(prompt)) {
            throw FlowException.invalidParam("图像生成节点未接收到 prompt 参数，请检查上游节点输出或配置提示词");
        }

        log.info("图像生成节点[{}]开始执行: model={}, prompt={}", node.getId(), config.getModel(),
                StrUtil.maxLength(prompt, 50));

        try {
            // 构建图像生成请求
            AiImageCompletionsDTO dto = new AiImageCompletionsDTO();
            dto.setModel(config.getModel());
            dto.setPrompt(prompt);

            // 设置可选参数
            if (StrUtil.isNotBlank(config.getNegativePrompt())) {
                dto.setNegativePrompt(FreeMarkerKit.render(config.getNegativePrompt(), variables));
            }
            if (StrUtil.isNotBlank(config.getImageSize())) {
                dto.setImageSize(config.getImageSize());
            }

            // 设置参考图像（图生图）
            if (StrUtil.isNotBlank(image)) {
                dto.setImage(image);
            }

            // 调用图像生成服务
            R<?> genResult = aiCompletionsService.imageCompletions(dto);

            if (genResult.isOk()) {
                log.info("图像生成节点[{}]执行成功", node.getId());
                String imageUrl = extractImageUrl(genResult.getData());
                return Dict.create().set("imageUrl", StrUtil.format("![](/api{})", imageUrl)).set("result", imageUrl);
            } else {
                throw new RuntimeException("图像生成失败: " + genResult.getMsg());
            }

        } catch (Exception e) {
            log.error("图像生成节点[{}]执行失败", node.getId(), e);
            throw FlowException.nodeError(node.getId(), "[图像生成节点] -> " + e.getMessage());
        }
    }

    /**
     * 从生成结果中提取图像URL
     */
    @SuppressWarnings("unchecked")
    private String extractImageUrl(Object data) {
        if (data == null) {
            return null;
        }

        // 如果是字符串，直接返回
        if (data instanceof String) {
            return (String) data;
        }

        // 如果是 Map 结构，尝试提取常见字段
        if (data instanceof Map) {
            Map<?, ?> dataMap = (Map<?, ?>) data;

            // 尝试获取 url 字段
            Object url = dataMap.get("url");
            if (url != null) {
                return url.toString();
            }

            // 尝试获取 image_url 字段
            url = dataMap.get("image_url");
            if (url != null) {
                return url.toString();
            }

            // 尝试从 data 数组中获取第一个图像
            Object dataArray = dataMap.get("data");
            if (dataArray instanceof List) {
                List<?> list = (List<?>) dataArray;
                if (!list.isEmpty()) {
                    Object first = list.get(0);
                    if (first instanceof Map) {
                        Map<?, ?> firstMap = (Map<?, ?>) first;
                        Object firstUrl = firstMap.get("url");
                        if (firstUrl != null) {
                            return firstUrl.toString();
                        }
                    } else if (first instanceof String) {
                        return (String) first;
                    }
                }
            }
        }

        // 如果是 List 结构，获取第一个元素
        if (data instanceof List) {
            List<?> list = (List<?>) data;
            if (!list.isEmpty()) {
                Object first = list.get(0);
                if (first instanceof String) {
                    return (String) first;
                }
                if (first instanceof Map) {
                    Map<?, ?> firstMap = (Map<?, ?>) first;
                    Object url = firstMap.get("url");
                    if (url != null) {
                        return url.toString();
                    }
                }
            }
        }

        return null;
    }

}
