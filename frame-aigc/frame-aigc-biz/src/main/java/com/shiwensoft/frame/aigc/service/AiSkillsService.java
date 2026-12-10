package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.entity.AiSkillsFileEntity;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * AI Skills 技能配置服务接口
 * <p>
 * 定义技能管理的核心业务方法，包括：
 * <ul>
 * <li>技能包上传解析：解压 ZIP 文件，解析 SKILL.md，存储技能配置和支持文件</li>
 * <li>支持文件查询：获取技能关联的附属文件列表</li>
 * <li>级联删除：删除技能时同步清理关联的支持文件</li>
 * </ul>
 *
 * @author frame
 * @date 2026-02-09
 */
public interface AiSkillsService extends IService<AiSkillsEntity> {

	/**
	 * 上传并解析 Skills ZIP 包，自动存储到主表和子表
	 * @param file ZIP 文件
	 * @return 解析后的技能实体
	 */
	AiSkillsEntity uploadAndParseSkill(MultipartFile file);

	/**
	 * 导入专家包内的 Skill。
	 * <p>
	 * 当前租户已存在同名、内容完全一致且已启用的记录时直接复用；否则沿用上传安全校验后新建。
	 * @param content SKILL.md 全文，不可为空白
	 * @param files 支持文件相对路径到原始字节，不可为 null，不含 SKILL.md
	 * @return 复用或新建后的技能实体，不会返回 null
	 * @throws IllegalArgumentException SKILL.md 缺少 name，或同名记录内容不同、已停用
	 */
	AiSkillsEntity importPackagedSkill(String content, Map<String, byte[]> files);

	/**
	 * 手工新增技能配置
	 * @param skill 技能实体
	 * @return 是否成功
	 */
	boolean saveSkill(AiSkillsEntity skill);

	/**
	 * 更新技能配置
	 * @param skill 技能实体
	 * @return 是否成功
	 */
	boolean updateSkill(AiSkillsEntity skill);

	/**
	 * 获取技能的支持文件列表
	 * @param skillId 技能ID
	 * @return 支持文件列表
	 */
	List<AiSkillsFileEntity> getSkillFiles(Long skillId);

	/**
	 * 删除技能（同时删除关联的支持文件）
	 * @param skillId 技能ID
	 * @return 是否成功
	 */
	boolean removeSkillWithFiles(Long skillId);

	/**
	 * 批量删除技能（同时删除关联的支持文件）
	 * @param skillIds 技能ID列表
	 * @return 是否成功
	 */
	boolean removeSkillsWithFiles(List<Long> skillIds);

	/**
	 * 导出单个技能到文件系统
	 * <p>
	 * 将数据库中的技能配置还原为 Claude Code Skills 标准目录结构： <pre>
	 * skill-name/
	 * ├── SKILL.md           # 主要说明（从 AiSkillsEntity 生成）
	 * ├── template.md        # 支持文件（从 AiSkillsFileEntity 还原）
	 * └── examples/
	 *     └── sample.md
	 * </pre>
	 * @param skillId 技能ID
	 * @param targetDir 目标目录路径
	 * @param overwrite 是否覆盖已存在的文件
	 * @return 是否成功导出（如果文件已存在且 overwrite=false，返回 false）
	 */
	boolean exportSkillToFileSystem(Long skillId, String targetDir, boolean overwrite);

}
