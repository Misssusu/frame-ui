package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.aigc.dto.AiVoiceCompletionsDTO;
import com.shiwensoft.frame.aigc.service.AiCompletionsService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiVoiceGenNode;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

/**
 * 语音生成节点 LiteFlow 组件
 * <p>
 * 支持文本转语音(TTS)，调用 AI 语音合成服务
 *
 * @author frame
 * @date 2025/12/26
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.VOICE_GEN)
public class VoiceGenNodeCmp extends AbstractAiFlowNodeComponent {

    private final AiCompletionsService aiCompletionsService;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) {
        return processVoiceGen(node, context);
    }

    /**
     * 执行语音生成
     */
    private Dict processVoiceGen(AiNodeDefinition node, AiFlowContext context) {
        // 验证节点配置
        AiVoiceGenNode config = node.getVoiceGenParams();
        if (config == null) {
            throw FlowException.invalidParam("语音生成节点配置无效: 缺少 voiceGenParams 配置");
        }

        if (StrUtil.isBlank(config.getModel())) {
            throw FlowException.invalidParam("语音生成节点配置无效: 必须选择语音合成模型");
        }

        // 从输入参数获取 input（要转换的文本）
        Dict variables = getInputVariables(node, context);
        String input = variables.getStr("input");

        // 验证 input
        if (StrUtil.isBlank(input)) {
            throw FlowException.invalidParam("语音生成节点未接收到 input 参数，请检查上游节点输出");
        }

        log.info("语音生成节点[{}]开始执行: model={}, voice={}, input={}", node.getId(), config.getModel(), config.getVoice(), StrUtil.maxLength(input, 50));

        try {
            // 构建语音生成请求
            AiVoiceCompletionsDTO dto = new AiVoiceCompletionsDTO();
            dto.setModel(config.getModel());
            dto.setInput(input);

            // 设置可选参数
            if (StrUtil.isNotBlank(config.getVoice())) {
                dto.setVoice(config.getVoice());
            }
            if (config.getSpeed() != null) {
                dto.setSpeed(config.getSpeed());
            }
            if (config.getGain() != null) {
                dto.setGain(config.getGain());
            }

            // 调用语音生成服务
            R<?> genResult = aiCompletionsService.voiceCompletions(dto);

            if (genResult.isOk()) {
                log.info("语音生成节点[{}]执行成功", node.getId());
                String audioUrl = extractAudioUrl(genResult.getData());
                return Dict.create().set("audioUrl", StrUtil.format("语音生成成功，请点击播放。<audio src='/api{}' controls></audio>", audioUrl)).set("result", audioUrl);
            } else {
                throw new RuntimeException("语音生成失败: " + genResult.getMsg());
            }

        } catch (Exception e) {
            log.error("语音生成节点[{}]执行失败", node.getId(), e);
            throw FlowException.nodeError(node.getId(), "[语音生成节点] -> " + e.getMessage());
        }
    }

    /**
     * 从生成结果中提取音频URL
     */
    private String extractAudioUrl(Object data) {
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

            // 尝试获取 audio_url 字段
            url = dataMap.get("audio_url");
            if (url != null) {
                return url.toString();
            }

            // 尝试获取 audioUrl 字段
            url = dataMap.get("audioUrl");
            if (url != null) {
                return url.toString();
            }

            // 尝试获取 file_url 字段
            url = dataMap.get("file_url");
            if (url != null) {
                return url.toString();
            }
        }

        return null;
    }

}
