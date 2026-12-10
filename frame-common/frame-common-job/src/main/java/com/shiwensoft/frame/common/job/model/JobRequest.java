package com.shiwensoft.frame.common.job.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 新任务创建后处于暂停状态，启用通过独立操作完成。 */
public record JobRequest(@NotBlank @Size(max = 100) String name, @NotBlank @Size(max = 100) String handler,
		@Size(max = 10000) String parameters, @NotBlank @Size(max = 100) String cron,
		@NotBlank @Size(max = 64) String zone) {
}
