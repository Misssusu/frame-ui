import request from "/@/utils/request"

export enum SliceField {
  Question = 'question',
  Answer = 'answer',
}

export interface SliceItem {
  sliceId?: string | number;
  answerText?: string;
  content?: string;
  name?: string;
  sliceStatus?: string;
  hitCount?: number;
  charCount?: number;
  [key: string]: unknown;
}

export interface AiSliceRecallResult {
  sliceId: string | number;
  documentId?: string | number;
  documentName?: string;
  score: string;
  content: string;
  metadata?: string;
}

export function fetchList(query?: Object) {
  return request({
    url: '/knowledge/aiSlice/page',
    method: 'get',
    params: query
  })
}

export function fetchRecall(query?: Object) {
  return request({
    url: '/knowledge/aiSlice/recall',
    method: 'get',
    params: query
  })
}

export function addObj(obj?: Object) {
  return request({
    url: '/knowledge/aiSlice',
    method: 'post',
    data: obj
  })
}

export function getObj(id?: string) {
  return request({
    url: '/knowledge/aiSlice/' + id,
    method: 'get'
  })
}

export function delObjs(ids?: Object) {
  return request({
    url: '/knowledge/aiSlice',
    method: 'delete',
    data: ids
  })
}

export function putObj(obj?: Object) {
  return request({
    url: '/knowledge/aiSlice',
    method: 'put',
    data: obj
  })
}

/**
 * 保存手动问答
 * @param obj 手动问答数据
 */
export function saveManualQa(obj: {
  datasetId: string | number;
  question: string;
  answer: string;
  similarQuestions?: string[];
  images?: string[];
}) {
  return request({
    url: '/knowledge/aiSlice/manual-qa',
    method: 'post',
    data: obj
  })
}

/**
 * AI生成相似问法
 * @param params 生成参数
 */
export function generateSimilar(params: {
  datasetId: string | number;
  question: string;
  answer?: string;
  count?: number;
}) {
  return request({
    url: '/knowledge/aiSlice/generate-similar',
    method: 'get',
    params: params
  })
}

/**
 * 获取手动问答详情
 * @param documentId 文档ID
 */
export function getManualQaDetail(documentId: string | number) {
  return request({
    url: `/knowledge/aiSlice/manual-qa/${documentId}`,
    method: 'get'
  })
}

/**
 * 更新手动问答
 * @param obj 更新数据
 */
export function updateManualQa(obj: {
  documentId: string | number;
  question: string;
  answer: string;
  similarQuestions?: string[];
  images?: string[];
}) {
  return request({
    url: '/knowledge/aiSlice/manual-qa',
    method: 'put',
    data: obj
  })
}
