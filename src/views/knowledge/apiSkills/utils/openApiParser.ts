import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
// ──────────────────────────────────────────────────────────────
// 类型定义
// ──────────────────────────────────────────────────────────────

export interface ApiParameter {
	name: string;
	in: 'query' | 'path' | 'header' | 'cookie';
	required: boolean;
	schema: any;
	description?: string;
}

export interface ApiEndpoint {
	method: string;
	path: string;
	summary: string;
	tag: string;
	parameters: ApiParameter[];
	requestBody?: any;
}

export interface TagGroup {
	tag: string;
	endpoints: ApiEndpoint[];
}

// ──────────────────────────────────────────────────────────────
// $ref 解析
// ──────────────────────────────────────────────────────────────

/**
 * 解析 $ref 引用，返回实际 schema 对象
 * 支持格式: "#/components/schemas/SomeModel"
 *
 * @param ref        $ref 字符串，例如 "#/components/schemas/SomeModel"
 * @param components 必须传入 openApiJson.components（而非完整的 openApiJson）。
 *                   例如：resolveRef(ref, openApiJson.components)
 *                   若传入完整 openApiJson 将导致路径解析错误。
 */
export function resolveRef(ref: string, components: any): any {
	if (!components) return null;
	if (!ref || !ref.startsWith('#/')) return null;
	const parts = ref.replace('#/', '').split('/');
	let current: any = { components };
	for (const part of parts) {
		current = current?.[part];
		if (!current) return null;
	}
	return current;
}

// ──────────────────────────────────────────────────────────────
// 示例值生成
// ���─────────────────────────────────────────────────────────────

/**
 * 根据 OpenAPI schema 生成示例值
 * @param schema      OpenAPI schema 对象
 * @param components  OpenAPI components（用于解析 $ref）
 * @param fieldName   字段名（用于 string 类型的示例值）
 * @param depth       递归深度（防止循环引用，超过 5 层返回 null）
 */
export function generateExampleValue(schema: any, components: any, fieldName = '', depth = 0): any {
	if (depth > 5 || !schema) return null;

	// 解析 $ref
	if (schema.$ref) {
		const resolved = resolveRef(schema.$ref, components);
		return generateExampleValue(resolved, components, fieldName, depth + 1);
	}

	// 有 example 字段直接使用
	if (schema.example !== undefined) return schema.example;

	// enum 取第一个值
	if (schema.enum?.length) return schema.enum[0];

	// allOf：合并所有子 schema 的 properties（支持 Spring Boot DTO 继承场景）
	if (schema.allOf?.length) {
		const merged: any = { properties: {} };
		for (const sub of schema.allOf) {
			const resolved = sub.$ref ? resolveRef(sub.$ref, components) : sub;
			Object.assign(merged.properties, resolved?.properties || {});
		}
		return generateExampleValue(merged, components, fieldName, depth + 1);
	}
	if (schema.oneOf?.length) return generateExampleValue(schema.oneOf[0], components, fieldName, depth + 1);
	if (schema.anyOf?.length) return generateExampleValue(schema.anyOf[0], components, fieldName, depth + 1);

	const type = schema.type;
	const format = schema.format;

	if (type === 'integer' || type === 'number') return 1;
	if (type === 'boolean') return true;

	if (type === 'string') {
		if (format === 'date') return '2026-01-01';
		if (format === 'date-time') return '2026-01-01T00:00:00Z';
		if (format === 'email') return 'test@example.com';
		if (format === 'uri') return 'https://example.com';
		if (format === 'password') return '123456';
		return fieldName || 'example';
	}

	if (type === 'array') {
		const itemExample = generateExampleValue(schema.items || {}, components, fieldName, depth + 1);
		return itemExample !== null ? [itemExample] : [];
	}

	if (type === 'object' || schema.properties) {
		const result: Record<string, any> = {};
		const props = schema.properties || {};
		for (const [key, propSchema] of Object.entries<any>(props)) {
			result[key] = generateExampleValue(propSchema, components, key, depth + 1);
		}
		return result;
	}

	return null;
}

// ──────────────────────────────────────────────────────────────
// 接口解析
// ──────────────────────────────────────────────────────────────

/**
 * 从 OpenAPI servers 字段中提取服务基础路径
 * 例如 "http://frame-gateway:9999/admin" → "/admin"
 * 用于拼接完整的接口路径，避免生成的 CURL 缺少服务前缀
 */
function extractServerBasePath(openApiJson: any): string {
	const serverUrl: string = openApiJson?.servers?.[0]?.url || '';
	if (!serverUrl) return '';
	try {
		const url = new URL(serverUrl);
		const pathname = url.pathname;
		return pathname === '/' ? '' : pathname.replace(/\/$/, '');
	} catch {
		// 处理相对路径（如直接写 "/admin"）
		if (serverUrl.startsWith('/')) return serverUrl.replace(/\/$/, '');
		return '';
	}
}

/**
 * 解析 OpenAPI JSON，返回按 tag 分组的接口列表
 * 接口路径会自动拼接 servers[0].url 中的路径前缀
 */
export function parseEndpoints(openApiJson: any): TagGroup[] {
	const paths = openApiJson?.paths || {};
	const components = openApiJson?.components || {};
	const basePath = extractServerBasePath(openApiJson);

	const tagMap: Map<string, ApiEndpoint[]> = new Map();

	for (const [path, pathItem] of Object.entries<any>(paths)) {
		const methods = ['get', 'post', 'put', 'delete', 'patch', 'head', 'options'];
		for (const method of methods) {
			const operation = pathItem?.[method];
			if (!operation) continue;

			const tag = operation.tags?.[0] || t('apiSkillsUi.defaultGroup');
			const endpoint: ApiEndpoint = {
				method,
				path: basePath + path, // 拼接服务路径前缀（如 /admin/user）
				summary: operation.summary || operation.operationId || path,
				tag,
				parameters: (operation.parameters || []).map((p: any) => {
					if (p.$ref) {
						const resolved = resolveRef(p.$ref, components);
						return resolved || p;
					}
					return p;
				}),
				requestBody: operation.requestBody,
			};

			if (!tagMap.has(tag)) tagMap.set(tag, []);
			tagMap.get(tag)!.push(endpoint);
		}
	}

	return Array.from(tagMap.entries()).map(([tag, endpoints]) => ({ tag, endpoints }));
}

/**
 * 从 requestBody 中提取 JSON schema
 */
export function extractRequestBodySchema(requestBody: any): any {
	if (!requestBody) return null;
	return requestBody?.content?.['application/json']?.schema || requestBody?.content?.['application/x-www-form-urlencoded']?.schema || null;
}

// ──────────────────────────────────────────────────────────────
// 参数扁平化
// ──────────────────────────────────────────────────────────────

/**
 * 扁平化参数接口
 */
export interface FlatParameter {
	key: string; // 如 "query.current" 或 "body.user.name"
	name: string; // 原始参数名
	type: string; // 数据类型
	required: boolean; // 是否必填
	description: string; // 原始描述
}

/**
 * 扁平化接口参数
 * 将 path/query/header 参数和嵌套的 requestBody 展开为一维列表
 *
 * @param endpoint   接口定义
 * @param components OpenAPI components（用于解析 $ref）
 * @returns 扁平化的参数列表
 */
export function flattenParameters(endpoint: ApiEndpoint, components: any): FlatParameter[] {
	const result: FlatParameter[] = [];

	// 1. 处理 path/query/header 参数
	for (const param of endpoint.parameters || []) {
		result.push({
			key: `${param.in}.${param.name}`,
			name: param.name,
			type: param.schema?.type || 'string',
			required: param.required || false,
			description: param.description || '',
		});
	}

	// 2. 处理 requestBody
	const bodySchema = extractRequestBodySchema(endpoint.requestBody);
	if (bodySchema) {
		// 处理顶层是数组的情况
		if (bodySchema.type === 'array' && bodySchema.items) {
			const itemSchema = bodySchema.items;
			// 如果数组元素是对象，展开为 body[0].field 格式
			if (itemSchema.type === 'object' || itemSchema.properties || itemSchema.$ref) {
				const bodyParams = flattenSchema(itemSchema, components, 'body[0]', 0);
				result.push(...bodyParams);
			} else {
				// 数组元素是基本类型
				result.push({
					key: 'body',
					name: 'body',
					type: `array<${itemSchema.type || 'string'}>`,
					required: true,
					description: bodySchema.description || t('apiSkillsUi.requestBodyArray'),
				});
			}
		} else {
			// 对象类型的 body
			const bodyParams = flattenSchema(bodySchema, components, 'body', 0);
			result.push(...bodyParams);
		}
	}

	return result;
}

/**
 * 递归扁平化 schema
 *
 * @param schema     OpenAPI schema
 * @param components OpenAPI components
 * @param prefix     前缀（如 "body" 或 "body.user"）
 * @param depth      递归深度（防止循环引用，限制 5 层）
 * @returns 扁平化的参数列表
 */
function flattenSchema(schema: any, components: any, prefix: string, depth: number): FlatParameter[] {
	const result: FlatParameter[] = [];

	// 防止循环引用
	if (depth > 5 || !schema) return result;

	// 解析 $ref
	if (schema.$ref) {
		const resolved = resolveRef(schema.$ref, components);
		return flattenSchema(resolved, components, prefix, depth + 1);
	}

	// 处理 allOf（合并多个 schema）
	if (schema.allOf?.length) {
		for (const sub of schema.allOf) {
			const resolved = sub.$ref ? resolveRef(sub.$ref, components) : sub;
			result.push(...flattenSchema(resolved, components, prefix, depth + 1));
		}
		return result;
	}

	// 处理 oneOf/anyOf（取第一个）
	if (schema.oneOf?.length) {
		return flattenSchema(schema.oneOf[0], components, prefix, depth + 1);
	}
	if (schema.anyOf?.length) {
		return flattenSchema(schema.anyOf[0], components, prefix, depth + 1);
	}

	const type = schema.type;
	const properties = schema.properties || {};
	const required = schema.required || [];

	// 如果是对象，递归展开属性
	if (type === 'object' || Object.keys(properties).length > 0) {
		for (const [key, propSchema] of Object.entries<any>(properties)) {
			const propType = propSchema.type || 'string';
			const propDescription = propSchema.description || '';
			const isRequired = required.includes(key);

			// 如果属性是对象，递归展开
			if (propType === 'object' || propSchema.properties) {
				result.push(...flattenSchema(propSchema, components, `${prefix}.${key}`, depth + 1));
			}
			// 如果属性是数组，展开数组元素
			else if (propType === 'array' && propSchema.items) {
				const itemSchema = propSchema.items;
				// 数组元素如果是对象，展开为 array[0].field 格式
				if (itemSchema.type === 'object' || itemSchema.properties || itemSchema.$ref) {
					result.push(...flattenSchema(itemSchema, components, `${prefix}.${key}[0]`, depth + 1));
				} else {
					// 数组元素是基本类型
					result.push({
						key: `${prefix}.${key}`,
						name: key,
						type: `array<${itemSchema.type || 'string'}>`,
						required: isRequired,
						description: propDescription,
					});
				}
			}
			// 基本类型
			else {
				result.push({
					key: `${prefix}.${key}`,
					name: key,
					type: propType,
					required: isRequired,
					description: propDescription,
				});
			}
		}
	}

	return result;
}
