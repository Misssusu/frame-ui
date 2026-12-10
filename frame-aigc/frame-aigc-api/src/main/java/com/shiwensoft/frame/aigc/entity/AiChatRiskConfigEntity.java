package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.shiwensoft.frame.common.core.util.TenantTable;
import lombok.Data;

/** 每租户一份生效配置；tenantId 仅由服务端登录上下文确定。 */
@Data
@TenantTable
@TableName("ai_chat_risk_config")
public class AiChatRiskConfigEntity {

	@TableId(type = IdType.INPUT)
	private Long tenantId;

	private String configJson;

	private Integer version;

}
