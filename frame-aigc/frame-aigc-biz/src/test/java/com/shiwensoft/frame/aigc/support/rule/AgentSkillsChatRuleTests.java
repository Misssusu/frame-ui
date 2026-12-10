package com.shiwensoft.frame.aigc.support.rule;

import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.entity.AiSkillsFileEntity;
import com.shiwensoft.frame.aigc.mapper.AiSkillsFileMapper;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentException;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.systemone.DecisionRoutingService;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.service.tool.search.ToolSearchStrategy;
import dev.langchain4j.skills.FileSystemSkillLoader;
import dev.langchain4j.skills.shell.ShellSkills;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentSkillsChatRuleTests {

    @Mock
    private DecisionRoutingService decisionRoutingService;

	@Mock
	private ModelProvider modelProvider;

	@Mock
	private AiSkillsService aiSkillsService;

	@Mock
	private AiSkillsFileMapper aiSkillsFileMapper;

	@Mock
	private ToolSearchStrategy toolSearchStrategy;

	@Mock
	private ChatMemoryProvider chatMemoryProvider;

	@Mock
	private SkillAttachmentWorkspaceService attachmentWorkspaceService;

	@Mock
	private PromptBuilder promptBuilder;

	private AgentSkillsChatRule rule;

	@BeforeEach
	void setUp() {
		rule = new AgentSkillsChatRule(modelProvider, decisionRoutingService, aiSkillsService, aiSkillsFileMapper, toolSearchStrategy,
				chatMemoryProvider, attachmentWorkspaceService, promptBuilder);
	}

    @ParameterizedTest
    @ValueSource(strings = { "# Instructions\nRun the task.",
            "---\nname: stale-name\ndescription: stale description\n---\n\n# Instructions\nRun the task." })
    void loadsShellSkillUsingEntityMetadata(String content, @TempDir Path directory) throws Exception {
        AiSkillsEntity skill = new AiSkillsEntity();
        skill.setSkillId(1L);
        skill.setName("test-skill");
        skill.setDescription("处理任务: 文件分析\n保留多行描述");
        skill.setSkillContent(content);
        AiSkillsFileEntity resource = new AiSkillsFileEntity();
        resource.setSkillId(1L);
        resource.setFilePath("references/guide.md");
        resource.setFileContent("Reference instructions");
        when(aiSkillsFileMapper.selectList(any())).thenReturn(List.of(resource));

        ReflectionTestUtils.invokeMethod(rule, "writeShellSkillsToDir", List.of(skill), directory);

        var skills = FileSystemSkillLoader.loadSkills(directory);
        assertThat(skills).hasSize(1);
        var loaded = skills.get(0);
        assertThat(loaded.name()).isEqualTo(skill.getName());
        assertThat(loaded.description()).isEqualTo(skill.getDescription());
        assertThat(loaded.content()).isEqualTo("# Instructions\nRun the task.");
        assertThat(loaded.resources()).hasSize(1);
        assertThat(Files.readString(loaded.basePath().resolve("references/guide.md")))
                .isEqualTo(resource.getFileContent());
        assertThat(ShellSkills.builder().skills(skills).build().formatAvailableSkills())
                .contains(skill.getName());
        assertThat(skill.getSkillContent()).isEqualTo(content);
    }

	@Test
	void rejectsBlankTaskBeforeResolvingAttachments() {
		ChatMessageDTO message = new ChatMessageDTO();
		message.setContent(" ");

		List<AiMessageResultDTO> results = rule.process(message).collectList().block();

		assertThat(results).hasSize(1);
		assertThat(results.get(0).getMessage()).isEqualTo("请输入任务说明");
		verify(attachmentWorkspaceService, never()).resolve(any());
	}

	@Test
	void returnsAttachmentOwnershipFailureToCaller() {
		ChatMessageDTO message = new ChatMessageDTO();
		message.setContent("分析附件");
		when(attachmentWorkspaceService.resolve(message))
			.thenThrow(new SkillAttachmentException("当前会话不属于登录用户"));

		List<AiMessageResultDTO> results = rule.process(message).collectList().block();

		assertThat(results).hasSize(1);
		assertThat(results.get(0).getMessage()).isEqualTo("当前会话不属于登录用户");
		verifyNoInteractions(aiSkillsService);
	}

}
