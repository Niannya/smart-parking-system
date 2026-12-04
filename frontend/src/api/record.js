import http from './http'

export function listRecords(params) {
  return http.get('/api/parking-records', { params })
}

export function getRecord(id) {
  return http.get(`/api/parking-records/${encodeURIComponent(id)}`)
}
