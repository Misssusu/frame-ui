package com.shiwensoft.frame.aigc.support.liteflow.document.component;

import cn.hutool.core.lang.Pair;
import cn.hutool.core.text.StrSplitter;
import cn.hutool.core.util.StrUtil;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.read.listener.PageReadListener;
import com.shiwensoft.frame.aigc.constant.FileParserStatusEnums;
import com.shiwensoft.frame.aigc.dto.AiQAExcelDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDocumentEntity;
import com.shiwensoft.frame.aigc.support.handler.parse.UploadFileParseHandler;
import com.shiwensoft.frame.aigc.support.liteflow.document.DocumentNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.document.context.DocumentContext;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import com.yomahub.liteflow.annotation.LiteflowMethod;
import com.yomahub.liteflow.core.NodeComponent;
import com.yomahub.liteflow.enums.LiteFlowMethodEnum;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Parse 阶段组件
 * <p>
 * 负责文档解析，包括解析器选择、同步/异步解析、Excel QA 解析等
 *
 * @author frame
 * @date 2025/12/18
 */
@Slf4j
@LiteflowComponent
@RequiredArgsConstructor
public class ParseDocumentCmp {

    /**
     * 文件解析处理器列表
     */
    private final List<UploadFileParseHandler> parseHandlerList;

    /**
     * 选择解析器
     * <p>
     * 根据文档类型和知识库配置，选择优先级最高的解析器
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.SELECT_PARSER)
    public void selectParser(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        AiDocumentEntity document = ctx.getDocumentEntity();
        AiDatasetEntity dataset = ctx.getDatasetEntity();

        // 选择优先级最高的解析器
        UploadFileParseHandler selectedHandler = parseHandlerList.stream()
                .filter(handler -> handler.supports(dataset, document))
                .max(Comparator.comparingInt(Ordered::getOrder))
                .orElseThrow(() -> new RuntimeException("没有找到支持的解析器: " + document.getFileType()));

        ctx.setParserType(selectedHandler.getClass().getSimpleName());
        log.info("文档 {} 选择解析器: {}", document.getName(), ctx.getParserType());
    }

    /**
     * 解析文档
     * <p>
     * 执行文档解析，将文件内容转换为文本
     */
    @SneakyThrows
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.PARSE_DOCUMENT)
    public void parseDocument(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        ctx.markStageStart(DocumentNodeConstants.STAGE_PARSE);

        AiDocumentEntity document = ctx.getDocumentEntity();
        AiDatasetEntity dataset = ctx.getDatasetEntity();

        try {
            // 获取选中的解析器
            UploadFileParseHandler selectedHandler = parseHandlerList.stream()
                    .filter(handler -> handler.supports(dataset, document))
                    .max(Comparator.comparingInt(Ordered::getOrder))
                    .orElseThrow(() -> new RuntimeException("没有找到支持的解析器"));

            // 执行解析
            InputStream inputStream = ctx.getFileInputStream();
            String extName = ctx.getFileExtName();
            Pair<FileParserStatusEnums, String> parseResult = selectedHandler.file2String(document, inputStream,
                    extName);

            // 保存解析状态
            ctx.setParseStatus(parseResult.getKey());

            switch (parseResult.getKey()) {
                case PARSE_SUCCESS -> {
                    // 清洗数据
                    String cleanedData = selectedHandler.cleanData(parseResult.getValue());
                    // 检查解析结果是否为空
                    if (StrUtil.isBlank(cleanedData)) {
                        ctx.setParseStatus(FileParserStatusEnums.PARSE_FAIL);
                        ctx.setParseError("文档解析结果为空");
                        ctx.markStageEnd(DocumentNodeConstants.STAGE_PARSE, false);
                        log.warn("文档 {} 解析结果为空", document.getName());
                    } else {
                        ctx.setRawContent(cleanedData);
                        ctx.markStageEnd(DocumentNodeConstants.STAGE_PARSE, true);
                    }
                }
                case AI_PARSING, OCR_PARSING, ASYNC_PARSING -> {
                    // 异步解析，保存任务ID
                    ctx.setAsyncTaskId(parseResult.getValue());
                    ctx.markStageEnd(DocumentNodeConstants.STAGE_PARSE, true);
                }
                case PARSE_FAIL -> {
                    ctx.setParseError(parseResult.getValue());
                    ctx.markStageEnd(DocumentNodeConstants.STAGE_PARSE, false);
                }
                default -> {
                    ctx.setParseError("未知的解析状态");
                    ctx.markStageEnd(DocumentNodeConstants.STAGE_PARSE, false);
                }
            }
        } catch (Exception e) {
            ctx.setParseStatus(FileParserStatusEnums.PARSE_FAIL);
            ctx.setParseError(e.getMessage());
            ctx.markStageEnd("parse", false);
            throw e;
        }
    }

    /**
     * 提交异步解析任务
     * <p>
     * 记录异步任务ID，等待回调
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.SUBMIT_ASYNC_TASK)
    public void submitAsyncTask(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        AiDocumentEntity document = ctx.getDocumentEntity();

        // 异步任务ID已在 parseDocument 中设置
        String taskId = ctx.getAsyncTaskId();
        log.info("文档 {} 提交异步解析任务: {}", document.getName(), taskId);

        // 更新文档状态，任务ID暂存在失败原因字段
        document.setSliceFailReason(taskId);
    }

    /**
     * 解析 Excel QA 文件
     * <p>
     * 使用 FESOD 解析 Excel 文件中的问答对
     */
    @SneakyThrows
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.PARSE_EXCEL_QA)
    public void parseExcelQa(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        ctx.markStageStart(DocumentNodeConstants.STAGE_PARSE);

        try {
            InputStream inputStream = ctx.getFileInputStream();
            List<AiQAExcelDTO> qaList = new ArrayList<>();

            // 使用 FESOD 解析
            FesodSheet.read(inputStream, AiQAExcelDTO.class, new PageReadListener<AiQAExcelDTO>(qaList::addAll))
                    .sheet()
                    .doRead();

            log.info("Excel解析完成，原始记录数: {}", qaList.size());

            // 过滤掉问题为空的记录
            List<AiQAExcelDTO> validQaList = qaList.stream()
                    .filter(dto -> StrUtil.isNotBlank(dto.getQuestion()))
                    .toList();

            log.info("过滤后有效记录数: {}", validQaList.size());

            // 转换为上下文中的 QA 格式，支持多行问题（第一行为主问题，其他行为相似问法）
            List<DocumentContext.QaItem> qaItems = validQaList.stream().map(dto -> {
                DocumentContext.QaItem item = new DocumentContext.QaItem();

                // 使用 Hutool StrSplitter 按换行符分割（支持 \n 和 \r\n），自动去除空格和忽略空行
                List<String> lines = StrSplitter.splitByRegex(dto.getQuestion(), "\\r?\\n", 0, true, true);

                if (lines.isEmpty()) {
                    return null; // 无有效问题，跳过
                }

                // 第一行作为主问题
                item.setQuestion(lines.get(0));
                item.setAnswer(dto.getAnswer());

                // 其他行作为相似问法
                if (lines.size() > 1) {
                    item.setSimilarQuestions(new ArrayList<>(lines.subList(1, lines.size())));
                } else {
                    item.setSimilarQuestions(new ArrayList<>());
                }

                return item;
            }).filter(Objects::nonNull).collect(Collectors.toList());

            ctx.setQaList(qaItems);
            ctx.setParseStatus(FileParserStatusEnums.PARSE_SUCCESS);
            ctx.markStageEnd("parse", true);

            // 统计相似问法数量
            long similarCount = qaItems.stream()
                    .mapToLong(item -> item.getSimilarQuestions().size())
                    .sum();
            log.info("Excel QA 解析完成，共 {} 条问答，{} 条相似问法", qaItems.size(), similarCount);
        } catch (Exception e) {
            ctx.setParseStatus(FileParserStatusEnums.PARSE_FAIL);
            ctx.setParseError(e.getMessage());
            ctx.markStageEnd("parse", false);
            throw e;
        }
    }

    /**
     * 应用异步解析结果
     * <p>
     * 异步解析回调时，将解析结果应用到上下文
     */
    @LiteflowMethod(value = LiteFlowMethodEnum.PROCESS, nodeId = DocumentNodeConstants.APPLY_PARSE_RESULT)
    public void applyParseResult(NodeComponent bindCmp) {
        DocumentContext ctx = bindCmp.getContextBean(DocumentContext.class);
        ctx.markStageStart(DocumentNodeConstants.STAGE_APPLY_RESULT);

        // 解析结果已在调用方设置到上下文中
        if (ctx.isParseSuccess()) {
            log.info("异步解析结果应用成功，文档: {}", ctx.getDocumentEntity().getName());
        } else {
            log.warn("异步解析结果应用失败，文档: {}，原因: {}", ctx.getDocumentEntity().getName(), ctx.getParseError());
        }

        ctx.markStageEnd(DocumentNodeConstants.STAGE_APPLY_RESULT, ctx.isParseSuccess());
    }

}
