export const cronPresets = [
	{ expression: '0 * * * * ?', zh: '每分钟', en: 'Every minute' },
	{ expression: '0 0 * * * ?', zh: '每小时', en: 'Every hour' },
	{ expression: '0 0 0 * * ?', zh: '每天零点', en: 'Every day at midnight' },
	{ expression: '0 0 0 1 * ?', zh: '每月一号零点', en: 'First day of each month at midnight' },
	{ expression: '0 0 0 L * ?', zh: '每月最后一天零点', en: 'Last day of each month at midnight' },
	{ expression: '0 0 0 ? * 0', zh: '每周星期日零点', en: 'Every Sunday at midnight' },
];

/** @param {string} expression @param {string} locale */
export function formatCron(expression, locale) {
	const preset = cronPresets.find((item) => item.expression === expression?.trim().replace(/\s+/g, ' '));
	return preset ? (locale === 'en' ? preset.en : preset.zh) : expression;
}
