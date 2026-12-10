package com.shiwensoft.frame.aigc.support.exception;

import com.shiwensoft.frame.aigc.dto.SkillRiskDTO;
import lombok.Getter;

/**
 * Skill 安全检测命中风险异常
 * <p>
 * 携带结构化风控结果，由 AiSkillsController 捕获后转为 R.failed(data, msg) 返回前端；
 * message 为拼接好的文案，供日志和不识别 data 的调用方兜底展示。
 *
 * @author frame
 * @since 2026/6/10
 */
@Getter
public class SkillRiskException extends RuntimeException {

    /** 结构化风控结果，含原因和命中片段 */
    private final SkillRiskDTO risk;

    public SkillRiskException(String message, SkillRiskDTO risk) {
        super(message);
        this.risk = risk;
    }

}
