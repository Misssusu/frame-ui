package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes;

import lombok.Data;

/**
 * AI Skills 节点配置 用于在工作流中调用 Claude Agent SDK 的 Skills 能力
 *
 * @author frame
 * @date 2026/03/27
 */
@Data
public class AiSkillsNode {

    /**
     * Skill ID，支持多个 ID 以英文逗号分隔
     */
    private String skillId;

    /**
     * Skill 名称，用于界面显示，多个名称以英文逗号分隔
     */
    private String skillName;

    /**
     * 输入提示词，发送给 Skill 的指令内容
     */
    private String prompt;

}
