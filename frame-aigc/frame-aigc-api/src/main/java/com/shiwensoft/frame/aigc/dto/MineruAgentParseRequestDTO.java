package com.shiwensoft.frame.aigc.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

/**
 * Mineru Agent 轻量解析申请上传请求
 *
 * @author frame
 * @date 2026/05/12
 */
@Data
public class MineruAgentParseRequestDTO {

    /**
     * 文件名
     */
    @JsonProperty("file_name")
    private String fileName;

}
