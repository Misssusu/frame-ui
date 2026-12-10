package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.TemplateToken;
import lombok.Data;

import java.util.List;

@Data
public class AiEndNode {

    /**
     * End 节点输出模板。
     */
    private String template;

    /**
     * 装配阶段解析的 token 列表。
     */
    @JsonIgnore
    private List<TemplateToken> parsedTokens;

}
