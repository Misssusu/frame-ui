package com.shiwensoft.frame.aigc.config;

import com.shiwensoft.frame.aigc.service.AiTaskService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.util.concurrent.TimeUnit;

/**
 * 文档切片和训练任务定时调度配置 负责定期扫描和处理文档，包括生成摘要、文档切片、OCR识别和Mineru解析
 *
 * @author frame
 * @date 2024/3/15
 */
@Slf4j
@EnableScheduling
@RequiredArgsConstructor
@Configuration(proxyBeanMethods = false)
public class SliceTrainTaskConfiguration {

    private final AiTaskService taskService;

    /**
     * 定时扫描文档并生成摘要 每60秒执行一次，检查新上传或未处理的文档，自动生成文档摘要
     */
    @Scheduled(fixedRate = 60, timeUnit = TimeUnit.SECONDS)
    public void scanDocument() {
        taskService.updateDocumentSummary();
    }

    /**
     * 定时扫描并更新Mineru文档解析结果 每30秒执行一次，仅在启用Mineru功能时运行 用于处理PDF等复杂格式文档的高精度解析
     *
     * @throws Exception 执行过程中可能抛出的异常
     */
    @Scheduled(fixedRate = 30, timeUnit = TimeUnit.SECONDS)
    public void scanMineruDocument() {
        taskService.updateMineruParseResult();
    }

    /**
     * 定时扫描并更新PaddleOCR异步解析结果 每30秒执行一次，轮询PaddleOCR云端Job状态，获取解析完成的Markdown内容
     */
    @Scheduled(fixedRate = 30, timeUnit = TimeUnit.SECONDS)
    public void scanPPOcrResult() {
        taskService.updatePPOcrParseResult();
    }

    /**
     * 定时扫描文档并进行切片处理 每60秒执行一次，将大文档切分为小片段，便于向量检索和语义搜索
     */
    @Scheduled(fixedRate = 60, timeUnit = TimeUnit.SECONDS)
    public void scanSlice() {
        taskService.updateDocumentSlice();
    }

    /**
     * 定时扫描并更新Docling文档解析结果 每30秒执行一次，轮询Docling Serve任务状态，获取解析完成的Markdown内容和图片
     */
    @Scheduled(fixedRate = 30, timeUnit = TimeUnit.SECONDS)
    public void scanDoclingResult() {
        taskService.updateDoclingParseResult();
    }

    /**
     * 定时扫描并更新Knowhere文档解析结果 每30秒执行一次，轮询Knowhere官方Job状态，获取chunks结果
     */
    @Scheduled(fixedRate = 30, timeUnit = TimeUnit.SECONDS)
    public void scanKnowhereResult() {
        taskService.updateKnowhereParseResult();
    }

}
