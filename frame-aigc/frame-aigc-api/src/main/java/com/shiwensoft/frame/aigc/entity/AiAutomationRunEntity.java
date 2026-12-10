package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("ai_automation_run")
public class AiAutomationRunEntity {

	@TableId(type = IdType.AUTO)
	private Long seq;

	private String id;

	private Long tenantId;

	private String taskId;

	private String name;

	private String prompt;

	@TableField(insertStrategy = FieldStrategy.NOT_NULL)
	private String skills;

	private Long executorId;

	private String executor;

	private String triggerType;

	private Long planned;

	private Long started;

	private Long finished;

	private String status;

	private String model;

	private String result;

	private String files;

	private String claimToken;

}
