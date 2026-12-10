import { validatenull } from './validate';

/**
 * 格式化工具类
 */
export default class Formatter {
	/**
	 * 格式化JSON代码
	 * @param str - 需要格式化的JSON字符串
	 * @returns 格式化后的HTML字符串
	 */
	static prettyCode(str: string): string {
		try {
			// 为空则返回空
			if (validatenull(str)) {
				return '';
			}
			// 解析并格式化JSON字符串
			str = JSON.stringify(JSON.parse(str), null, 2);

			// 使用HTML实体进行替换（不改变&符号）
			str = str.replace(/</g, '&lt;').replace(/>/g, '&gt;');

			return str;
		} catch (e) {
			return str;
		}
	}
}
