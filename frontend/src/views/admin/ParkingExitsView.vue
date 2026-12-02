<script setup>
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { abnormalExit, confirmExit, findActiveExit, quoteExit } from '../../api/exit'

const query = ref('')
const active = ref(null)
const quote = ref(null)
const loading = ref(false)
const quoting = ref(false)
const result = ref(null)

const paymentMethod = ref('CASH')
const amountPaid = ref(null)
const remark = ref('')

function formatTime(value) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : ''
}

function formatMoney(value) {
  return value == null ? '-' : `¥${Number(value).toFixed(2)}`
}

function reset() {
  active.value = null
  quote.value = null
  result.value = null
  paymentMethod.value = 'CASH'
  amountPaid.value = null
  remark.value = ''
}

async function search() {
  const value = (query.value || '').trim()
  if (!value) {
    ElMessage.warning('请输入车牌或记录编号')
    return
  }
  loading.value = true
  reset()
  try {
    // 纯数字/以 R 开头按记录编号查，其余按车牌查；两者后端恰填一个
    const isRecordNo = /^R/i.test(value)
    active.value = await findActiveExit(
      isRecordNo ? { recordNo: value } : { licensePlate: value },
    )
    await refreshQuote()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function refreshQuote() {
  if (!active.value?.id) return
  quoting.value = true
  try {
    quote.value = await quoteExit(active.value.id)
    amountPaid.value = quote.value.amountDue
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    quoting.value = false
  }
}

async function submitExit() {
  if (!active.value?.id || !quote.value) return
  if (paymentMethod.value !== 'FREE_RELEASE' && (amountPaid.value == null || amountPaid.value < 0)) {
    ElMessage.warning('请输入实收金额')
    return
  }
  if (paymentMethod.value === 'FREE_RELEASE' && !(remark.value || '').trim()) {
    ElMessage.warning('免费放行必须填写原因')
    return
  }
  try {
    await ElMessageBox.confirm(
      `应收 ${formatMoney(quote.value.amountDue)}，确认离场并收款？预览仅供参考，确认时按服务器当时时间重新计算。`,
      '确认离场',
      { type: 'warning', confirmButtonText: '确认离场', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  loading.value = true
  try {
    result.value = await confirmExit(active.value.id, {
      paymentMethod: paymentMethod.value,
      amountPaid: paymentMethod.value === 'FREE_RELEASE' ? 0 : Number(amountPaid.value),
      remark: (remark.value || '').trim() || null,
    })
    ElMessage.success(paymentMethod.value === 'FREE_RELEASE' ? '免费放行完成' : '离场收款成功')
    await search()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function submitAbnormal() {
  if (!active.value?.id) return
  let reason
  try {
    reason = (await ElMessageBox.prompt(
      '异常离场不会生成支付记录、不计收入。请填写处置原因：',
      '异常离场二次确认',
      {
        confirmButtonText: '确认异常离场',
        cancelButtonText: '取消',
        inputPattern: /\S/,
        inputErrorMessage: '原因必填',
      },
    )).value
  } catch {
    return
  }
  loading.value = true
  try {
    result.value = await abnormalExit(active.value.id, reason)
    ElMessage.success('异常离场完成，车位已释放')
    await search()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="page">
    <header class="page-header">
      <div>
        <h2>车辆离场</h2>
        <p class="subtitle">
          按车牌或记录编号查询在场车辆，预览费用后确认收款；免费放行需填写原因，异常离场不生成支付记录。
        </p>
      </div>
    </header>

    <el-card shadow="never" class="query-card">
      <el-form inline @submit.prevent="search">
        <el-form-item label="车牌 / 记录编号">
          <el-input
            v-model="query"
            placeholder="例如 京A12345 或 R1234..."
            clearable
            style="width: 260px"
            @keyup.enter="search"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="search">查询在场</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card v-if="active" shadow="never" class="detail-card">
      <template #header>
        <div class="result-header">
          <span>在场记录 · {{ active.recordNo }}</span>
          <el-tag type="warning">{{ active.status }}</el-tag>
        </div>
      </template>
      <el-descriptions :column="3" border>
        <el-descriptions-item label="车牌">{{ active.licensePlate }}</el-descriptions-item>
        <el-descriptions-item label="区域 / 车位">{{ active.areaCode }} / {{ active.spaceCode }}</el-descriptions-item>
        <el-descriptions-item label="入场时间">{{ formatTime(active.entryTime) }}</el-descriptions-item>
      </el-descriptions>

      <div class="quote-box">
        <div>
          <span class="label">计费时长</span>
          <strong>{{ quote ? quote.durationMinutes + ' 分钟' : '-' }}</strong>
        </div>
        <div>
          <span class="label">应收金额</span>
          <strong class="amount">{{ formatMoney(quote?.amountDue) }}</strong>
        </div>
        <el-button size="small" :loading="quoting" @click="refreshQuote">刷新费用</el-button>
        <span class="hint">确认时按服务器当时时间重新计算，预览金额不作为最终收款依据。</span>
      </div>

      <el-form label-width="96px" class="pay-form" @submit.prevent="submitExit">
        <el-form-item label="支付方式">
          <el-select v-model="paymentMethod" style="width: 180px">
            <el-option label="现金 CASH" value="CASH" />
            <el-option label="电子支付 ELECTRONIC" value="ELECTRONIC" />
            <el-option label="免费放行 FREE_RELEASE" value="FREE_RELEASE" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="paymentMethod !== 'FREE_RELEASE'" label="实收金额">
          <el-input-number v-model="amountPaid" :min="0" :precision="2" :step="1" />
        </el-form-item>
        <el-form-item :label="paymentMethod === 'FREE_RELEASE' ? '减免原因' : '备注'">
          <el-input v-model="remark" maxlength="500" placeholder="免费放行必填" style="width: 320px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" :disabled="!quote" @click="submitExit">确认离场</el-button>
          <el-button type="danger" plain :loading="loading" @click="submitAbnormal">异常离场</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card v-if="result" shadow="never" class="result-card">
      <template #header>
        <div class="result-header">
          <span>离场完成 · {{ result.status }}</span>
          <el-tag :type="result.status === 'ABNORMAL' ? 'danger' : 'success'">{{ result.status }}</el-tag>
        </div>
      </template>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="记录 ID">{{ result.recordId }}</el-descriptions-item>
        <el-descriptions-item label="支付单号">{{ result.paymentNo || '无（异常离场）' }}</el-descriptions-item>
        <el-descriptions-item label="离场时间">{{ formatTime(result.exitTime) }}</el-descriptions-item>
        <el-descriptions-item label="计费时长">{{ result.durationMinutes }} 分钟</el-descriptions-item>
        <el-descriptions-item label="应收">{{ formatMoney(result.amountDue) }}</el-descriptions-item>
        <el-descriptions-item label="实收">{{ result.amountPaid == null ? '-' : formatMoney(result.amountPaid) }}</el-descriptions-item>
        <el-descriptions-item label="车位状态">{{ result.spaceStatus }}</el-descriptions-item>
      </el-descriptions>
    </el-card>
  </div>
</template>

<style scoped>
.page-header { display: flex; align-items: center; justify-content: space-between; }
.subtitle { color: #606266; margin: 4px 0 0; }
.card { margin-bottom: 16px; }
.query-card, .detail-card, .result-card { margin-bottom: 16px; }
.result-header { display: flex; align-items: center; gap: 12px; font-weight: 600; }
.quote-box {
  display: flex; align-items: center; gap: 32px; flex-wrap: wrap;
  padding: 16px; margin: 16px 0; background: #f5f7fa; border-radius: 6px;
}
.quote-box .label { color: #606266; margin-right: 8px; }
.quote-box .amount { color: #d03050; font-size: 20px; }
.hint { color: #909399; font-size: 12px; }
.pay-form { max-width: 620px; }
</style>
