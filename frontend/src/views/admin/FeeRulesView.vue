<template>
  <div>
    <div class="panel">
      <h2>收费规则</h2>
      <div class="row">
        <div class="field">
          <label>停车场</label>
          <select v-model="lotId" :disabled="submitting" aria-label="停车场" @change="changeLot">
            <option v-for="lot in lots" :key="lot.id" :value="lot.id">
              {{ lot.lotName }}（{{ lot.lotCode }}）{{ lot.status === 'ACTIVE' ? '' : ' · 已停用' }}
            </option>
          </select>
        </div>
        <button class="ghost" @click="loadAll" :disabled="!lotId || submitting">刷新</button>
      </div>
      <p class="muted" style="margin-bottom:0">
        历史规则不可改删，只能新建；新规则创建即激活，旧规则自动转历史并按原绑定继续计费。
      </p>
    </div>

    <div v-if="error" class="error">{{ error }}</div>
    <div v-if="success" class="success">{{ success }}</div>
    <p v-if="loading" role="status">正在读取规则…</p>
    <p v-else-if="!error && !lotId">暂无停车场。</p>
    <p v-else-if="!error && !activeRule">该停车场暂无生效规则。</p>

    <div class="panel" v-if="activeRule">
      <h3>当前生效规则</h3>
      <table>
        <thead>
          <tr><th>规则名称</th><th>免费时长</th><th>计费单位</th><th>单价</th><th>24小时封顶</th><th>生效时间</th></tr>
        </thead>
        <tbody>
          <tr>
            <td>{{ activeRule.ruleName }}</td>
            <td>{{ activeRule.freeMinutes }} 分钟</td>
            <td>{{ activeRule.billingUnitMinutes }} 分钟</td>
            <td>¥{{ activeRule.unitPrice }}</td>
            <td>¥{{ activeRule.maxFeePer24h }}</td>
            <td>{{ formatTime(activeRule.effectiveFrom) }}</td>
          </tr>
        </tbody>
      </table>
    </div>

    <div class="panel">
      <h3>新建规则（创建即激活）</h3>
      <div class="row">
        <div class="field">
          <label>规则名称</label>
          <input v-model="form.ruleName" placeholder="如：节假日规则" />
        </div>
        <div class="field">
          <label>免费时长（分钟）</label>
          <input v-model.number="form.freeMinutes" type="number" min="0" />
        </div>
        <div class="field">
          <label>计费单位（分钟）</label>
          <input v-model.number="form.billingUnitMinutes" type="number" min="1" />
        </div>
        <div class="field">
          <label>单价（元/单位）</label>
          <input v-model="form.unitPrice" placeholder="5.00" />
        </div>
        <div class="field">
          <label>24小时封顶（元）</label>
          <input v-model="form.maxFeePer24h" placeholder="50.00" />
        </div>
        <button class="primary" @click="submit" :disabled="submitting || !canCreate">{{ submitting ? '提交中…' : '创建并激活' }}</button>
      </div>
      <div class="form-error">{{ formError }}</div>
    </div>

    <div class="panel">
      <h3>规则历史</h3>
      <table>
        <thead>
          <tr><th>ID</th><th>规则名称</th><th>免费时长</th><th>计费单位</th><th>单价</th><th>24小时封顶</th><th>状态</th><th>创建时间</th></tr>
        </thead>
        <tbody>
          <tr v-for="rule in rules" :key="rule.id">
            <td class="mono">{{ rule.id }}</td>
            <td>{{ rule.ruleName }}</td>
            <td>{{ rule.freeMinutes }} 分钟</td>
            <td>{{ rule.billingUnitMinutes }} 分钟</td>
            <td>¥{{ rule.unitPrice }}</td>
            <td>¥{{ rule.maxFeePer24h }}</td>
            <td><span :class="['tag', rule.isActive ? 'active' : 'inactive']">{{ rule.isActive ? '生效中' : '历史' }}</span></td>
            <td>{{ formatTime(rule.createdAt) }}</td>
          </tr>
          <tr v-if="rules.length === 0">
            <td colspan="8" class="muted">暂无规则</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { listParkingLots } from '../../api/parkingLot'
import { listFeeRules, getActiveFeeRule, createFeeRule } from '../../api/feeRule'

const lots = ref([])
const lotId = ref('')
const rules = ref([])
const activeRule = ref(null)
const error = ref('')
const success = ref('')
const formError = ref('')
const submitting = ref(false)
const loading = ref(true)
const canCreate = computed(() => lots.value.some(lot => lot.id === lotId.value && lot.status === 'ACTIVE'))
let loadVersion = 0

const form = reactive({
  ruleName: '',
  freeMinutes: 30,
  billingUnitMinutes: 60,
  unitPrice: '5.00',
  maxFeePer24h: '50.00'
})

function formatTime(value) {
  return value ? new Date(value).toLocaleString('zh-CN') : '—'
}

async function loadLots() {
  try {
    lots.value = await listParkingLots()
    lotId.value = (lots.value.find(lot => lot.status === 'ACTIVE') || lots.value[0])?.id ?? ''
    await loadAll()
  } catch (e) {
    error.value = e.message || '场地加载失败'
    loading.value = false
  }
}

function changeLot() {
  success.value = ''
  formError.value = ''
  return loadAll()
}

async function loadAll() {
  const id = lotId.value
  const version = ++loadVersion
  error.value = ''
  rules.value = []
  activeRule.value = null
  loading.value = !!id
  if (!id) return
  try {
    const [history, active] = await Promise.all([
      listFeeRules(id),
      getActiveFeeRule(id).catch(e => {
        if (e.status === 404 && e.code === 4403) return null
        throw e
      })
    ])
    if (version !== loadVersion) return
    rules.value = history
    activeRule.value = active
  } catch (e) {
    if (version === loadVersion) error.value = e.message || '规则加载失败'
  } finally {
    if (version === loadVersion) loading.value = false
  }
}

async function submit() {
  if (submitting.value || !canCreate.value) return
  formError.value = ''
  error.value = ''
  success.value = ''
  const ruleName = form.ruleName.trim()
  if (!ruleName || [...ruleName].length > 50) {
    formError.value = '规则名称须为 1 至 50 个字符'
    return
  }
  if (!Number.isInteger(form.freeMinutes) || form.freeMinutes < 0 || form.freeMinutes > 2147483647) {
    formError.value = '免费时长必须为非负整数且在范围内'
    return
  }
  if (!Number.isInteger(form.billingUnitMinutes) || form.billingUnitMinutes < 1 || form.billingUnitMinutes > 2147483647) {
    formError.value = '计费单位必须为正整数且在范围内'
    return
  }
  const money = /^\d{1,8}(\.\d{1,2})?$/
  if (!money.test(form.unitPrice) || !money.test(form.maxFeePer24h)) {
    formError.value = '单价与封顶金额必须为非负数字，最多八位整数、两位小数'
    return
  }
  submitting.value = true
  try {
    await createFeeRule({ ...form, ruleName, lotId: lotId.value, unitPrice: Number(form.unitPrice), maxFeePer24h: Number(form.maxFeePer24h) })
    success.value = '新规则已创建并激活'
    form.ruleName = ''
    await loadAll()
  } catch (e) {
    formError.value = e.message || '创建失败'
  } finally {
    submitting.value = false
  }
}

onMounted(loadLots)
</script>

<style scoped>
.panel { margin-bottom: 1rem; padding: 1rem; background: white; border-radius: 8px; overflow-x: auto; }
.row { display: flex; flex-wrap: wrap; gap: .75rem; align-items: end; }
.field { display: grid; gap: .25rem; }
input, select, button { padding: .45rem; font: inherit; }
table { width: 100%; border-collapse: collapse; }
th, td { padding: .5rem; border-bottom: 1px solid #dde3eb; text-align: left; }
.error, .form-error { color: #a32929; } .success { color: #23733d; }
</style>
