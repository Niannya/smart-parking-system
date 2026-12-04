<script setup>
import { onMounted, reactive, ref } from 'vue'
import { listRecords, getRecord } from '../../api/record'
import { listOwnRecords, getOwnRecord } from '../../api/ownerRecord'
import { listParkingLots } from '../../api/parkingLot'

const props = defineProps({ owner: Boolean })
const filters = reactive({ lotId: '', licensePlate: '', status: '', spaceId: '', from: '', to: '' })
const statuses = { PARKING: '在场', COMPLETED: '已完成', ABNORMAL: '异常离场' }
const payments = { UNPAID: '未支付', PAID: '已收款', WAIVED: '免费放行', ABNORMAL: '异常离场' }
const methods = { CASH: '现金', ELECTRONIC: '电子支付', FREE_RELEASE: '免费放行' }
const lots = ref([])
const records = ref([])
const detail = ref(null)
const error = ref('')
const lotError = ref('')
const loading = ref(false)
let listVersion = 0
let detailVersion = 0

const time = value => value ? new Date(value).toLocaleString('zh-CN', { timeZone: 'Asia/Shanghai', hour12: false }) : '—'
const money = value => value == null ? '—' : '¥' + Number(value).toFixed(2)
const due = row => row.estimatedAmountDue ?? row.payment?.amountDue

function adminParams() {
  const params = {}
  if (filters.lotId) params.lotId = filters.lotId
  if (filters.status) params.status = filters.status
  const plate = filters.licensePlate.trim()
  if (plate) params.licensePlate = plate
  const id = filters.spaceId.trim()
  if (id) {
    if (!/^[1-9]\d*$/.test(id)) throw new Error('车位 ID 须为正整数')
    params.spaceId = id
  }
  if (!!filters.from !== !!filters.to) throw new Error('请同时填写起止时间')
  if (filters.from) {
    const from = new Date(filters.from + '+08:00')
    const to = new Date(filters.to + '+08:00')
    if (!(from < to)) throw new Error('起始时间必须早于结束时间')
    params.from = from.toISOString()
    params.to = to.toISOString()
  }
  return params
}

async function search() {
  const version = ++listVersion
  ++detailVersion
  loading.value = true
  error.value = ''
  detail.value = null
  records.value = []
  try {
    const rows = props.owner ? await listOwnRecords(filters.status) : await listRecords(adminParams())
    if (version === listVersion) records.value = rows
  } catch (e) {
    if (version === listVersion) error.value = e.message || '查询失败'
  } finally {
    if (version === listVersion) loading.value = false
  }
}

async function showDetail(id) {
  const version = ++detailVersion
  error.value = ''
  detail.value = null
  try {
    const row = props.owner ? await getOwnRecord(id) : await getRecord(id)
    if (version === detailVersion) detail.value = row
  } catch (e) {
    if (version === detailVersion) error.value = e.message || '详情加载失败'
  }
}

onMounted(() => {
  if (!props.owner) {
    listParkingLots().then(rows => { lots.value = rows })
      .catch(e => { lotError.value = e.message || '停车场选项加载失败' })
  }
  search()
})
</script>

<template>
  <section>
    <h2>{{ owner ? '我的停车记录' : '停车记录' }}</h2>
    <p>{{ owner ? '仅显示入场时已关联本人车辆的记录；车辆停用后仍可查看历史记录。' : '按入场时间倒序查询；时间筛选使用北京时间，包含起始时刻，不含结束时刻。' }}</p>
    <el-form inline @submit.prevent="search">
      <el-form-item v-if="!owner" label="停车场">
        <el-select v-model="filters.lotId" clearable placeholder="全部" style="width: 180px">
          <el-option v-for="lot in lots" :key="lot.id" :label="lot.lotName + '（' + lot.lotCode + '）'" :value="lot.id" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="!owner" label="车牌"><el-input v-model="filters.licensePlate" clearable /></el-form-item>
      <el-form-item v-if="!owner" label="车位 ID"><el-input v-model="filters.spaceId" clearable /></el-form-item>
      <el-form-item label="状态">
        <el-select v-model="filters.status" clearable placeholder="全部" style="width: 120px">
          <el-option v-for="(label, key) in statuses" :key="key" :label="label" :value="key" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="!owner" label="入场起始"><input v-model="filters.from" aria-label="入场起始" type="datetime-local"></el-form-item>
      <el-form-item v-if="!owner" label="入场结束"><input v-model="filters.to" aria-label="入场结束" type="datetime-local"></el-form-item>
      <el-form-item><el-button type="primary" native-type="submit" :loading="loading">查询</el-button></el-form-item>
    </el-form>
    <el-alert v-if="lotError" :title="lotError" type="warning" :closable="false" />
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-table :data="records" v-loading="loading" empty-text="暂无停车记录" row-key="id">
      <el-table-column prop="recordNo" label="记录编号" min-width="190" />
      <el-table-column prop="licensePlate" label="车牌" min-width="105" />
      <el-table-column prop="lotName" label="停车场" min-width="120" />
      <el-table-column label="车位"><template #default="{ row }">{{ row.areaCode }}/{{ row.spaceCode }}</template></el-table-column>
      <el-table-column label="入场时间" min-width="165"><template #default="{ row }">{{ time(row.entryTime) }}</template></el-table-column>
      <el-table-column label="离场时间" min-width="165"><template #default="{ row }">{{ time(row.exitTime) }}</template></el-table-column>
      <el-table-column prop="durationMinutes" label="时长(分)" />
      <el-table-column label="状态"><template #default="{ row }">{{ statuses[row.status] }}</template></el-table-column>
      <el-table-column label="收款"><template #default="{ row }">{{ payments[row.paymentStatus] || '—' }}</template></el-table-column>
      <el-table-column label="预估/应收" min-width="100"><template #default="{ row }">{{ money(due(row)) }}</template></el-table-column>
      <el-table-column label="操作" fixed="right"><template #default="{ row }"><el-button link type="primary" @click="showDetail(row.id)">详情</el-button></template></el-table-column>
    </el-table>
    <el-descriptions v-if="detail" title="记录详情" border :column="2" class="detail">
      <el-descriptions-item label="记录编号">{{ detail.recordNo }}</el-descriptions-item>
      <el-descriptions-item label="车牌">{{ detail.licensePlate }}</el-descriptions-item>
      <el-descriptions-item label="停车场 / 车位">{{ detail.lotName }} · {{ detail.areaCode }}/{{ detail.spaceCode }}</el-descriptions-item>
      <el-descriptions-item label="状态">{{ statuses[detail.status] }}</el-descriptions-item>
      <el-descriptions-item label="入场时间">{{ time(detail.entryTime) }}</el-descriptions-item>
      <el-descriptions-item label="离场时间">{{ time(detail.exitTime) }}</el-descriptions-item>
      <el-descriptions-item label="停车时长">{{ detail.durationMinutes }} 分钟</el-descriptions-item>
      <el-descriptions-item :label="detail.status === 'PARKING' ? '预估金额' : '应收金额'">{{ money(due(detail)) }}</el-descriptions-item>
      <el-descriptions-item label="支付状态">{{ payments[detail.paymentStatus] || '—' }}</el-descriptions-item>
      <template v-if="detail.payment">
        <el-descriptions-item label="支付编号">{{ detail.payment.paymentNo }}</el-descriptions-item>
        <el-descriptions-item label="实收金额">{{ money(detail.payment.amountPaid) }}</el-descriptions-item>
        <el-descriptions-item label="支付方式">{{ methods[detail.payment.paymentMethod] }}</el-descriptions-item>
        <el-descriptions-item label="支付时间">{{ time(detail.payment.paymentTime) }}</el-descriptions-item>
      </template>
      <el-descriptions-item v-if="detail.abnormalReason" label="异常原因">{{ detail.abnormalReason }}</el-descriptions-item>
    </el-descriptions>
  </section>
</template>

<style scoped>
.detail { margin-top: 1.5rem; }
.el-alert { margin-bottom: .75rem; }
</style>
