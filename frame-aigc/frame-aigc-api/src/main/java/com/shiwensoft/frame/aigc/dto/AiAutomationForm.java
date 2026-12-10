package com.shiwensoft.frame.aigc.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record AiAutomationForm(String id, @NotBlank @Size(max = 100) String name, @NotBlank @Size(max = 16000) String prompt,
		@NotBlank @Size(max = 100) String cron, @Size(max = 100) List<@NotNull @Positive Long> skillIds,
		boolean enable) {
	public String skills() {
		return skillIds == null ? ""
				: String.join(",", skillIds.stream().distinct().sorted().map(String::valueOf).toList());
	}
}
