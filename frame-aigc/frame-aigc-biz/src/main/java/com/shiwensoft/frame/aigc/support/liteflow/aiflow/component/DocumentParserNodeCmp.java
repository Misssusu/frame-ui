package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.admin.api.feign.RemoteFileService;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.DocumentParseStrategyEnums;
import com.shiwensoft.frame.aigc.support.handler.core.FrameChatModelListener;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiDocumentParserNode;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.parser.apache.pdfbox.ApachePdfBoxDocumentParser;
import dev.langchain4j.data.document.parser.apache.poi.ApachePoiDocumentParser;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import feign.Response;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.http.MediaType;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.OCR_COMMON;

/**
 * 文档解析节点 LiteFlow 组件
 * <p>
 * 用于执行 Office 和 PDF 文档的文本提取操作
 * 支持 Word、Excel、PowerPoint、PDF 等格式
 * 自动选择最佳解析策略：优先使用标准解析器，失败时降级到 AI 视觉识别
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.DOCUMENT_PARSER)
public class DocumentParserNodeCmp extends AbstractAiFlowNodeComponent {

    /**
     * AI 知识库配置
     */
    private final AiKnowledgeProperties aiKnowledgeProperties;

    /**
     * 远程文件服务
     */
    private final RemoteFileService remoteFileService;

    /**
     * AI 模型提供者，用于获取视觉模型进行 AI 解析
     */
    private final ModelProvider modelProvider;

    /**
     * 支持的 Office 文件扩展名
     */
    private static final List<String> OFFICE_EXTENSIONS = List.of("doc", "docx", "xls", "xlsx", "ppt", "pptx");

    /**
     * 支持的 PDF 文件扩展名
     */
    private static final String PDF_EXTENSION = "pdf";

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) throws Exception {
        return parseDocument(node, context);
    }

    /**
     * 执行文档解析
     */
    private Dict parseDocument(AiNodeDefinition node, AiFlowContext context) throws Exception {
        try {
            // 1. 验证配置
            AiDocumentParserNode config = node.getDocumentParserParams();
            if (config == null) {
                config = new AiDocumentParserNode();
                config.setParseStrategy(DocumentParseStrategyEnums.AUTO.getStrategy());
            }

            // 2. 从输入参数获取 fileUrl
            Dict variables = getInputVariables(node, context);
            String fileUrl = variables.getStr("fileUrl");

            // 3. 验证 fileUrl
            if (StrUtil.isBlank(fileUrl)) {
                throw FlowException.invalidParam("文档解析节点未接收到 fileUrl 参数，请检查上游节点输出");
            }

            // 4. 获取文件扩展名
            String extName = FileUtil.extName(fileUrl).toLowerCase();
            if (!isSupportedFileType(extName)) {
                throw FlowException.invalidParam("不支持的文件格式: " + extName + "。支持的格式: Word, Excel, PowerPoint, PDF");
            }

            log.info("文档解析节点[{}]开始执行: fileUrl={}, 文件类型={}, 解析策略={}",
                    node.getId(), fileUrl, extName, config.getParseStrategy());

            // 5. 下载文件到内存
            Response response = remoteFileService.getFile(fileUrl);
            byte[] fileBytes = IoUtil.readBytes(response.body().asInputStream());

            // 6. 解析文档
            String extractedText = parseDocumentContent(fileBytes, extName, config, node, context);

            // 7. 验证结果
            if (StrUtil.isBlank(extractedText)) {
                throw FlowException.nodeError(node.getId(), "文档解析结果为空");
            }

            log.info("文档解析节点[{}]执行成功，提取文本长度: {} 字符", node.getId(), extractedText.length());

            // 9. 返回提取的文本
            return Dict.create()
                    .set(FlowConstant.RESULT, extractedText)
                    .set(FlowConstant.CONTENT, extractedText)
                    .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());

        } catch (FlowException e) {
            throw e;
        } catch (Exception e) {
            log.error("文档解析节点[{}]执行失败", node.getId(), e);
            throw FlowException.nodeError(node.getId(), "[文档解析节点] -> " + e.getMessage());
        }
    }

    /**
     * 判断文件类型是否支持
     */
    private boolean isSupportedFileType(String extName) {
        return OFFICE_EXTENSIONS.contains(extName) || PDF_EXTENSION.equals(extName);
    }

    /**
     * 解析文档内容
     */
    private String parseDocumentContent(byte[] fileBytes, String extName, AiDocumentParserNode config,
                                        AiNodeDefinition node, AiFlowContext context) throws Exception {

        DocumentParseStrategyEnums strategy = DocumentParseStrategyEnums.fromStrategy(config.getParseStrategy());

        if (strategy == DocumentParseStrategyEnums.AI) {
            return parseWithAI(new ByteArrayInputStream(fileBytes), extName, context);
        }

        // 如果策略允许标准解析，优先使用标准解析器
        if (strategy.allowsStandard()) {
            try {
                String text = parseWithStandardParser(new ByteArrayInputStream(fileBytes), extName);
                if (StrUtil.isNotBlank(text)) {
                    return text;
                }
            } catch (Exception e) {
                log.warn("标准解析器解析失败: {}", e.getMessage());
                // 如果策略为 STANDARD，不降级，直接抛出异常
                if (strategy == DocumentParseStrategyEnums.STANDARD) {
                    throw e;
                }
            }
        }

        // 如果标准解析失败且策略允许 AI，降级到 AI 解析
        if (strategy.requiresAI()) {
            log.info("标准解析失败，降级使用 AI 视觉识别");
            return parseWithAI(new ByteArrayInputStream(fileBytes), extName, context);
        }

        throw new RuntimeException("文档解析失败: 无可用的解析策略");
    }

    /**
     * 使用标准解析器解析文档
     */
    private String parseWithStandardParser(InputStream inputStream, String extName) throws Exception {
        Document document;
        if (OFFICE_EXTENSIONS.contains(extName)) {
            // 使用 Apache POI 解析 Office 文档
            document = new ApachePoiDocumentParser().parse(inputStream);
        } else if (PDF_EXTENSION.equals(extName)) {
            // 使用 PDFBox 解析 PDF
            document = new ApachePdfBoxDocumentParser().parse(inputStream);
        } else {
            throw new IllegalArgumentException("不支持的文件类型: " + extName);
        }

        return document.text();
    }

    /**
     * 使用 AI 视觉模型解析文档
     * 将文档转换为图片后，使用视觉模型进行 OCR 识别
     */
    private String parseWithAI(InputStream inputStream, String extName, AiFlowContext context) throws Exception {
        // 仅支持 PDF 的 AI 解析
        if (!PDF_EXTENSION.equals(extName)) {
            throw new UnsupportedOperationException("AI解析当前仅支持PDF格式，" + extName + "格式暂不支持");
        }

        // 加载 PDF 文档
        byte[] pdfBytes = IoUtil.readBytes(inputStream);
        PDDocument document = Loader.loadPDF(pdfBytes);
        PDFRenderer pdfRenderer = new PDFRenderer(document);

        // 循环处理每一页
        List<String> pageTexts = new ArrayList<>();
        int totalPages = document.getNumberOfPages();

        for (int page = 0; page < totalPages; page++) {
            // 渲染页面为图片
            BufferedImage image = pdfRenderer.renderImageWithDPI(page, aiKnowledgeProperties.getVision().getDpi());

            // 将图片转换为 Base64
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(image, "PNG", baos);
            String base64Image = Base64.getEncoder().encodeToString(baos.toByteArray());

            try {
                log.info("正在处理文档 AI OCR 解析，处理第 {} 页", page + 1);

                // 调用 AI 视觉模型
                ChatModel visionModel = modelProvider.getAiVisionAssistant().getKey();
                UserMessage userMessage = UserMessage.from(
                        TextContent.from(PromptBuilder.render(OCR_COMMON, Map.of())),
                        ImageContent.from(base64Image, MediaType.IMAGE_PNG_VALUE));

                ChatResponse chatResponse = FrameChatModelListener.withFlowBilling(context.getAiFlowExecuteDTO(),
                        () -> visionModel.chat(userMessage));
                String pageText = chatResponse.aiMessage().text();
                pageTexts.add(pageText);

            } catch (Exception exception) {
                log.error("AI OCR 解析失败，处理第 {} 页", page + 1, exception);
                throw new RuntimeException(StrUtil.format("AI 解析失败，处理第 {} 页: {}", page + 1, exception.getMessage()));
            } finally {
                baos.close();
            }
        }

        document.close();
        return String.join("\n\n", pageTexts);
    }

}
