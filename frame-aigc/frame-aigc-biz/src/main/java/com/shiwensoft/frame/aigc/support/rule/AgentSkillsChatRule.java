package com.shiwensoft.frame.aigc.support.rule;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.entity.AiSkillsFileEntity;
import com.shiwensoft.frame.aigc.mapper.AiSkillsFileMapper;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.aigc.service.AiStreamAssistantService;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentException;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentToolProvider;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentSnapshot;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentWorkspace;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.systemone.DecisionRoutingService;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.aigc.support.util.SkillMdParser;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.TokenStream;
import dev.langchain4j.service.tool.ToolProvider;
import dev.langchain4j.service.tool.search.ToolSearchStrategy;
import dev.langchain4j.skills.FileSystemSkillLoader;
import dev.langchain4j.skills.Skill;
import dev.langchain4j.skills.SkillResource;
import dev.langchain4j.skills.Skills;
import dev.langchain4j.skills.shell.RunShellCommandToolConfig;
import dev.langchain4j.skills.shell.ShellSkills;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.aigc.constant.AiPromptField.systemTime;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.AGENT_SKILLS;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.AGENT_SKILLS_ACTIVATED;

/**
 * Agent Skills 聊天规则实现
 * <p>
 * 基于 LangChain4j Skills API（Tool Mode）实现技能驱动的聊天功能。
 * 将数据库中的 AI Skills 配置转换为 LangChain4j Skill 对象，
 * 支持两种触发模式：
 * <ul>
 *   <li>预激活模式：用户明确选定 Skill 时，直接将技能内容注入系统提示词，确保必定触发</li>
 *   <li>自动发现模式：未指定 Skill 时，通过 activate_skill 工具让 LLM 按需加载</li>
 * </ul>
 *
 * @author frame
 * @date 2026-03-06
 * @see dev.langchain4j.skills.Skills
 */
@Slf4j
@Component("skillsChat")
@RequiredArgsConstructor
public class AgentSkillsChatRule implements ChatRule {

    private final ModelProvider modelProvider;

    private final DecisionRoutingService decisionRoutingService;

    private final AiSkillsService aiSkillsService;

    private final AiSkillsFileMapper aiSkillsFileMapper;

    private final ToolSearchStrategy toolSearchStrategy;

    private final ChatMemoryProvider chatMemoryProvider;

    private final SkillAttachmentWorkspaceService attachmentWorkspaceService;

    private final PromptBuilder promptBuilder;

    /**
     * 执行普通 Skills 对话；自动发现可先经过决策筛选，显式技能保持原选择。
     * @param chatMessageDTO 非 null 聊天请求，须包含任务说明
     * @return 流式执行结果；任务为空、附件无效或决策拒识时返回提示流
     * @throws RuntimeException 决策候选查询或提示词加载失败时
     */
    @Override
    public Flux<AiMessageResultDTO> process(ChatMessageDTO chatMessageDTO) {
        if (StrUtil.isBlank(chatMessageDTO.getContent())) {
            return Flux.just(new AiMessageResultDTO("请输入任务说明"));
        }
        AttachmentSnapshot attachmentSnapshot;
        try {
            attachmentSnapshot = attachmentWorkspaceService.resolve(chatMessageDTO);
        } catch (SkillAttachmentException exception) {
            return Flux.just(new AiMessageResultDTO(exception.getMessage()));
        }

        boolean userSpecified = hasSpecifiedSkill(chatMessageDTO);

        List<AiSkillsEntity> skillEntities = resolveSkills(chatMessageDTO);
        if (CollUtil.isEmpty(skillEntities)) {
            return Flux.just(new AiMessageResultDTO("未找到可用的 Skill 配置，请检查技能是否已启用"));
        }

        if (!userSpecified) {
            DecisionRoutingService.Selection<AiSkillsEntity> selection = decisionRoutingService.selectSkills(chatMessageDTO, skillEntities);
            if (!selection.useLegacy()) {
                if (selection.status() != DecisionRoutingService.Status.MATCH) {
                    return Flux.just(new AiMessageResultDTO(selection.message("Skill")));
                }
                skillEntities = selection.items();
            }
        }

        // 按是否 Shell Mode 分组
        Map<Boolean, List<AiSkillsEntity>> partitioned = skillEntities.stream()
                .collect(Collectors.partitioningBy(e -> YesNoEnum.YES.getCode().equals(e.getShellModel())));
        List<AiSkillsEntity> regularEntities = partitioned.get(false);
        List<AiSkillsEntity> shellEntities = partitioned.get(true);

        Path tempDir = null;
        try {
            // 普通 Skills：批量查询文件避免 N+1
            Skills agentSkills = null;
            if (CollUtil.isNotEmpty(regularEntities)) {
                List<Long> skillIds = regularEntities.stream().map(AiSkillsEntity::getSkillId).toList();
                Map<Long, List<AiSkillsFileEntity>> filesBySkillId = aiSkillsFileMapper.selectList(
                                Wrappers.<AiSkillsFileEntity>lambdaQuery().in(AiSkillsFileEntity::getSkillId, skillIds))
                        .stream().collect(Collectors.groupingBy(AiSkillsFileEntity::getSkillId));

                List<Skill> skills = regularEntities.stream()
                        .map(e -> toSkill(e, filesBySkillId.getOrDefault(e.getSkillId(), List.of())))
                        .toList();
                agentSkills = Skills.from(skills);
            }

            // Shell Skills 与会话附件共享同一个临时工作区，Skill 定义放在独立 skills/ 目录。
            ShellSkills shellSkills = null;
            AttachmentWorkspace attachmentWorkspace = null;
            if (CollUtil.isNotEmpty(shellEntities) || !attachmentSnapshot.isEmpty()) {
                tempDir = Files.createTempDirectory("frame-shell-skills-");
            }
            if (CollUtil.isNotEmpty(shellEntities)) {
                Path skillsDirectory = tempDir.resolve("skills");
                writeShellSkillsToDir(shellEntities, skillsDirectory);
                shellSkills = ShellSkills.builder()
                        .skills(FileSystemSkillLoader.loadSkills(skillsDirectory))
                        .runShellCommandToolConfig(RunShellCommandToolConfig.builder()
                                .workingDirectory(tempDir)
                                .build())
                        .build();
            }
            if (!attachmentSnapshot.isEmpty()) {
                attachmentWorkspace = attachmentWorkspaceService.materialize(tempDir, attachmentSnapshot);
            }

            // 合并 ToolProvider
            List<ToolProvider> toolProviders = new ArrayList<>();
            if (agentSkills != null) toolProviders.add(agentSkills.toolProvider());
            if (shellSkills != null) toolProviders.add(shellSkills.toolProvider());
            if (attachmentWorkspace != null) {
                toolProviders.add(new SkillAttachmentToolProvider(modelProvider, attachmentWorkspace, promptBuilder));
            }

            Pair<StreamingChatModel, AiStreamAssistantService> servicePair = modelProvider
                    .getAiStreamAssistant(chatMessageDTO.getModelName());

            AiServices<AiStreamAssistantService> builder = AiServices.builder(AiStreamAssistantService.class)
                    .streamingChatModel(servicePair.getKey())
                    .toolSearchStrategy(toolSearchStrategy)
                    .chatMemoryProvider(chatMemoryProvider);
            for (ToolProvider tp : toolProviders) {
                builder = builder.toolProvider(tp);
            }
            AiStreamAssistantService assistant = builder.build();

            String systemPrompt = userSpecified
                    ? renderActivatedSystemPrompt(skillEntities)
                    : renderDiscoverySystemPrompt(agentSkills, shellSkills);

            String userPrompt = chatMessageDTO.getContent()
                    + attachmentWorkspaceService.renderPromptContext(attachmentSnapshot);
            TokenStream tokenStream = assistant.chatTokenStream(chatMessageDTO.getConversationId(), systemPrompt,
                    userPrompt);

            final Path finalTempDir = tempDir;
            return Flux.create(fluxSink -> {
                fluxSink.onDispose(() -> deleteTempDir(finalTempDir));
                tokenStream.beforeToolExecution(beforeToolExecution -> {
                            AiMessageResultDTO.ToolInfo toolInfo = new AiMessageResultDTO.ToolInfo();
                            toolInfo.setName(beforeToolExecution.request().name());
                            toolInfo.setParams(beforeToolExecution.request().arguments());
                            AiMessageResultDTO aiMessageResultDTO = new AiMessageResultDTO();
                            aiMessageResultDTO.setToolInfo(toolInfo);
                            fluxSink.next(aiMessageResultDTO);
                        })
                        .onPartialResponse(message -> fluxSink.next(new AiMessageResultDTO(message)))
                        .onCompleteResponse(chatResponse -> {
                            deleteTempDir(finalTempDir);
                            fluxSink.complete();
                        })
                        .onError(error -> {
                            deleteTempDir(finalTempDir);
                            fluxSink.error(error);
                        })
                        .start();
            });
        } catch (SkillAttachmentException e) {
            deleteTempDir(tempDir);
            return Flux.just(new AiMessageResultDTO(e.getMessage()));
        } catch (IOException e) {
            deleteTempDir(tempDir);
            log.error("创建 Shell Skills 临时目录失败", e);
            return Flux.error(e);
        } catch (RuntimeException e) {
            deleteTempDir(tempDir);
            throw e;
        }
    }

    /**
     * 预激活模式系统提示词：用户明确选定了 Skill，将技能内容直接注入，
     * 确保 LLM 必定按照技能指令执行。
     */
    private String renderActivatedSystemPrompt(List<AiSkillsEntity> skillEntities) {
        StringBuilder sb = new StringBuilder();
        for (AiSkillsEntity skill : skillEntities) {
            sb.append("### 技能: ").append(skill.getName()).append("\n");
            sb.append("**描述**: ").append(skill.getDescription()).append("\n\n");
            sb.append(skill.getSkillContent()).append("\n\n");
        }
        return PromptBuilder.render(AGENT_SKILLS_ACTIVATED, Map.of(
                "skillInstructions", sb.toString(),
                systemTime, DateUtil.now()));
    }

    /**
     * 自动发现模式系统提示词：提供技能目录让 LLM 通过 activate_skill 工具按需激活。
     */
    private String renderDiscoverySystemPrompt(Skills agentSkills, ShellSkills shellSkills) {
        StringBuilder availableSkills = new StringBuilder();
        if (agentSkills != null) {
            availableSkills.append(agentSkills.formatAvailableSkills());
        }
        if (shellSkills != null) {
            if (!availableSkills.isEmpty()) availableSkills.append("\n");
            availableSkills.append(shellSkills.formatAvailableSkills());
        }
        return PromptBuilder.render(AGENT_SKILLS, Map.of(
                "availableSkills", availableSkills.toString(),
                systemTime, DateUtil.now()));
    }

    /**
     * 将 Shell Mode Skill 实体写入临时目录，供 FileSystemSkillLoader 加载。
     * 每个 Skill 对应一个子目录，包含 SKILL.md 及其关联资源文件。
     */
    private void writeShellSkillsToDir(List<AiSkillsEntity> shellEntities, Path tempDir) throws IOException {
        // 批量查询所有 Shell Skills 的文件，避免 N+1
        List<Long> shellSkillIds = shellEntities.stream().map(AiSkillsEntity::getSkillId).toList();
        Map<Long, List<AiSkillsFileEntity>> filesBySkillId = aiSkillsFileMapper.selectList(
                        Wrappers.<AiSkillsFileEntity>lambdaQuery().in(AiSkillsFileEntity::getSkillId, shellSkillIds))
                .stream().collect(Collectors.groupingBy(AiSkillsFileEntity::getSkillId));

        for (AiSkillsEntity entity : shellEntities) {
            Path skillDir = tempDir.resolve(entity.getName());
            Files.createDirectories(skillDir);
            // 与普通 Skills 一致，以数据库字段为元数据来源；编辑器允许正文不含 frontmatter。
            String content = new SkillMdParser().parse(StrUtil.nullToEmpty(entity.getSkillContent()))
                    .getMarkdownContent();
            String skillMarkdown = "---\nname: |\n" + entity.getName().indent(2)
                    + "description: |\n" + StrUtil.nullToEmpty(entity.getDescription()).indent(2)
                    + "---\n\n" + content;
            Files.writeString(skillDir.resolve("SKILL.md"), skillMarkdown);

            List<AiSkillsFileEntity> fileEntities = filesBySkillId.getOrDefault(entity.getSkillId(), List.of());
            for (AiSkillsFileEntity file : fileEntities) {
                if (StrUtil.isBlank(file.getFilePath()) || StrUtil.isBlank(file.getFileContent())) continue;
                Path targetPath = skillDir.resolve(file.getFilePath()).normalize();
                Files.createDirectories(targetPath.getParent());
                Files.writeString(targetPath, file.getFileContent());
            }
        }
    }

    /**
     * 删除临时目录（忽略错误）。
     */
    private void deleteTempDir(Path tempDir) {
        if (tempDir == null) return;
        try {
            try (var walk = Files.walk(tempDir)) {
                walk.sorted(java.util.Comparator.reverseOrder())
                        .forEach(p -> {
                            try {
                                Files.deleteIfExists(p);
                            } catch (IOException ignored) {
                            }
                        });
            }
        } catch (IOException ignored) {
        }
    }

    /**
     * 解析要使用的 Skill 列表。
     * 如果请求指定了 skillId（逗号分隔支持多个），按 ID 查询；
     * 否则加载所有已启用的 Skill。
     */
    private List<AiSkillsEntity> resolveSkills(ChatMessageDTO chatMessageDTO) {
        if (hasSpecifiedSkill(chatMessageDTO)) {
            String skillIdStr = chatMessageDTO.getExtDetails().getSkillId();
            List<Long> skillIds = StrUtil.splitTrim(skillIdStr, StrUtil.COMMA).stream()
                    .map(Long::parseLong)
                    .toList();
            return aiSkillsService.listByIds(skillIds).stream()
                    .filter(s -> YesNoEnum.YES.getCode().equals(s.getSkillEnabled()))
                    .toList();
        }

        return aiSkillsService.list(Wrappers.<AiSkillsEntity>lambdaQuery()
                .eq(AiSkillsEntity::getSkillEnabled, YesNoEnum.YES.getCode()));
    }

    /**
     * 将数据库 Skill 实体转换为 LangChain4j Skill 对象，
     * 同时加载关联的支持文件作为 SkillResource。
     */
    private Skill toSkill(AiSkillsEntity entity, List<AiSkillsFileEntity> fileEntities) {
        List<SkillResource> resources = fileEntities.stream()
                .<SkillResource>map(file -> SkillResource.builder()
                        .relativePath(file.getFilePath())
                        .content(file.getFileContent())
                        .build())
                .toList();

        return Skill.builder()
                .name(entity.getName())
                .description(entity.getDescription())
                .content(entity.getSkillContent())
                .resources(resources)
                .build();
    }

    /**
     * 判断用户是否指定了 Skill ID。
     */
    private boolean hasSpecifiedSkill(ChatMessageDTO dto) {
        return Objects.nonNull(dto.getExtDetails())
                && StrUtil.isNotBlank(dto.getExtDetails().getSkillId());
    }

}
