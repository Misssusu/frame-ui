import request from '/@/utils/request';

/**
 * 批量查询接口描述
 * @param requests 格式：[{ method: "GET", path: "/admin/user/page" }]
 */
export function batchGetApiDescriptions(requests: Array<{ method: string; path: string }>) {
  return request({
    url: '/aigc/api-skills/batch',
    method: 'post',
    data: requests,
  });
}

/**
 * 保存或更新接口描述
 */
export function saveOrUpdateApiDescription(data: {
  method: string;
  path: string;
  apiSummary?: string;
  paramDescriptions?: string; // 后端接收 JSON 字符串
}) {
  return request({
    url: '/knowledge/api-skills',
    method: 'put',
    data,
  });
}

/**
 * 生成 Skills Markdown（后端渲染 FreeMarker 模板）
 *
 * @param data 前端已预处理的接口列表（含 CURL 和参数）
 */
export function generateSkillsMarkdown(data: {
  endpoints: Array<{
    method: string;
    path: string;
    summary: string;
    curl: string;
    params: Array<{
      key: string;
      name: string;
      type: string;
      required: boolean;
      description: string;
    }>;
  }>;
}) {
  return request({
    url: '/knowledge/api-skills/generate-skills',
    method: 'post',
    data,
  });
}

/**
 * 获取当前用户可查看的接口文档服务
 */
export function fetchApiSkillServices() {
  return request({
    url: '/knowledge/api-skills/services',
    method: 'get',
  });
}

/**
 * 获取指定服务的 OpenAPI JSON
 * @param serviceId 后端返回的服务标识，单体模式使用 local
 */
export function fetchApiSkillSchema(serviceId: string) {
  return request({
    url: '/knowledge/api-skills/schema',
    method: 'get',
    params: { serviceId },
  });
}
