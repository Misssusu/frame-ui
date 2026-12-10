package com.shiwensoft.frame.aigc.support.a2a;

import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.aigc.support.util.SkillFileContent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 直接向容器工作区写入技能及回合输入，不创建后端目录。 */
@Component
@RequiredArgsConstructor
class AgentWorkspaceManager {

	private final AiSkillsService aiSkillsService;

	private final AioAgentRuntime runtime;

	Path createForUser(String userKey) {
		return Path.of("/workspace", userKey);
	}


	void prepareSkills(AgentExecutionContext context, List<AiSkillsEntity> skills) throws Exception {
		Map<String, byte[]> files = new LinkedHashMap<>();
		if (skills != null) {
			for (AiSkillsEntity selected : skills) {
				AiSkillsEntity skill = aiSkillsService.getById(selected.getSkillId());
				if (skill == null) {
					throw new AgentExecutionException("技能不存在");
				}
				Path name = Path.of(skill.getName());
				if (name.isAbsolute() || name.getNameCount() != 1 || ".".equals(name.toString()) || "..".equals(name.toString())) {
					throw new AgentExecutionException("技能名称必须是单个目录名");
				}
				Path directory = Path.of(".agents/skills").resolve(name);
				files.putIfAbsent(directory.resolve("SKILL.md").toString(), skill.getSkillContent().getBytes(StandardCharsets.UTF_8));
				for (var file : aiSkillsService.getSkillFiles(skill.getSkillId())) {
					if (file.getFilePath() == null || file.getFilePath().isBlank() || file.getFileContent() == null) {
						continue;
					}
					Path target = directory.resolve(file.getFilePath()).normalize();
					if (!target.startsWith(directory) || target.equals(directory)) {
						throw new AgentExecutionException("技能文件路径超出技能目录");
					}
					files.putIfAbsent(target.toString(), SkillFileContent.decode(file));
				}
			}
		}
		runtime.uploadFiles(context.worker, context.workspace, files);
	}
}
