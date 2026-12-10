export const gatewayIpRuleCount = (value?: string | null) =>
	value
		? value
				.split(/[,\r\n]+/)
				.map((rule) => rule.trim())
				.filter(Boolean).length
		: 0;
