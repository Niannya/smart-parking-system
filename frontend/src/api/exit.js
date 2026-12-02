import http from './http'

/** 按车牌或记录编号查在场记录（二者恰填一个），无则 4501 */
export function findActiveExit({ licensePlate, recordNo }) {
  return http.get('/api/parking-exits/active', { params: { licensePlate, recordNo } })
}

/** 费用预览：只供显示，确认时按服务器当时 exitTime 重新计算 */
export function quoteExit(recordId) {
  return http.get(`/api/parking-exits/${recordId}/quote`)
}

/** 正常离场 + 模拟确认收款：data = { paymentMethod, amountPaid, remark } */
export function confirmExit(recordId, data) {
  return http.post(`/api/parking-exits/${recordId}`, data)
}

/** 异常离场：原因必填，不生成支付记录，页面需二次确认 */
export function abnormalExit(recordId, reason) {
  return http.post(`/api/parking-exits/${recordId}/abnormal`, { reason })
}
