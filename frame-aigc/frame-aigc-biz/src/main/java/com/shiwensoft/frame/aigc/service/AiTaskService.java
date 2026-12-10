package com.shiwensoft.frame.aigc.service;

/**
 * AI定时任务服务接口 提供各类AI处理任务的定时执行功能，包括文档处理、OCR识别等
 *
 * @author frame
 * @date 2024/6/16
 */
public interface AiTaskService {

	/**
	 * 更新文档摘要 定时扫描未生成摘要的文档，使用AI生成文档摘要信息
	 */
	void updateDocumentSummary();

	/**
	 * 更新文档切片 定时处理待切片的文档，将文档内容分割成适合检索的片段
	 */
	void updateDocumentSlice();

	/**
	 * 更新Mineru文档解析结果 定时处理使用Mineru引擎解析的复杂文档，提取结构化内容
	 */
	void updateMineruParseResult();

	/**
	 * 更新PaddleOCR异步解析结果 定时轮询PaddleOCR云端Job状态，获取解析完成的Markdown内容
	 */
	void updatePPOcrParseResult();

    /**
     * 更新Docling文档解析结果 定时轮询Docling Serve任务状态，获取解析完成的Markdown内容和图片
     */
    void updateDoclingParseResult();

    /**
     * 更新Knowhere文档解析结果 定时轮询Knowhere官方Job状态，获取解析完成的chunks结果
     */
    void updateKnowhereParseResult();

}
