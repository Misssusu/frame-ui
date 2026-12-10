package com.shiwensoft.frame.aigc.support.expert;

import com.shiwensoft.frame.aigc.service.AiSkillsService;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.aigc.constant.AiExpertKindEnums;
import com.shiwensoft.frame.aigc.entity.AiExpertEntity;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.mapper.AiExpertMapper;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.HashSet;
import com.shiwensoft.frame.aigc.dto.AiResourceSortDTO;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 专家管理配置服务。
 * <p>
 * 负责保存时校验类型、Skill 与成员引用，并覆盖客户端传入的主键（新增）与审计字段。 删除后引用该专家的专家团不会级联删除，桌面端同步后将无法启动新任务。
 *
 * @author frame
 * @date 2026-09-11
 */
@Service
@RequiredArgsConstructor
public class AiExpertService extends ServiceImpl<AiExpertMapper, AiExpertEntity> {

	private final AiSkillsService skills;

	/**
	 * 查询当前租户未删除的专家与专家团，包含停用项，按展示顺序及主键升序排列。
	 * @return 非 null 的目录列表，无记录时为空
	 */
	public List<AiExpertEntity> catalog() {
		return lambdaQuery().orderByAsc(AiExpertEntity::getSortOrder, AiExpertEntity::getExpertId).list();
	}

	/**
	 * 保存专家或专家团定义。
	 * <p>
	 * 新增忽略客户端主键与审计字段。更新不允许修改 {@code kind}。 专家团只引用已存在的专家，自身不得配置 Skill；启用中的定义所引用的 Skill /
	 * 成员必须存在且已启用。同一类型下名称不可重复，更新时排除当前定义。
	 * @param input 待保存实体，{@code skillIds}/{@code memberIds} 不可为 null；更新时 {@code expertId}
	 * 必填
	 * @param update {@code true} 更新已有记录，{@code false} 新增
	 * @return 持久化是否成功
	 * @throws CheckedException 专家不存在、同类型名称重复、类型不可更改、Skill/成员重复或不可用、专家团缺少主专家或成员时
	 */
	@Transactional(rollbackFor = Exception.class)
	public boolean saveDefinition(AiExpertEntity input, boolean update) {
		if (update) {
			AiExpertEntity existing = getById(input.getExpertId());
			if (existing == null) {
				throw new CheckedException("专家不存在");
			}
			if (!StrUtil.equals(existing.getKind(), input.getKind())) {
				throw new CheckedException("不能更改专家类型");
			}
		}
		if (count(Wrappers.<AiExpertEntity>lambdaQuery()
			.eq(AiExpertEntity::getName, input.getName())
			.eq(AiExpertEntity::getKind, input.getKind())
			.ne(update, AiExpertEntity::getExpertId, input.getExpertId())) > 0) {
			throw new CheckedException("已存在同名专家或专家团，请先调整名称：" + input.getName());
		}
		if (CollUtil.distinct(input.getSkillIds()).size() != input.getSkillIds().size()) {
			throw new CheckedException("Skill 不能重复");
		}
		if (CollUtil.isNotEmpty(input.getSkillIds())) {
			Map<String, AiSkillsEntity> skillMap = skills.listByIds(input.getSkillIds())
				.stream()
				.collect(Collectors.toMap(item -> String.valueOf(item.getSkillId()), Function.identity(),
						(left, right) -> left));
			for (String id : input.getSkillIds()) {
				AiSkillsEntity skill = skillMap.get(id);
				if (skill == null || (Boolean.TRUE.equals(input.getEnabled())
						&& !YesNoEnum.YES.getCode().equals(skill.getSkillEnabled()))) {
					throw new CheckedException("关联 Skill 不存在或已停用：" + id);
				}
			}
		}
		if (AiExpertKindEnums.TEAM.getType().equals(input.getKind())) {
			if (StrUtil.isBlank(input.getLeadExpertId()) || CollUtil.isEmpty(input.getMemberIds())
					|| input.getMemberIds().contains(input.getLeadExpertId())
					|| CollUtil.distinct(input.getMemberIds()).size() != input.getMemberIds().size()) {
				throw new CheckedException("请选择一个主专家和至少一个不重复的参与成员");
			}
			if (CollUtil.isNotEmpty(input.getSkillIds())) {
				throw new CheckedException("专家团的 Skill 由成员配置");
			}
			List<String> ids = CollUtil.newArrayList(input.getMemberIds());
			ids.add(input.getLeadExpertId());
			Map<String, AiExpertEntity> memberMap = listByIds(ids).stream()
				.collect(Collectors.toMap(AiExpertEntity::getExpertId, Function.identity(), (left, right) -> left));
			for (String id : ids) {
				AiExpertEntity member = memberMap.get(id);
				if (member == null || !AiExpertKindEnums.AGENT.getType().equals(member.getKind())
						|| (Boolean.TRUE.equals(input.getEnabled()) && !Boolean.TRUE.equals(member.getEnabled()))) {
					throw new CheckedException("成员不存在或已停用：" + id);
				}
			}
		}
		else {
			input.setLeadExpertId(StrUtil.EMPTY);
			input.setMemberIds(List.of());
		}
		input.setSortOrder(null);
		if (!update) {
			AiExpertEntity last = lambdaQuery().eq(AiExpertEntity::getKind, input.getKind())
				.orderByDesc(AiExpertEntity::getSortOrder)
				.last("LIMIT 1")
				.one();
			input.setSortOrder(last == null ? 0 : last.getSortOrder() + 10);
		}
		input.setCreateBy(null);
		input.setCreateTime(null);
		input.setUpdateBy(null);
		input.setUpdateTime(null);
		input.setDelFlag(null);
		if (!update) {
			input.setExpertId(null);
		}
		return update ? updateById(input) : save(input);
	}

	/**
	 * 保存当前租户指定类型的完整顺序，包含停用项；校验与写入在同一事务中执行。
	 * @param input 已通过 Bean Validation 的非空请求，ID 不重复且覆盖该类型全部未删除记录
	 * @return 全部顺序保存成功时为 true
	 * @throws CheckedException 类型不支持、ID 集合与当前目录不一致或任一写入失败时；事务回滚
	 */
	@Transactional(rollbackFor = Exception.class)
	public boolean sortResources(AiResourceSortDTO input) {
		if (!List.of(AiExpertKindEnums.AGENT.getType(), AiExpertKindEnums.TEAM.getType()).contains(input.getKind())) {
			throw new CheckedException("资源类型不正确");
		}
		List<String> ids = input.getIds();
		List<AiExpertEntity> current = lambdaQuery().eq(AiExpertEntity::getKind, input.getKind())
			.orderByAsc(AiExpertEntity::getExpertId)
			.last("FOR UPDATE")
			.list();
		HashSet<String> actual = new HashSet<>();
		current.forEach(item -> actual.add(item.getExpertId()));
		if (ids.size() != new HashSet<>(ids).size() || ids.size() != actual.size() || !actual.containsAll(ids)) {
			throw new CheckedException("资源列表已变化，请刷新后重新排序");
		}
		for (int index = 0; index < ids.size(); index++) {
			AiExpertEntity row = new AiExpertEntity();
			row.setExpertId(ids.get(index));
			row.setSortOrder(index * 10);
			if (!updateById(row)) {
				throw new CheckedException("排序保存失败，请刷新后重试");
			}
		}
		return true;
	}

}
