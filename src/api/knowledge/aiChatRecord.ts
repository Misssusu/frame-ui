import request from "/@/utils/request"

export function fetchList(query?: Object) {
  return request({
    url: '/knowledge/aiChatRecord/page',
    method: 'get',
    params: query
  })
}

export function fetchRecentConversationRecords(query?: Object) {
  return request({
    url: '/knowledge/aiChatRecord/conversation/recent',
    method: 'get',
    params: query
  })
}

export function fetchConversationRecords(conversationId: string) {
  return request({
    url: `/knowledge/aiChatRecord/conversation/${encodeURIComponent(conversationId)}`,
    method: 'get'
  })
}

export function deleteConversationRecords(conversationId: string) {
  return request({
    url: `/knowledge/aiChatRecord/conversation/${encodeURIComponent(conversationId)}`,
    method: 'delete'
  })
}

export function delObjs(ids?: Object) {
  return request({
    url: '/knowledge/aiChatRecord',
    method: 'delete',
    data: ids
  })
}

export function putObj(obj?: Object) {
  return request({
    url: '/knowledge/aiChatRecord',
    method: 'put',
    data: obj
  })
}
