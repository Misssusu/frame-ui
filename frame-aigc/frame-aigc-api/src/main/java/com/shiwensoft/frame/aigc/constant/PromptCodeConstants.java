package com.shiwensoft.frame.aigc.constant;

/**
 * 提示词模板编码常量
 * <p>
 * 统一管理所有提示词模板的编码，与数据库 ai_prompt_template.code 字段对应。 常量值保留文件扩展名（.st/.ftl）以兼容文件回退机制。
 * </p>
 *
 * @author frame
 * @date 2025/12/14
 */
public interface PromptCodeConstants {

	/** 超级 Agent 场景指令，变量 scenarioInstruction、userPrompt。 */
	String AGENT_SCENARIO_INSTRUCTION = "agent-scenario-instruction.st";

	// ==================== RAG 知识检索相关 ====================
	/** 知识库函数限制 */
	String KNOWLEDGE_FUNC_LIMIT = "knowledge-func-limit.st";

	/** 知识库函数元数据 */
	String KNOWLEDGE_FUNC_METADATA = "knowledge-func-metadata.st";

	/** 知识库函数选择 */
	String KNOWLEDGE_FUNC_SELECT = "knowledge-func-select.st";

	/** RAG 结果压缩 */
	String KNOWLEDGE_RAG_COMPRESS = "knowledge-rag-compress.st";

	/** RAG 问答生成 */
	String KNOWLEDGE_RAG_QA = "knowledge-rag-qa.st";

	/** RAG 摘要生成 */
	String KNOWLEDGE_RAG_SUMMARY = "knowledge-rag-summary.st";

	/** 知识库系统提示词 */
	String KNOWLEDGE_SYSTEM = "knowledge-system.st";

	/** 知识库用户提示词 */
	String KNOWLEDGE_USER = "knowledge-user.st";

	/**
	 * Chat to File 全局总结用户提示词
	 */
	String CHAT_TO_FILE_SUMMARY_USER = "chat-to-file-summary-user.st";

	// ==================== SQL 数据库查询相关 ====================
	/** SQL 函数调用 */
	String CHAT2SQL_FUNCTION_CALLING = "Chat2SqlFunctionCalling.st";

	/** Chat2DB 图表生成 */
	String CHAT2DB_RESULT_CHART = "chat2db-result-chart.st";

	/** Chat2DB 结果处理 */
	String CHAT2DB_RESULT = "chat2db-result.st";

	/** Chat2DB 表结构 (FreeMarker) */
	String CHAT2DB_TABLE_SCHEMA = "chat2db-table-schema.ftl";

	/** Chat2DB 术语表 (FreeMarker) */
	String CHAT2DB_TERMINOLOGIES = "chat2db-terminologies.ftl";

	/** Chat2DB 用户提示词 */
	String CHAT2DB_USER = "chat2db-user.st";

	// ==================== OCR 图像识别相关 ====================
	/** OCR 通用提示词 */
	String OCR_COMMON = "ocr-common.st";

	/** OCR 图像 JSON 格式 */
	String OCR_IMAGE_JSON = "ocr-image-json.st";

	/** OCR 安全系统提示词 */
	String OCR_IMAGE_SECURITY_SYSTEM = "ocr-image-security-system.st";

	/** OCR 安全 Schema */
	String OCR_IMAGE_SECURITY_USER_SCHEMA = "ocr-image-security-user-schema.st";

	/** OCR 安全用户提示词 */
	String OCR_IMAGE_SECURITY_USER = "ocr-image-security-user.st";

	/** OCR 用户 JSON */
	String OCR_IMAGE_USER_JSON = "ocr-image-user-json.st";

	/** OCR 图像识别 */
	String OCR_IMAGE = "ocr-image.st";

	/** OCR 系统 JSON */
	String OCR_SYSTEM_JSON = "ocr-system-json.st";

	/** 通用结构化输出用户提示词 */
	String STRUCTURED_OUTPUT_USER = "structured-output-user.st";

	// ==================== MCP 模型上下文协议 ====================
	/** MCP 交互提示词 */
	String MCP = "mcp.st";

	/** 物联网函数调用 */
	String MI_IOT_FUNCTION_CALLING = "MiIotFunctionCalling.st";

	// ==================== Flow AI工作流 ====================
	/** Flow JSON 格式化 */
	String FLOW_FORMAT_JSON = "flow-format-json.st";

	/** Flow 问题 JSON */
	String FLOW_QUESTION_JSON = "flow-question-json.st";

	/** Flow 系统问题 JSON */
	String FLOW_QUESTION_SYSTEM_JSON = "flow-question-system-json.st";

	/** Flow 函数调用 */
	String FLOW_FUNCTION_CALLING = "FlowFunctionCalling.st";

	// ==================== GEN 内容生成 ====================
	/** 海报生成 (FreeMarker模板，支持二维码条件渲染) */
	String AI_POSTER = "ai-poster.ftl";

	/** 文案操作 */
	String AI_WRITER_TEXT_OPS = "ai-writer-text-ops.st";

	/** 文档写作 */
	String AI_WRITTER_DOCUMENT = "ai-writter-document.st";

	/** 图像生成限制 */
	String GEN_IMAGE_LIMIT = "gen-image-limit.st";

	/** 图像生成结果 */
	String GEN_IMAGE_RESULT = "gen-image-result.st";

	/** 图像生成 */
	String GEN_IMAGE = "gen-image.st";

	/** 思维导图生成 */
	String GEN_MARKMAP = "gen-markmap.st";

	/** 文本生成 */
	String GEN_TEXT = "gen-text.st";

	/** 信息图生成 */
	String GEN_INFOGRAPHIC = "system-gen-infographic.st";

	// ==================== PPT 演示文稿生成 ====================
	/** AI 演示文稿大纲生成 */
	String AIPPT_OUTLINE = "aippt-outline.st";

	/** AI 演示文稿页面生成 */
	String AIPPT_SLIDES = "aippt-slides.st";

	/** AI演示文稿单页可视化重生成 */
	String AIPPT_VISUAL = "aippt-visual.st";

	// ==================== REPORT 报表分析 ====================
	/** 报表润色 */
	String REPORT_POLISH = "report-polish.st";

	/** 报表系统 JSON */
	String REPORT_SYSTEM_JSON = "report-system-json.st";

	/** 报表用户 JSON */
	String REPORT_USER_JSON = "report-user-json.st";

	/** AI 问数报告系统提示词 */
	String AI_DATA_REPORT_SYSTEM = "ai-data-report-system.st";

	/** AI 问数报告用户提示词 */
	String AI_DATA_REPORT_USER = "ai-data-report-user.st";

	// ==================== TENDER AI 投标相关（FreeMarker） ====================
	/** AI 投标 - 招标解读系统提示词 */
	String AI_TENDER_INTERPRET_SYSTEM = "ai-tender-interpret-system.ftl";

	/** AI 投标 - 招标解读用户提示词 */
	String AI_TENDER_INTERPRET_USER = "ai-tender-interpret-user.ftl";

	/** AI 投标 - 条款提取系统提示词 */
	String AI_TENDER_EXTRACT_SYSTEM = "ai-tender-extract-system.ftl";

	/** AI 投标 - 条款提取用户提示词 */
	String AI_TENDER_EXTRACT_USER = "ai-tender-extract-user.ftl";

	/** AI 投标 - 大纲规划系统提示词 */
	String AI_TENDER_OUTLINE_SYSTEM = "ai-tender-outline-system.ftl";

	/** AI 投标 - 大纲规划用户提示词 */
	String AI_TENDER_OUTLINE_USER = "ai-tender-outline-user.ftl";

	/** AI 投标 - 章节撰写系统提示词 */
	String AI_TENDER_WRITE_SECTION_SYSTEM = "ai-tender-write-section-system.ftl";

	/** AI 投标 - 章节撰写用户提示词 */
	String AI_TENDER_WRITE_SECTION_USER = "ai-tender-write-section-user.ftl";

	/** AI 投标 - 合规检查系统提示词 */
	String AI_TENDER_CHECK_SYSTEM = "ai-tender-check-system.ftl";

	/** AI 投标 - 合规检查用户提示词 */
	String AI_TENDER_CHECK_USER = "ai-tender-check-user.ftl";

	/** AI 投标 - 信息图系统提示词 */
	String AI_TENDER_INFOGRAPHIC_SYSTEM = "ai-tender-infographic-system.ftl";

	/** AI 投标 - 信息图用户提示词 */
	String AI_TENDER_INFOGRAPHIC_USER = "ai-tender-infographic-user.ftl";

	// ==================== SIMILAR 相似问题 ====================
	/** 相似问题数据库用户提示词 */
	String SIMILAR_QUESTIONS_DATABASE_USER = "similar-questions-database-user.st";

	/** 相似问题系统提示词 */
	String SIMILAR_QUESTIONS_SYSTEM = "similar-questions-system.st";

	/** 相似问题用户提示词(RAG场景) */
	String SIMILAR_QUESTIONS_USER = "similar-questions-user.st";

	/** 相似问题用户提示词(手动问答场景) */
	String SIMILAR_QUESTIONS_MANUAL_USER = "similar-questions-manual-user.st";

	// ==================== OTHER 其他 ====================
	/** 基础系统提示词 */
	String BASE_SIMPLE_SYSTEM = "base-simple-system.st";

	/** 元提示词 */
	String META_PROMPT = "meta-prompt.st";

	/** 推理系统提示词 */
	String REASON_SYSTEM = "reason-system.st";

	/** 系统用户函数调用 */
	String SYS_USER_FUNCTION_CALLING = "SysUserFunctionCalling.st";

	/** 用户 JSON */
	String USER_JSON = "user-json.st";

	/** 网页搜索 */
	String WEB_SEARCH = "web-search.st";

	// ==================== MEMORY 长期记忆相关 ====================
	/**
	 * mem0 长期记忆注入提示词
	 */
	String MEM0_MEMORY_PROMPT = "mem0-memory-prompt.st";

	// ==================== SKILL 技能聊天相关 ====================
	/** Skill聊天系统提示词 */
	String SKILL_SYSTEM = "skill_system.st";

	/** Skill 安全检测系统提示词 */
	String SKILL_RISK_CHECK_SYSTEM = "skill-risk-check-system.st";

	/** Skill 安全检测用户提示词 */
	String SKILL_RISK_CHECK_USER = "skill-risk-check-user.st";

	/**
	 * Agent Skills 自动发现提示词（LLM 通过 activate_skill 按需激活）
	 */
	String AGENT_SKILLS = "agent-skills.st";

	/**
	 * Agent Skills 预激活提示词（用户明确选定技能，内容直接注入）
	 */
	String AGENT_SKILLS_ACTIVATED = "agent-skills-activated.st";

	/**
	 * Skill 会话附件上下文提示词。
	 */
	String SKILL_ATTACHMENT_CONTEXT = "skill-attachment-context.ftl";

	/**
	 * Skill 图片附件分析提示词。
	 */
	String SKILL_ATTACHMENT_IMAGE_ANALYSIS = "skill-attachment-image-analysis.ftl";

	/** 知识库决策指令，无模板变量。 */
	String DECISION_DATASET = "decision-dataset.st";

	/** 技能决策指令，变量 skillDescription 为技能名称与描述。 */
	String DECISION_SKILL = "decision-skill.st";

	/** 工作流意图决策指令，无模板变量。 */
	String DECISION_WORKFLOW = "decision-workflow.st";

	/** AI 问数数据集决策指令。 */
	String DECISION_CHAT2SQL = "decision-chat2sql.st";

	/** RAG 提示注入判断，必需模板变量 passageId 指定 state.passages 中的目标切片，问题通过 state.query 传递。 */
	String DECISION_RAG_INJECTION = "decision-rag-injection.st";

	/** RAG 冲突证据判断，必需模板变量 passageId 指定 state.passages 中的目标切片，问题通过 state.query 传递。 */
	String DECISION_RAG_CONFLICT = "decision-rag-conflict.st";

	/** RAG 查询相关性判断，必需模板变量 passageId 指定 state.passages 中的目标切片，问题通过 state.query 传递。 */
	String DECISION_RAG_RELEVANCE = "decision-rag-relevance.st";

	/** RAG 答案证据判断，必需模板变量 passageId 指定 state.passages 中的目标切片，问题通过 state.query 传递。 */
	String DECISION_RAG_EVIDENCE = "decision-rag-evidence.st";

	/** TypeSafe 安全检查问题及中文结果模板。 */
	String DECISION_SECURITY = "decision-security.ftl";

}
