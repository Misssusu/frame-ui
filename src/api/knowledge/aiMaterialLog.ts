import request from "/@/utils/request"

export function fetchList(query?: Object) {
  return request({
    url: '/knowledge/aiMaterialLog/page',
    method: 'get',
    params: query
  })
}

export function delObjs(ids?: Object) {
  return request({
    url: '/knowledge/aiMaterialLog',
    method: 'delete',
    data: ids
  })
}

