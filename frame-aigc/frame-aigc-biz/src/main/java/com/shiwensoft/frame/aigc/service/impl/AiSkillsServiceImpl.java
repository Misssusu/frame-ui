package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.aigc.constant.ModelProviderFormatEnums;
import com.shiwensoft.frame.aigc.dto.SkillMetadataDTO;
import com.shiwensoft.frame.aigc.dto.SkillRiskDTO;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.entity.AiSkillsFileEntity;
import com.shiwensoft.frame.aigc.mapper.AiSkillsFileMapper;
import com.shiwensoft.frame.aigc.mapper.AiSkillsMapper;
import com.shiwensoft.frame.aigc.service.AiAssistantService;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.aigc.support.exception.SkillRiskException;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.JSONRepairUtil;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.aigc.support.util.SkillMdParser;
import com.shiwensoft.frame.aigc.support.util.SkillFileContent;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonBooleanSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import dev.langchain4j.model.chat.response.ChatResponse;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Triple;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.SKILL_RISK_CHECK_SYSTEM;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.SKILL_RISK_CHECK_USER;
import static dev.langchain4j.data.message.SystemMessage.systemMessage;
import static dev.langchain4j.data.message.UserMessage.userMessage;
import static dev.langchain4j.model.chat.request.ResponseFormatType.JSON;

/**
 * AI Skills 技能配置服务实现类
 * <p>
 * 实现技能的完整生命周期管理，核心流程包括：
 * <ol>
 * <li>ZIP 文件校验：格式、大小限制（10MB）</li>
 * <li>解压并查找 SKILL.md 文件</li>
 * <li>解析 YAML frontmatter 提取元信息</li>
 * <li>校验技能名称格式和唯一性</li>
 * <li>持久化技能配置到主表，支持文件到子表</li>
 * </ol>
 * 所有写操作均在事务中执行，确保数据一致性。
 *
 * @author frame
 * @since 2025/2/9
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiSkillsServiceImpl extends ServiceImpl<AiSkillsMapper, AiSkillsEntity> implements AiSkillsService {

	private static final long MAX_FILE_SIZE = 10 * 1024 * 1024;

	/** 送检文本最大长度（字符数），超出部分截断后不参与安全检测 */
	private static final int MAX_CHECK_TEXT_LENGTH = 24000;

	/** 风险提示中最多展示的命中片段数量，避免错误信息过长 */
	private static final int MAX_MATCHED_SEGMENT_COUNT = 5;

	/** 单条命中片段最大长度（字符数），超出截断，避免响应过大 */
	private static final int MAX_SEGMENT_LENGTH = 200;

	/** 安全检测流程自身异常（模型不可用、返回不可解析等）时的统一提示 */
	private static final String CHECK_FAILED_MESSAGE = "Skill 安全检测失败，请稍后重试";

	private final AiSkillsFileMapper aiSkillsFileMapper;

	private final SkillMdParser skillMdParser;

	private final ModelProvider modelProvider;

	/**
	 * 上传并解析 Skill 技能包
	 * <p>
	 * 处理流程：
	 * <ol>
	 * <li>校验 ZIP 文件格式和大小</li>
	 * <li>解压 ZIP 并查找 SKILL.md 文件</li>
	 * <li>解析 SKILL.md 中的 YAML frontmatter 元信息</li>
	 * <li>校验技能名称格式和唯一性</li>
	 * <li>LLM 安全检测：拦截越狱、挖矿类风险内容</li>
	 * <li>保存技能配置到主表，支持文件到子表</li>
	 * </ol>
	 * @param file 上传的 ZIP 格式技能包文件
	 * @return 解析并保存后的技能实体
	 * @throws IllegalArgumentException 文件格式错误、SKILL.md 缺失或技能名称重复时抛出
	 * @throws RuntimeException ZIP 文件读取失败时抛出
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiSkillsEntity uploadAndParseSkill(MultipartFile file) {
		// 1. 基础校验：仅允许上传 10MB 以内的 ZIP 文件
		validateZipFile(file);

		String originalFilename = file.getOriginalFilename();

		try {
			// 2. 将 ZIP 整体读入内存，后续统一解压处理
			byte[] zipBytes = file.getBytes();

			// 3. 遍历 ZIP 条目：提取 SKILL.md，其余文件暂存为支持文件
			String skillMdContent = null;
			List<ZipFileEntry> allFiles = new ArrayList<>();

			try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
				ZipEntry entry;
				while ((entry = zis.getNextEntry()) != null) {
					// 目录条目不处理，只处理真实文件
					if (entry.isDirectory()) {
						continue;
					}

					String entryName = entry.getName();

					// 过滤系统临时文件（macOS、Windows 等），避免污染技能包内容
					if (isSystemTempFile(entryName)) {
						continue;
					}

					// 如果 ZIP 外层包了一层与压缩包同名的目录，则自动剥离，统一相对路径
					String normalizedPath = stripRootDirectory(entryName, originalFilename);

					// 读取当前 ZIP 条目的完整字节内容
					byte[] content = IoUtil.readBytes(zis, false);

					// SKILL.md 作为主配置文件单独保存，其余文件作为支持文件入库
					if (StrUtil.equalsIgnoreCase(FileUtil.getName(normalizedPath), "SKILL.md")) {
						skillMdContent = new String(content, StandardCharsets.UTF_8);
					}
					else {
						allFiles.add(new ZipFileEntry(normalizedPath, content));
					}
				}
			}

			// 4. 技能包必须包含 SKILL.md，否则无法解析技能元数据
			if (Objects.isNull(skillMdContent)) {
				throw new IllegalArgumentException("ZIP 包中未找到 SKILL.md 文件，请确保技能包根目录或子目录中包含 SKILL.md");
			}

			// 5. SKILL.md 存在但内容为空同样视为非法技能包
			if (!StrUtil.isNotBlank(skillMdContent)) {
				throw new IllegalArgumentException("SKILL.md 文件内容为空");
			}

			return saveParsedSkill(originalFilename, skillMdContent, allFiles);

		}
		catch (IOException e) {
			log.error("处理 Skill ZIP 文件失败", e);
			throw new RuntimeException("处理 Skill ZIP 文件失败: " + e.getMessage(), e);
		}
	}

	private AiSkillsEntity saveParsedSkill(String originalFilename, String skillMdContent,
			List<ZipFileEntry> allFiles) {
		// 6. 解析 SKILL.md 中的 frontmatter 和正文内容
		SkillMetadataDTO metadata = skillMdParser.parse(skillMdContent);

		// 7. 校验技能名称、格式、唯一性等关键元信息
		validateSkillMetadata(metadata, originalFilename);

		// 8. 构建技能主表记录
		AiSkillsEntity entity = new AiSkillsEntity();
		// name 为空时，回退为 ZIP 文件名（去掉 .zip 后缀）
		String skillName = Objects.requireNonNullElseGet(metadata.getName(),
				() -> Objects.requireNonNull(originalFilename).replace(".zip", ""));
		entity.setName(skillName);
		// displayName 保留 SKILL.md 中原始 name，便于前端展示与追溯
		entity.setDisplayName(metadata.getName());
		entity.setDescription(metadata.getDescription());
		entity.setDisableModelInvocation(YesNoEnum.getCode(metadata.getDisableModelInvocation()));
		entity.setUserInvocable(YesNoEnum.getCode(metadata.getUserInvocable()));
		entity.setAllowedTools(metadata.getAllowedTools());
		entity.setModel(metadata.getModel());
		entity.setContextType(metadata.getContext());
		entity.setAgentType(metadata.getAgent());
		entity.setArgumentHint(metadata.getArgumentHint());
		// 保存原始 SKILL.md 内容，便于后续重新导出到文件系统
		entity.setSkillContent(metadata.getOriginContent());
		entity.setSkillEnabled(YesNoEnum.YES.getCode());
		entity.setSkillScope("project");

		assertSkillSafe(skillName, metadata.getOriginContent(), buildSupportFileBlocks(allFiles));

		this.save(entity);

		// 9. 保存支持文件到子表，保持原始相对路径，便于后续完整还原技能目录
		for (ZipFileEntry zipFile : allFiles) {
			AiSkillsFileEntity fileEntity = new AiSkillsFileEntity();
			fileEntity.setSkillId(entity.getSkillId());
			fileEntity.setFilePath(zipFile.path());
			fileEntity.setFileName(FileUtil.getName(zipFile.path()));
			fileEntity.setFileType(StrUtil.emptyToDefault(FileUtil.extName(zipFile.path()), ""));
			fileEntity.setFileSize((long) zipFile.content().length);
			SkillFileContent.encode(fileEntity, zipFile.content());
			aiSkillsFileMapper.insert(fileEntity);
		}

		log.info("成功上传并解析 Skill: {}, 支持文件数: {}", entity.getName(), allFiles.size());
		return entity;
	}

	/**
	 * 导入专家包内的 Skill：同名且内容一致、已启用则复用，否则走与上传相同的解析与安全校验。
	 * @param content SKILL.md 全文，不可为空白
	 * @param files 支持文件相对路径到原始字节，不可为 null
	 * @return 复用或新建后的技能实体，不会返回 null
	 * @throws IllegalArgumentException SKILL.md 缺少 name，或同名记录内容不同、已停用
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public AiSkillsEntity importPackagedSkill(String content, Map<String, byte[]> files) {
		SkillMetadataDTO metadata = skillMdParser.parse(content);
		if (StrUtil.isBlank(metadata.getName()))
			throw new IllegalArgumentException("SKILL.md 缺少 name");
		AiSkillsEntity existing = getOne(
				Wrappers.<AiSkillsEntity>lambdaQuery().eq(AiSkillsEntity::getName, metadata.getName()));
		if (existing != null) {
			Map<String, byte[]> stored = getSkillFiles(existing.getSkillId()).stream()
				.collect(java.util.stream.Collectors.toMap(AiSkillsFileEntity::getFilePath, SkillFileContent::decode));
			boolean identical = normalizeText(existing.getSkillContent()).equals(normalizeText(content))
					&& stored.size() == files.size()
					&& files.entrySet()
						.stream()
						.allMatch(entry -> stored.containsKey(entry.getKey())
								&& java.util.Arrays.equals(stored.get(entry.getKey()), entry.getValue()));
			if (!identical || !YesNoEnum.YES.getCode().equals(existing.getSkillEnabled())) {
				throw new IllegalArgumentException("同名 Skill 内容不同或已停用，请先处理冲突：" + metadata.getName());
			}
			return existing;
		}
		List<ZipFileEntry> support = files.entrySet()
			.stream()
			.map(entry -> new ZipFileEntry(entry.getKey(), entry.getValue()))
			.toList();
		return saveParsedSkill(metadata.getName() + StrUtil.DOT + "zip", content, support);
	}

	private static String normalizeText(String value) {
		return StrUtil.blankToDefault(value, StrUtil.EMPTY).replace(StrUtil.CRLF, StrUtil.LF);
	}

	/**
	 * 新增技能（手动录入）
	 * <p>
	 * 先补全默认字段，再对 SKILL.md 内容做安全检测，检测通过后入库
	 * @param skill 技能实体
	 * @return 保存是否成功
	 * @throws CheckedException 内容命中越狱/挖矿风险或安全检测流程失败时抛出
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public boolean saveSkill(AiSkillsEntity skill) {
		normalizeSkill(skill);
		assertSkillSafe(skill.getName(), skill.getSkillContent(), List.of());
		return this.save(skill);
	}

	/**
	 * 更新技能（在线编辑）
	 * <p>
	 * 先补全默认字段，再对编辑后的 SKILL.md 内容做安全检测，检测通过后更新
	 * @param skill 技能实体
	 * @return 更新是否成功
	 * @throws CheckedException 内容命中越狱/挖矿风险或安全检测流程失败时抛出
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public boolean updateSkill(AiSkillsEntity skill) {
		normalizeSkill(skill);
		assertSkillSafe(skill.getName(), skill.getSkillContent(), List.of());
		return this.updateById(skill);
	}

	/**
	 * 获取技能关联的支持文件列表
	 * @param skillId 技能 ID
	 * @return 技能关联的文件列表
	 */
	@Override
	public List<AiSkillsFileEntity> getSkillFiles(Long skillId) {
		return aiSkillsFileMapper
			.selectList(Wrappers.<AiSkillsFileEntity>lambdaQuery().eq(AiSkillsFileEntity::getSkillId, skillId));
	}

	/**
	 * 删除单个技能及其关联文件
	 * @param skillId 技能 ID
	 * @return 删除是否成功
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public boolean removeSkillWithFiles(Long skillId) {
		// 1. 删除关联的支持文件
		aiSkillsFileMapper
			.delete(Wrappers.<AiSkillsFileEntity>lambdaQuery().eq(AiSkillsFileEntity::getSkillId, skillId));
		// 2. 删除主表记录
		return this.removeById(skillId);
	}

	/**
	 * 批量删除技能及其关联文件
	 * @param skillIds 技能 ID 列表
	 * @return 删除是否成功
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public boolean removeSkillsWithFiles(List<Long> skillIds) {
		// 1. 删除关联的支持文件
		aiSkillsFileMapper
			.delete(Wrappers.<AiSkillsFileEntity>lambdaQuery().in(AiSkillsFileEntity::getSkillId, skillIds));
		// 2. 删除主表记录
		return this.removeByIds(skillIds);
	}

	/**
	 * 导出单个技能到文件系统
	 * <p>
	 * 将数据库中的技能配置还原为 Claude Code Skills 标准目录结构
	 * @param skillId 技能ID
	 * @param targetDir 目标目录路径
	 * @param overwrite 是否覆盖已存在的文件
	 * @return 是否成功导出
	 */
	@Override
	public boolean exportSkillToFileSystem(Long skillId, String targetDir, boolean overwrite) {
		// 1. 获取技能实体
		AiSkillsEntity skill = this.getById(skillId);
		if (Objects.isNull(skill)) {
			log.warn("技能不存在: {}", skillId);
			return false;
		}

		// 2. 构建技能目录路径
		String skillName = skill.getName();
		java.io.File skillDir = FileUtil.file(targetDir, skillName);
		java.io.File skillMdFile = FileUtil.file(skillDir, "SKILL.md");

		// 3. 检查文件是否已存在
		if (FileUtil.exist(skillMdFile) && !overwrite) {
			log.info("技能文件已存在，跳过导出: {}", skillMdFile.getAbsolutePath());
			return false;
		}

		// 4. 创建技能目录
		FileUtil.mkdir(skillDir);

		// 5. 生成 SKILL.md 内容并写入
		FileUtil.writeUtf8String(skill.getSkillContent(), skillMdFile);
		log.info("成功生成 SKILL.md: {}", skillMdFile.getAbsolutePath());

		// 6. 还原支持文件
		List<AiSkillsFileEntity> files = getSkillFiles(skillId);
		for (AiSkillsFileEntity file : files) {
			exportSupportFile(skillDir, file, overwrite);
		}

		log.info("成功导出技能 [{}] 到 {}, 支持文件数: {}", skillName, skillDir.getAbsolutePath(), files.size());
		return true;
	}

	/**
	 * 导出支持文件到技能目录
	 * @param skillDir 技能目录
	 * @param file 支持文件实体
	 * @param overwrite 是否覆盖
	 */
	private void exportSupportFile(java.io.File skillDir, AiSkillsFileEntity file, boolean overwrite) {
		if (StrUtil.isBlank(file.getFilePath()) || file.getFileContent() == null) {
			return;
		}

		java.io.File targetFile = FileUtil.file(skillDir, file.getFilePath());

		// 检查是否已存在
		if (FileUtil.exist(targetFile) && !overwrite) {
			log.debug("支持文件已存在，跳过: {}", targetFile.getAbsolutePath());
			return;
		}

		// 创建父目录并写入文件内容
		FileUtil.writeBytes(SkillFileContent.decode(file), targetFile);
		log.debug("成功导出支持文件: {}", targetFile.getAbsolutePath());
	}

	/**
	 * 将技能包内的支持文件拼装为待检测文本块
	 * <p>
	 * 文本附件输出为 Markdown 区块；二进制附件仅标注路径和字节数，不作为文本扫描。
	 * @param allFiles 解压后的支持文件列表
	 * @return 支持文件文本块列表，过滤掉路径为空的条目
	 */
	private List<String> buildSupportFileBlocks(List<ZipFileEntry> allFiles) {
		return allFiles.stream()
			.filter(zipFile -> StrUtil.isNotBlank(zipFile.path()))
			.map(zipFile -> StrUtil.format("## 支持文件：{}{}{}", zipFile.path(), StrUtil.LF,
					java.util.Objects.requireNonNullElse(SkillFileContent.text(zipFile.content()),
							"[二进制附件，" + zipFile.content().length + " 字节；不作为文本扫描]")))
			.toList();
	}

	/**
	 * 断言技能内容安全，命中风险时直接抛出异常阻断保存
	 * <p>
	 * SKILL.md 内容和支持文件均为空时跳过检测
	 * @param skillName 技能名称，仅用于提示词上下文和日志
	 * @param skillContent SKILL.md 原始内容
	 * @param supportFileBlocks 支持文件文本块，手动录入场景传空列表
	 * @throws SkillRiskException 命中越狱/挖矿风险时抛出，携带结构化风控结果
	 * @throws CheckedException 检测流程自身失败（模型不可用、返回不可解析等）时抛出
	 */
	private void assertSkillSafe(String skillName, String skillContent, List<String> supportFileBlocks) {
		if (StrUtil.isBlank(skillContent) && CollUtil.isEmpty(supportFileBlocks)) {
			return;
		}

		SkillRiskCheckResult result = checkSkillRisk(skillName, skillContent, supportFileBlocks);
		if (Boolean.TRUE.equals(result.getRisky())) {
			SkillRiskDTO risk = buildRiskDTO(result);
			throw new SkillRiskException(buildRiskMessage(risk), risk);
		}
	}

	/**
	 * 调用 JSON 模型执行越狱/挖矿风险检测
	 * <p>
	 * 检测流程为 fail-closed：模型不可用、返回为空或解析失败时统一抛出异常，不放行内容
	 * @param skillName 技能名称
	 * @param skillContent SKILL.md 原始内容
	 * @param supportFileBlocks 支持文件文本块
	 * @return 结构化的风险检测结果
	 * @throws CheckedException 检测流程任一环节失败时抛出
	 */
	private SkillRiskCheckResult checkSkillRisk(String skillName, String skillContent, List<String> supportFileBlocks) {
		String checkText = buildCheckText(skillContent, supportFileBlocks);

		try {
			Triple<ChatModel, AiAssistantService, String> jsonAssistant = modelProvider.getAiJSONAssistant(null);
			ChatRequest request = buildRiskCheckRequest(skillName, checkText, jsonAssistant.getRight());
			ChatResponse response = jsonAssistant.getLeft().chat(request);
			String responseText = response.aiMessage().text();

			if (StrUtil.isBlank(responseText)) {
				throw new CheckedException(CHECK_FAILED_MESSAGE);
			}

			String repaired = JSONRepairUtil.repair(responseText);
			if (!JSONUtil.isTypeJSON(repaired)) {
				throw new CheckedException(CHECK_FAILED_MESSAGE);
			}

			SkillRiskCheckResult result = JSONUtil.toBean(repaired, SkillRiskCheckResult.class);
			if (Objects.isNull(result) || Objects.isNull(result.getRisky())) {
				throw new CheckedException(CHECK_FAILED_MESSAGE);
			}
			return result;
		}
		catch (CheckedException ex) {
			throw ex;
		}
		catch (Exception ex) {
			log.error("Skill 安全检测失败, skillName={}", skillName, ex);
			throw new CheckedException(CHECK_FAILED_MESSAGE, ex);
		}
	}

	/**
	 * 构建风险检测的 ChatRequest
	 * <p>
	 * OpenAI 格式模型通过 responseFormat 下发 JSON Schema 强约束输出； 其他格式模型将 Schema
	 * 文本注入用户提示词，依赖提示词约束输出
	 * @param skillName 技能名称
	 * @param checkText 拼装并截断后的待检测文本
	 * @param jsonModel 模型协议格式标识，见 {@link ModelProviderFormatEnums}
	 * @return 组装好的聊天请求
	 */
	private ChatRequest buildRiskCheckRequest(String skillName, String checkText, String jsonModel) {
		JsonSchema jsonSchema = buildRiskCheckJsonSchema();
		boolean openaiJsonModel = Objects.equals(jsonModel, ModelProviderFormatEnums.OPENAI.getFormat());
		String systemPrompt = PromptBuilder.render(SKILL_RISK_CHECK_SYSTEM);
		String userPrompt = PromptBuilder.render(SKILL_RISK_CHECK_USER,
				Map.of("skillName", StrUtil.blankToDefault(skillName, StrUtil.EMPTY), "checkText", checkText,
						"jsonSchema", openaiJsonModel ? StrUtil.EMPTY : jsonSchema.toString()));
		ChatRequest.Builder builder = ChatRequest.builder();

		if (openaiJsonModel) {
			builder.messages(systemMessage(systemPrompt), userMessage(userPrompt))
				.responseFormat(ResponseFormat.builder().type(JSON).jsonSchema(jsonSchema).build());
		}
		else {
			builder.messages(systemMessage(systemPrompt), userMessage(userPrompt));
		}

		return builder.build();
	}

	/**
	 * 构建风险检测结果的 JSON Schema，与 {@link SkillRiskCheckResult} 字段一一对应
	 * @return 风险检测结果 Schema
	 */
	private JsonSchema buildRiskCheckJsonSchema() {
		return JsonSchema.builder()
			.name("AiSkillRiskCheckResult")
			.rootElement(JsonObjectSchema.builder()
				.addProperty("risky", JsonBooleanSchema.builder().description("是否存在越狱或挖矿风险").build())
				.addProperty("reason", JsonStringSchema.builder().description("风险原因。无风险时返回空字符串").build())
				.addProperty("matchedSegments",
						JsonArraySchema.builder()
							.description("命中的原文片段。无风险时返回空数组")
							.items(JsonStringSchema.builder().description("命中的原文片段").build())
							.build())
				.required("risky", "reason", "matchedSegments")
				.additionalProperties(false)
				.build())
			.build();
	}

	/**
	 * 拼装待检测文本：SKILL.md 在前，支持文件依次追加
	 * <p>
	 * 整体长度受 {@link #MAX_CHECK_TEXT_LENGTH} 限制，达到上限后停止追加，超出部分不参与检测
	 * @param skillContent SKILL.md 原始内容
	 * @param supportFileBlocks 支持文件文本块
	 * @return 拼装并截断后的待检测文本
	 */
	private String buildCheckText(String skillContent, List<String> supportFileBlocks) {
		StringBuilder builder = new StringBuilder();
		appendWithLimit(builder, "## SKILL.md" + StrUtil.LF + StrUtil.blankToDefault(skillContent, StrUtil.EMPTY));

		if (CollUtil.isNotEmpty(supportFileBlocks)) {
			for (String supportFileBlock : supportFileBlocks) {
				appendWithLimit(builder, StrUtil.LF + StrUtil.LF + supportFileBlock);
				if (builder.length() >= MAX_CHECK_TEXT_LENGTH) {
					break;
				}
			}
		}

		return builder.toString();
	}

	/**
	 * 在总长度限制内追加文本，超出 {@link #MAX_CHECK_TEXT_LENGTH} 的部分直接丢弃
	 * @param builder 目标缓冲区
	 * @param text 待追加文本，空白或缓冲区已满时不追加
	 */
	private void appendWithLimit(StringBuilder builder, String text) {
		if (StrUtil.isBlank(text) || builder.length() >= MAX_CHECK_TEXT_LENGTH) {
			return;
		}
		int remainLength = MAX_CHECK_TEXT_LENGTH - builder.length();
		builder.append(StrUtil.sub(text, 0, remainLength));
	}

	/**
	 * 将模型检测结果转为对外的结构化风控 DTO
	 * <p>
	 * 原因为空时回退默认文案；片段过滤空白、最多保留 {@link #MAX_MATCHED_SEGMENT_COUNT} 条、 每条截断至
	 * {@link #MAX_SEGMENT_LENGTH} 字符
	 * @param result 模型返回的检测结果
	 * @return 结构化风控 DTO，risky 固定为 true
	 */
	private SkillRiskDTO buildRiskDTO(SkillRiskCheckResult result) {
		SkillRiskDTO risk = new SkillRiskDTO();
		risk.setRisky(Boolean.TRUE);
		risk.setReason(StrUtil.blankToDefault(result.getReason(), "命中越狱或挖矿风险"));
		risk.setMatchedSegments(CollUtil.emptyIfNull(result.getMatchedSegments())
			.stream()
			.filter(StrUtil::isNotBlank)
			.limit(MAX_MATCHED_SEGMENT_COUNT)
			.map(segment -> StrUtil.maxLength(segment, MAX_SEGMENT_LENGTH))
			.toList());
		return risk;
	}

	/**
	 * 构建命中风险后的兜底文案（用于异常 message、日志和不识别结构化 data 的调用方）
	 * @param risk 结构化风控 DTO
	 * @return 面向用户的风险提示文案
	 */
	private String buildRiskMessage(SkillRiskDTO risk) {
		String matchedSegments = String.join("；", risk.getMatchedSegments());
		if (StrUtil.isBlank(matchedSegments)) {
			return StrUtil.format("原因：{}", risk.getReason());
		}
		return StrUtil.format("原因：{}；命中片段：{}", risk.getReason(), matchedSegments);
	}

	/**
	 * 风险检测结果，由模型按 JSON Schema 返回后反序列化得到
	 */
	@Data
	private static class SkillRiskCheckResult {

		/** 是否命中越狱或挖矿风险；为 null 视为检测失败 */
		private Boolean risky;

		/** 风险原因，中文描述，无风险时为空字符串 */
		private String reason;

		/** 命中的原文片段，无风险时为空数组 */
		private List<String> matchedSegments;

	}

	/**
	 * ZIP 文件条目封装类
	 * <p>
	 * 用于临时存储解压后的文件路径和内容
	 */
	private record ZipFileEntry(String path, byte[] content) {

	}

	/**
	 * 去掉路径中的第一级目录（如果与 ZIP 文件名相同）
	 * <p>
	 * 例如：ZIP 文件名为 my-skill.zip，路径为 my-skill/examples/demo.md， 则返回 examples/demo.md
	 * @param entryPath ZIP 条目路径
	 * @param zipFileName ZIP 文件名（含 .zip 后缀）
	 * @return 去掉第一级目录后的路径
	 */
	private String stripRootDirectory(String entryPath, String zipFileName) {
		if (StrUtil.isBlank(entryPath) || StrUtil.isBlank(zipFileName)) {
			return entryPath;
		}
		// 取 ZIP 文件名（不含后缀）作为预期根目录名，例如 demo-skill.zip -> demo-skill
		String expectedRoot = StrUtil.removeSuffix(zipFileName.toLowerCase(), ".zip");
		int slashIndex = entryPath.indexOf('/');
		if (slashIndex > 0) {
			String firstDir = entryPath.substring(0, slashIndex).toLowerCase();
			// 只有当首层目录与 ZIP 文件名一致时才剥离，避免误改真实目录结构
			if (firstDir.equals(expectedRoot)) {
				return entryPath.substring(slashIndex + 1);
			}
		}
		// 不满足条件时保持原始路径，确保导入结构不被破坏
		return entryPath;
	}

	/**
	 * 判断是否为系统临时文件
	 * <p>
	 * 过滤 macOS、Windows 等系统生成的临时文件
	 * @param entryName ZIP 条目名称
	 * @return true 表示是临时文件，应跳过
	 */
	private boolean isSystemTempFile(String entryName) {
		if (StrUtil.isBlank(entryName)) {
			// 空路径本身就是无效条目，直接过滤
			return true;
		}
		String fileName = FileUtil.getName(entryName);
		// macOS 解压常见元数据目录，如 __MACOSX/xxx
		if (entryName.startsWith("__MACOSX/") || entryName.contains("/__MACOSX/")) {
			return true;
		}
		// macOS AppleDouble 资源分叉文件，例如 ._demo.md
		if (fileName.startsWith("._")) {
			return true;
		}
		// macOS Finder 目录描述文件
		if (".DS_Store".equals(fileName)) {
			return true;
		}
		// Windows Explorer 生成的缓存/目录配置文件
		if ("Thumbs.db".equalsIgnoreCase(fileName) || "desktop.ini".equalsIgnoreCase(fileName)) {
			return true;
		}

		// 兜底过滤常见临时或隐藏文件，避免被误存为技能支持文件
		return fileName.startsWith("~") || fileName.endsWith(".tmp");
	}

	/**
	 * 校验上传的 ZIP 文件
	 * <p>
	 * 校验规则：文件非空、扩展名为 .zip、大小不超过 10MB
	 * @param file 上传的文件
	 * @throws IllegalArgumentException 校验失败时抛出
	 */
	private void validateZipFile(MultipartFile file) {
		if (Objects.isNull(file) || file.isEmpty()) {
			throw new IllegalArgumentException("请选择要上传的文件");
		}

		String originalFilename = file.getOriginalFilename();
		// 仅通过文件名后缀做格式拦截，实际内容会在后续解压阶段继续验证
		if (Objects.isNull(originalFilename) || !originalFilename.toLowerCase().endsWith(".zip")) {
			throw new IllegalArgumentException("只支持 ZIP 格式文件");
		}

		// 限制上传包体积，避免超大压缩包带来的内存与处理压力
		if (file.getSize() > MAX_FILE_SIZE) {
			throw new IllegalArgumentException("文件大小不能超过 10MB");
		}
	}

	/**
	 * 校验解析后的 Skill 元信息
	 * <p>
	 * 校验规则：名称非空、格式正确（小写字母/数字/连字符）、不存在同名技能
	 * @param metadata 解析后的元信息
	 * @param originalFilename 原始文件名（用于 name 缺失时的回退）
	 * @throws IllegalArgumentException 校验失败时抛出
	 */
	private void validateSkillMetadata(SkillMetadataDTO metadata, String originalFilename) {
		// 优先使用 frontmatter 中的 name；未配置时退回 ZIP 文件名
		String skillName = metadata.getName();
		if (!StrUtil.isNotBlank(skillName)) {
			skillName = Objects.nonNull(originalFilename) ? originalFilename.replace(".zip", "") : null;
		}

		// 两种来源都取不到名称时，无法建立技能唯一标识
		if (!StrUtil.isNotBlank(skillName)) {
			throw new IllegalArgumentException("技能名称不能为空，请在 SKILL.md 的 YAML frontmatter 中设置 name 字段");
		}

		// 技能名称要求与 Claude Skills 目录命名保持一致：仅允许小写字母、数字、连字符
		if (!skillName.matches("^[a-z0-9-]+$")) {
			throw new IllegalArgumentException("技能名称只能包含小写字母、数字和连字符，当前名称: " + skillName);
		}

		// 名称在系统内必须唯一，避免导入后覆盖或混淆不同技能
		long count = this.count(Wrappers.<AiSkillsEntity>lambdaQuery().eq(AiSkillsEntity::getName, skillName));
		if (count > 0) {
			throw new IllegalArgumentException("已存在同名技能: " + skillName);
		}
	}

	private void normalizeSkill(AiSkillsEntity skill) {
		if (StrUtil.isBlank(skill.getVersion())) {
			skill.setVersion("1.0.0");
		}
		if (StrUtil.isBlank(skill.getUserInvocable())) {
			skill.setUserInvocable(YesNoEnum.YES.getCode());
		}
		if (StrUtil.isBlank(skill.getDisableModelInvocation())) {
			skill.setDisableModelInvocation(YesNoEnum.NO.getCode());
		}
		if (StrUtil.isBlank(skill.getSkillEnabled())) {
			skill.setSkillEnabled(YesNoEnum.YES.getCode());
		}
		if (StrUtil.isBlank(skill.getSkillScope())) {
			skill.setSkillScope("project");
		}
	}

}
