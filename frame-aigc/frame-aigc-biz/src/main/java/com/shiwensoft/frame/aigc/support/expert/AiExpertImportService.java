package com.shiwensoft.frame.aigc.support.expert;

import com.shiwensoft.frame.aigc.service.AiSkillsService;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.aigc.constant.AiExpertKindEnums;
import com.shiwensoft.frame.aigc.entity.AiExpertEntity;
import com.shiwensoft.frame.aigc.support.util.WorkBuddyExpertParser;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * 将 WorkBuddy 原包转换为后台统一维护的专家、成员与 Skill，失败时整包回滚。
 *
 * @author frame
 * @date 2026-09-11
 */
@Service
@RequiredArgsConstructor
public class AiExpertImportService {

	private final WorkBuddyExpertParser parser;

	private final AiExpertService experts;

	private final AiSkillsService skills;

	private final Validator validator;

	/**
	 * 一次导入的落库摘要，供管理端提示与桌面端后续同步。
	 *
	 * @param expertId 主专家或专家团主键
	 * @param kind {@link AiExpertKindEnums} 存储值
	 * @param expertCount 本次写入的专家与专家团条数
	 * @param skillCount 关联 Skill 数（含复用已有记录）
	 */
	public record ImportResult(String expertId, String kind, int expertCount, int skillCount) {
	}

	/**
	 * 解析并导入压缩包。同名专家/专家团直接失败；同名 Skill 仅在内容完全一致且已启用时复用。
	 * @param file ZIP、tar.gz 或 tgz，不可为空
	 * @return 导入摘要，不会返回 null
	 * @throws IOException 读取上传流失败时
	 * @throws IllegalArgumentException 包格式非法、校验失败或同名冲突时
	 */
	@Transactional(rollbackFor = Exception.class)
	public ImportResult importPackage(MultipartFile file) throws IOException {
		var bundle = parser.parse(file);
		var main = definition(bundle.kind(), bundle.name(), bundle.description(), bundle.prompt(), bundle.avatar());
		List<AiExpertEntity> members = bundle.agents()
			.stream()
			.map(agent -> definition(AiExpertKindEnums.AGENT.getType(), agent.name(), agent.description(),
					agent.prompt(), agent.avatar()))
			.toList();
		List<AiExpertEntity> definitions = new ArrayList<>(members);
		definitions.add(main);
		for (AiExpertEntity definition : definitions) {
			var errors = validator.validate(definition);
			if (CollUtil.isNotEmpty(errors)) {
				throw new IllegalArgumentException(
						errors.iterator().next().getPropertyPath() + ": " + errors.iterator().next().getMessage());
			}
			if (experts.count(Wrappers.<AiExpertEntity>lambdaQuery()
				.eq(AiExpertEntity::getName, definition.getName())
				.eq(AiExpertEntity::getKind, definition.getKind())) > 0) {
				throw new IllegalArgumentException("已存在同名专家或专家团，请先调整名称：" + definition.getName());
			}
		}
		List<String> skillIds = new ArrayList<>();
		for (var skill : bundle.skills()) {
			String id = String.valueOf(skills.importPackagedSkill(skill.content(), skill.files()).getSkillId());
			if (skillIds.contains(id)) {
				throw new IllegalArgumentException("包内 Skill 名称重复");
			}
			skillIds.add(id);
		}
		if (AiExpertKindEnums.TEAM.getType().equals(bundle.kind())) {
			var ids = new LinkedHashMap<String, String>();
			for (int i = 0; i < members.size(); i++) {
				var member = members.get(i);
				member.setSkillIds(skillIds);
				save(member);
				ids.put(bundle.agents().get(i).key(), member.getExpertId());
			}
			main.setLeadExpertId(ids.remove(bundle.lead()));
			main.setMemberIds(new ArrayList<>(ids.values()));
		}
		else {
			main.setSkillIds(skillIds);
		}
		save(main);
		return new ImportResult(main.getExpertId(), main.getKind(), definitions.size(), skillIds.size());
	}

	private void save(AiExpertEntity entity) {
		if (!experts.saveDefinition(entity, false)) {
			throw new IllegalStateException("专家导入未成功，请重试");
		}
	}

	private static AiExpertEntity definition(String kind, String name, String description, String prompt,
			String avatar) {
		var entity = new AiExpertEntity();
		entity.setKind(kind);
		entity.setName(name);
		entity.setDescription(description);
		entity.setPrompt(prompt);
		entity.setAvatar(avatar);
		entity.setEnabled(true);
		entity.setSkillIds(List.of());
		entity.setMemberIds(List.of());
		entity.setLeadExpertId(StrUtil.EMPTY);
		return entity;
	}

}
