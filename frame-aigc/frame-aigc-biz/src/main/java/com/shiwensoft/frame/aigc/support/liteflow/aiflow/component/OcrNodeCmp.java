package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONException;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.entity.AiOcrConfEntity;
import com.shiwensoft.frame.aigc.service.AiOcrConfService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiOcrNode;
import com.shiwensoft.frame.aigc.support.util.JSONRepairUtil;
import com.shiwensoft.frame.common.core.util.R;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * OCR 图像识别节点 LiteFlow 组件
 * <p>
 * 支持图像文字识别，可选高阶解析
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.OCR)
public class OcrNodeCmp extends AbstractAiFlowNodeComponent {

    private final AiOcrConfService aiOcrConfService;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) {
        return processOcr(node, context);
    }

    /**
     * 执行 OCR 识别
     */
    private Dict processOcr(AiNodeDefinition node, AiFlowContext context) {
        // 验证 OCR 模板配置
        AiOcrNode config = node.getOcrParams();
        if (config == null || config.getOcrId() == null || config.getOcrId().isEmpty()) {
            throw FlowException.invalidParam("OCR节点配置无效: 必须选择OCR模板");
        }

        // 从输入参数获取 imageUrl
        Dict variables = getInputVariables(node, context);
        String imageUrl = variables.getStr("imageUrl");

        // 验证 imageUrl
        if (imageUrl == null || imageUrl.isEmpty()) {
            throw FlowException.invalidParam("OCR节点未接收到 imageUrl 参数，请检查上游节点输出");
        }

        log.info("OCR节点[{}]开始执行: ocrId={}, imageUrl={}", node.getId(), config.getOcrId(), imageUrl);

        try {
            // 构建 OCR 请求实体
            AiOcrConfEntity ocrEntity = new AiOcrConfEntity();
            ocrEntity.setId(Long.parseLong(config.getOcrId()));
            ocrEntity.setImageResource(imageUrl);
            ocrEntity.setHigherAnalyze(config.getHigherAnalyze());
            ocrEntity.setChatModelName(config.getChatModelName());
            ocrEntity.setVisionModelName(config.getVisionModelName());

            // 调用 OCR 服务执行图像识别
            R<?> ocrResult = aiOcrConfService.parseImage(ocrEntity);

            if (ocrResult.isOk()) {
                log.info("OCR节点[{}]执行成功", node.getId());
                JSONObject jsonObject = parseOcrResult(node, ocrResult.getData());
                return Dict.create()
                        .set(FlowConstant.RESULT, jsonObject)
                        .set(FlowConstant.CONTENT, jsonObject.toStringPretty());
            } else {
                throw new RuntimeException("OCR识别失败: " + ocrResult.getMsg());
            }

        } catch (NumberFormatException e) {
            log.error("OCR节点[{}]配置错误: ocrId格式不正确", node.getId(), e);
            throw FlowException.invalidParam("OCR模板ID格式不正确");
        } catch (FlowException e) {
            throw e;
        } catch (Exception e) {
            log.error("OCR节点[{}]执行失败", node.getId(), e);
            throw FlowException.nodeError(node.getId(), "[OCR识别节点] -> " + e.getMessage());
        }
    }

    /**
     * 解析 OCR JSON 结果，确保 result 为可按点路径遍历的对象
     */
    private JSONObject parseOcrResult(AiNodeDefinition node, Object ocrData) {
        if (ocrData == null) {
            throw FlowException.nodeError(node.getId(), "OCR结果为空");
        }
        if (ocrData instanceof JSONObject jsonObject) {
            return jsonObject;
        }
        String content = ocrData instanceof CharSequence ? ocrData.toString() : JSONUtil.toJsonStr(ocrData);
        if (StrUtil.isBlank(content)) {
            throw FlowException.nodeError(node.getId(), "OCR结果为空");
        }
        try {
            String repairedContent = JSONRepairUtil.repair(content);
            log.debug("[OCR识别节点] JSON修复完成，原始内容: {}, 修复后: {}", content, repairedContent);
            JSONObject jsonObject = JSONUtil.parseObj(repairedContent);
            log.info("[OCR识别节点] JSON解析成功: {}", jsonObject);
            return jsonObject;
        } catch (JSONException e) {
            log.error("[OCR识别节点] JSON解析失败，清理后内容: {}", content, e);
            throw FlowException.nodeError(node.getId(), "JSON解析失败: " + e.getMessage() + ", 内容: " + content);
        } catch (Exception e) {
            log.error("[OCR识别节点] JSON修复失败，原始内容: {}", content, e);
            throw FlowException.nodeError(node.getId(), "JSON修复失败: " + e.getMessage() + ", 内容: " + content);
        }
    }

}
