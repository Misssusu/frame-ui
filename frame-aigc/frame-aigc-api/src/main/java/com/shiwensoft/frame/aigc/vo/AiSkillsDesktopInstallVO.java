package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.entity.AiSkillsFileEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * PigWork 桌面端 Skill 安装内容。
 *
 * @author frame
 */
@Data
@Builder
@Schema(description = "PigWork 桌面端 Skill 安装内容")
public class AiSkillsDesktopInstallVO {

	@Schema(description = "当前启用的 Skill 配置")
	private AiSkillsEntity skill;

	@Schema(description = "当前 Skill 的支持文件")
	private List<AiSkillsFileEntity> files;

}
