import http from './http'

// 车主身份由会话确定，客户端不传 ownerId。
export function listOwnRecords(status) {
  return http.get('/api/owner/parking-records', { params: status ? { status } : {} })
}

export function getOwnRecord(id) {
  return http.get(`/api/owner/parking-records/${encodeURIComponent(id)}`)
}
