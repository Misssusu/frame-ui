package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.dto.AiReportCompletionsDTO;
import com.shiwensoft.frame.aigc.service.AiReportConfService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiReportNode;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * AI 报告节点 LiteFlow 组件
 * <p>
 * 调用已有 AI 报告模板生成 Word 文件，上传文件系统后返回文件 URL。
 *
 * @author frame
 * @date 2026/05/13
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.REPORT)
public class ReportNodeCmp extends AbstractAiFlowNodeComponent {

    private final AiReportConfService aiReportConfService;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) {
        return processReport(node, context);
    }

    /**
     * 执行报告生成
     */
    private Dict processReport(AiNodeDefinition node, AiFlowContext context) {
        AiReportNode config = validateNodeConfig(node);
        Dict variables = getInputVariables(node, context);
        String prompt = FreeMarkerKit.render(config.getPrompt(), variables);

        AiReportCompletionsDTO dto = new AiReportCompletionsDTO();
        dto.setReportId(config.getReportId());
        dto.setModel(config.getModel());
        dto.setPrompt(prompt);
        dto.setPolish(config.getPolish());

        try {
            String fileUrl = aiReportConfService.generateWordAndUpload(dto);
            String content = buildReportMarkdown(fileUrl, config.getReportTitle());
            return Dict.create()
                    .set("url", fileUrl)
                    .set(FlowConstant.CONTENT, content)
                    .set("reportId", config.getReportId())
                    .set("reportTitle", config.getReportTitle())
                    .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
        } catch (Exception e) {
            log.error("报告节点执行失败", e);
            throw FlowException.nodeError(context.getFlowId().toString(), "[报告节点] -> " + e.getMessage());
        }
    }

    /**
     * 验证报告节点配置。
     */
    private AiReportNode validateNodeConfig(AiNodeDefinition node) {
        AiReportNode config = node.getReportParams();
        if (config == null) {
            throw FlowException.invalidParam("报告节点配置无效");
        }
        if (config.getReportId() == null) {
            throw FlowException.invalidParam("请选择报告模板");
        }
        if (StrUtil.isBlank(config.getModel())) {
            throw FlowException.invalidParam("请选择大模型");
        }
        if (StrUtil.isBlank(config.getPrompt())) {
            throw FlowException.invalidParam("报告节点输入消息不能为空");
        }
        return config;
    }

    /**
     * 生成前端可直接渲染的 Markdown 下载链接。
     */
    private String buildReportMarkdown(String fileUrl, String reportTitle) {
        String title = StrUtil.isBlank(reportTitle) ? "下载报告" : reportTitle;
        String link = StrUtil.startWithAnyIgnoreCase(fileUrl, "http") ? fileUrl
                : StrUtil.format("/api{}", fileUrl);
        return StrUtil.format("[{}]({})", title, link);
    }

}
