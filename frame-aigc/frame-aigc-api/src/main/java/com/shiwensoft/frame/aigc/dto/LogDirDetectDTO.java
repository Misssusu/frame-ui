package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 日志目录探测结果 DTO
 *
 * @author frame
 * @date 2025-01-26
 */
@Data
@Schema(description = "日志目录探测结果")
public class LogDirDetectDTO {

    /**
     * 探测到的默认日志目录
     */
    @Schema(description = "探测到的默认日志目录")
    private String detectedLogDir;

    /**
     * 探测来源（logging.file.path / LOG_PATH / user.dir 等）
     */
    @Schema(description = "探测来源")
    private String source;

    /**
     * 允许的日志目录白名单
     */
    @Schema(description = "允许的日志目录白名单")
    private List<String> allowedLogRoots;

}
