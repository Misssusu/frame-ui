import type { ApiEndpoint } from './openApiParser';
import { Session } from '/@/utils/storage';

const FIXED_API_TOKEN = 'PIGX_APIKEY';

/**
 * 生成 CURL 命令字符串
 *
 * @param endpoint     当前选中的接口定义
 * @param baseUrl      基础 URL，如 "http://localhost:9999"
 * @param pathParams   path 参数映射，如 { id: "1" }
 * @param queryParams  query 参数映射，如 { current: "1", size: "10" }
 * @param bodyJson     request body 的 JSON 字符串（仅 POST/PUT/PATCH 有效）
 */
export function generateCurl(
  endpoint: ApiEndpoint,
  baseUrl: string,
  pathParams: Record<string, string>,
  queryParams: Record<string, string>,
  bodyJson: string,
): string {
  const method = endpoint.method.toUpperCase();

  // 1. 替换 path 参数
  let path = endpoint.path;
  for (const [key, value] of Object.entries(pathParams)) {
    path = path.replace(new RegExp(`\\{${key}\\}`, 'g'), encodeURIComponent(value));
  }
  // 2. 拼接 query 参数
  const queryEntries = Object.entries(queryParams).filter(([, v]) => v != null && v !== '');
  const queryString = queryEntries
    .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(v)}`)
    .join('&');
  const fullUrl = `${baseUrl}/api${path}${queryString ? '?' + queryString : ''}`;

  // 3. 构建 headers
  const headers: string[] = [];

  // 添加 Authorization header（固定使用 PIGX_APIKEY，不暴露真实 token）
  headers.push(`  -H 'Authorization: Bearer ${FIXED_API_TOKEN}'`);

  // 添加 TENANT-ID header
  const tenantId = Session.getTenant();
  if (tenantId) {
    headers.push(`  -H 'TENANT-ID: ${tenantId}'`);
  }

  // 4. 判断是否有请求体
  const hasBody = ['POST', 'PUT', 'PATCH', 'DELETE'].includes(method) && bodyJson.trim().length > 0;

  if (hasBody) {
    headers.push(`  -H 'Content-Type: application/json'`);
  }

  // 5. 拼接最终 CURL
  const parts = [`curl -X ${method} \\`, `  '${fullUrl}' \\`];
  for (let i = 0; i < headers.length; i++) {
    const isLast = i === headers.length - 1 && !hasBody;
    parts.push(headers[i] + (isLast ? '' : ' \\'));
  }
  if (hasBody) {
    let compactJson = bodyJson;
    try {
      compactJson = JSON.stringify(JSON.parse(bodyJson));
    } catch {
      compactJson = bodyJson;
    }
    parts.push(`  -d '${compactJson}'`);
  }

  return parts.join('\n');
}
