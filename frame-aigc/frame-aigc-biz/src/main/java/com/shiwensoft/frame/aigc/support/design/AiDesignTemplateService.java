package com.shiwensoft.frame.aigc.support.design;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.aigc.entity.AiDesignTemplateEntity;
import com.shiwensoft.frame.aigc.mapper.AiDesignTemplateMapper;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.net.URI;
import java.net.URL;
import java.net.URISyntaxException;
import java.net.MalformedURLException;
import java.util.HashSet;
import com.shiwensoft.frame.aigc.dto.AiResourceSortDTO;

/** 模板按租户维护，桌面端仅可读取启用资源。 */
@Service
public class AiDesignTemplateService extends ServiceImpl<AiDesignTemplateMapper, AiDesignTemplateEntity> {

	/**
	 * 查询当前租户模板，按展示顺序与主键升序排列，不含逻辑删除项。
	 * @param desktop true 时仅返回启用模板，false 时供管理端读取全部模板
	 * @return 非 null 的模板列表，无记录时为空
	 */
	public List<AiDesignTemplateEntity> catalog(boolean desktop) {
		return lambdaQuery().eq(desktop, AiDesignTemplateEntity::getEnabled, true)
			.orderByAsc(AiDesignTemplateEntity::getSortOrder, AiDesignTemplateEntity::getId)
			.list();
	}

	/**
	 * 保存管理员维护的模板；新增忽略客户端主键，更新保持类型与顺序，审计和删除字段由框架维护。
	 * @param input 已通过 Bean Validation 的非空定义；更新时 id 必填
	 * @param update true 更新已有模板，false 新增并追加到该类型末尾
	 * @return 持久化是否成功
	 * @throws CheckedException 封面 URL 非法、模板不存在或尝试更改类型时
	 */
	@Transactional(rollbackFor = Exception.class)
	public boolean saveDefinition(AiDesignTemplateEntity input, boolean update) {
		// 使用 URL 解析检查主机和端口，避免保存桌面端无法解析的目录项。
		try {
			URL cover = new URI(input.getCover()).parseServerAuthority().toURL();
			if ((!StrUtil.equals(cover.getProtocol(), "http") && !StrUtil.equals(cover.getProtocol(), "https"))
					|| StrUtil.isBlank(cover.getHost()) || cover.getPort() > 65535) {
				throw new CheckedException("请输入合法的 HTTP(S) 封面地址");
			}
		}
		catch (URISyntaxException | MalformedURLException | IllegalArgumentException ex) {
			throw new CheckedException("请输入合法的 HTTP(S) 封面地址", ex);
		}
		if (update) {
			AiDesignTemplateEntity existing = StrUtil.isBlank(input.getId()) ? null : getById(input.getId());
			if (existing == null)
				throw new CheckedException("模板不存在");
			if (!StrUtil.equals(existing.getKind(), input.getKind()))
				throw new CheckedException("不能更改模板类型");
		}
		// 只复制可维护字段，租户、审计与逻辑删除字段由框架控制。
		AiDesignTemplateEntity row = new AiDesignTemplateEntity();
		if (update)
			row.setId(input.getId());
		row.setKind(input.getKind());
		row.setName(input.getName().trim());
		row.setStyle(input.getStyle().trim());
		row.setCover(input.getCover());
		row.setGuide(input.getGuide());
		row.setCategory(input.getCategory().trim());
		if (!update) {
			AiDesignTemplateEntity last = lambdaQuery().eq(AiDesignTemplateEntity::getKind, input.getKind())
				.orderByDesc(AiDesignTemplateEntity::getSortOrder)
				.last("LIMIT 1")
				.one();
			row.setSortOrder(last == null ? 0 : last.getSortOrder() + 10);
		}
		row.setEnabled(input.getEnabled());
		return update ? updateById(row) : save(row);
	}

	/**
	 * 保存当前租户指定类型的完整顺序，包含停用项；校验与写入在同一事务中执行。
	 * @param input 已通过 Bean Validation 的非空请求，ID 不重复且覆盖该类型全部未删除记录
	 * @return 全部顺序保存成功时为 true
	 * @throws CheckedException 类型不支持、ID 集合与当前目录不一致或任一写入失败时；事务回滚
	 */
	@Transactional(rollbackFor = Exception.class)
	public boolean sortResources(AiResourceSortDTO input) {
		if (!List.of("ppt", "poster").contains(input.getKind())) {
			throw new CheckedException("资源类型不正确");
		}
		List<String> ids = input.getIds();
		List<AiDesignTemplateEntity> current = lambdaQuery().eq(AiDesignTemplateEntity::getKind, input.getKind())
			.orderByAsc(AiDesignTemplateEntity::getId)
			.last("FOR UPDATE")
			.list();
		HashSet<String> actual = new HashSet<>();
		current.forEach(item -> actual.add(item.getId()));
		if (ids.size() != new HashSet<>(ids).size() || ids.size() != actual.size() || !actual.containsAll(ids)) {
			throw new CheckedException("资源列表已变化，请刷新后重新排序");
		}
		for (int index = 0; index < ids.size(); index++) {
			AiDesignTemplateEntity row = new AiDesignTemplateEntity();
			row.setId(ids.get(index));
			row.setSortOrder(index * 10);
			if (!updateById(row)) {
				throw new CheckedException("排序保存失败，请刷新后重试");
			}
		}
		return true;
	}

}
