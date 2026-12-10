<template>
  <div class="page verify">
    <PageHeader title="链上核验" subtitle="输入单号，重新计算摘要并与链上存证逐位比对">
      <StatusTag label="只读操作，不产生任何链上交易" tone="gray" size="small" />
    </PageHeader>

    <section class="card card-pad search-card">
      <div class="search-row">
        <el-select v-model="recordType" class="type-select" size="large">
          <el-option label="捐赠记录" value="DONATION" />
          <el-option label="支出记录" value="EXPENSE" />
          <el-option label="冲销记录" value="REVERSAL" />
          <el-option label="项目存证" value="PROJECT" />
        </el-select>
        <el-input
          v-model="bizNo"
          size="large"
          class="no-input"
          placeholder="例如 DNT20261121000001"
          clearable
          @keyup.enter="doVerify"
        >
          <template #prefix>
            <el-icon><Tickets /></el-icon>
          </template>
        </el-input>
        <el-button type="primary" size="large" :loading="loading" @click="doVerify">开始核验</el-button>
      </div>
      <p class="hint">
        可核验演示单号：<button class="link-btn mono" type="button" @click="fill('DNT20261121000001')">DNT20261121000001</button>
        <span class="sep">·</span>
        <button class="link-btn mono" type="button" @click="fill('EXP20261126000001')">EXP20261126000001</button>
      </p>
    </section>

    <!-- 结果卡：彩色只出现在顶部色条与图标上，大面积保持白底（规范 §6.1） -->
    <section v-if="result" class="card result-card">
      <div class="tone-bar" :style="{ background: toneColor(resultTone) }" />

      <div class="result-head">
        <div class="r-icon" :style="{ background: toneSoft, color: toneColor(resultTone) }">
          <el-icon :size="20"><component :is="resultIcon" /></el-icon>
        </div>
        <div class="r-text">
          <h2 class="r-title" :style="{ color: toneTextColor(resultTone) }">{{ resultMeta.label }}</h2>
          <!-- 优先用后端返回的 message：同为 OFFCHAIN_MISSING，
               「单号输错」和「记录被删」的原因不同，固定文案会误导 -->
          <p class="r-desc">{{ result.message || resultMeta.desc }}</p>
        </div>
        <StatusTag :code="result.result" size="small" />
      </div>

      <div class="detail-grid">
        <div class="d-item">
          <span class="d-label">记录类型</span>
          <span class="d-value">{{ typeText(result.recordType) }}</span>
        </div>
        <div class="d-item">
          <span class="d-label">业务单号</span>
          <span class="d-value mono">{{ result.bizNo }}</span>
        </div>
        <div class="d-item">
          <span class="d-label">链下重算摘要</span>
          <span class="d-value mono truncate" :title="result.offChainDigest">{{ result.offChainDigest || '—' }}</span>
        </div>
        <div class="d-item">
          <span class="d-label">链上存证摘要</span>
          <span class="d-value mono truncate" :title="result.onChainDigest">{{ result.onChainDigest || '—' }}</span>
        </div>
        <div class="d-item">
          <span class="d-label">链上记录时间</span>
          <span class="d-value num">{{ formatDateTime(result.onChainRecordedAt) }}</span>
        </div>
        <div class="d-item">
          <span class="d-label">本次核验时间</span>
          <span class="d-value num">{{ formatDateTime(result.checkedAt) }}</span>
        </div>
      </div>

      <!-- 不一致时给出逐字段差异，而不是只说"变了" -->
      <div v-if="result.fieldDiffs?.length" class="diffs">
        <h3 class="diffs-title">字段差异</h3>
        <div class="dtable">
          <div class="dtr dth">
            <span>字段</span>
            <span>数据库当前值</span>
            <span>链上存证值</span>
          </div>
          <div v-for="d in result.fieldDiffs" :key="d.field" class="dtr">
            <span class="dfield">{{ d.label || d.field }}</span>
            <span class="dval is-bad">{{ d.offChain }}</span>
            <span class="dval">{{ d.onChain }}</span>
          </div>
        </div>
        <p class="diff-note">
          摘要不一致说明数据库中的记录在上链之后被改动过。链上值是不可改写的那一份，应以链上为准。
        </p>
      </div>

      <p class="result-note">{{ result.message }}</p>
    </section>

    <section v-if="!result && !loading" class="card">
      <EmptyState title="等待核验" desc="核验不会修改任何数据。系统会按固定字段顺序重新计算摘要，再与合约中保存的值比对。">
        <el-button @click="fill('DNT20261121000001')">填入演示单号</el-button>
      </EmptyState>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import PageHeader from '@/components/PageHeader.vue'
import StatusTag from '@/components/StatusTag.vue'
import EmptyState from '@/components/EmptyState.vue'
import { verifyRecord } from '@/api/chain'
import { CHAIN_RESULT, toneColor, toneTextColor } from '@/utils/constants'
import { formatDateTime } from '@/utils/datetime'

const route = useRoute()

const recordType = ref('DONATION')
const bizNo = ref('')
const result = ref(null)
const loading = ref(false)

const typeText = (code) =>
  ({ DONATION: '捐赠记录', EXPENSE: '支出记录', REVERSAL: '冲销记录', PROJECT: '项目存证' })[code] || code

const resultMeta = computed(() => CHAIN_RESULT[result.value?.result] || { label: '未知结果', tone: 'gray', desc: '' })
const resultTone = computed(() => resultMeta.value.tone)

const resultIcon = computed(() => {
  const map = { MATCHED: 'CircleCheck', MISMATCHED: 'WarningFilled', NOT_ON_CHAIN: 'Clock', OFFCHAIN_MISSING: 'QuestionFilled' }
  return map[result.value?.result] || 'InfoFilled'
})

const toneSoft = computed(() => {
  const map = { ok: 'var(--ok-bg)', crit: 'var(--crit-bg)', warn: 'var(--warn-bg)', serious: 'var(--serious-bg)', gray: 'var(--slate-100)' }
  return map[resultTone.value] || 'var(--slate-100)'
})

async function doVerify() {
  const no = bizNo.value.trim()
  if (!no || loading.value) return
  loading.value = true
  result.value = null
  try {
    result.value = await verifyRecord(recordType.value, no)
  } catch {
    /* 由请求层提示 */
  } finally {
    loading.value = false
  }
}

/**
 * 按单号前缀推断业务类型。
 * 冲销单号是 REV 开头、项目是 PRJ 开头 —— 只判 EXP 会把它们全当成捐赠，
 * 后端按 DONATION 找不到记录，用户看到的是「链上有、库中无」，非常误导。
 */
function typeOf(no) {
  const code = String(no || '').trim().toUpperCase()
  if (code.startsWith('DNT')) return 'DONATION'
  if (code.startsWith('REV')) return 'REVERSAL'
  if (code.startsWith('PRJ')) return 'PROJECT'
  if (code.startsWith('EXP')) return 'EXPENSE'
  return 'DONATION'
}

function fill(no) {
  bizNo.value = no
  recordType.value = typeOf(no)
  doVerify()
}

onMounted(() => {
  if (route.query.bizNo) {
    bizNo.value = String(route.query.bizNo)
    recordType.value = route.query.recordType
      ? String(route.query.recordType)
      : typeOf(route.query.bizNo)
    doVerify()
  }
})
</script>

<style scoped>
.verify {
  max-width: 920px;
}

.search-card {
  margin-bottom: var(--sp-4);
}

.search-row {
  display: flex;
  gap: var(--sp-3);
}

.type-select {
  width: 148px;
  flex-shrink: 0;
}

.no-input {
  flex: 1;
}

.hint {
  margin-top: var(--sp-3);
  font-size: var(--fs-xs);
  color: var(--slate-400);
}

.link-btn {
  border: none;
  background: transparent;
  color: var(--slate-600);
  cursor: pointer;
  padding: 0 2px;
  font-size: var(--fs-xs);
  text-decoration: underline;
  text-underline-offset: 2px;
}

.link-btn:hover {
  color: var(--ink);
}

.sep {
  margin: 0 6px;
  color: var(--slate-300);
}

/* ---------------- 结果 ---------------- */
.result-card {
  position: relative;
  overflow: hidden;
  padding: var(--sp-5);
  padding-top: calc(var(--sp-5) + 2px);
}

.tone-bar {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 3px;
}

.result-head {
  display: flex;
  align-items: flex-start;
  gap: var(--sp-3);
}

.r-icon {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  flex-shrink: 0;
}

.r-text {
  flex: 1;
  min-width: 0;
}

.r-title {
  font-size: var(--fs-h2);
  font-weight: 600;
}

.r-desc {
  margin-top: 2px;
  font-size: var(--fs-sm);
  color: var(--slate-500);
  line-height: 1.6;
}

.detail-grid {
  margin-top: var(--sp-5);
  padding-top: var(--sp-4);
  border-top: 1px solid var(--line-2);
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: var(--sp-3) var(--sp-6);
}

.d-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.d-label {
  font-size: 11px;
  color: var(--slate-500);
}

.d-value {
  font-size: var(--fs-sm);
  color: var(--ink-2);
}

.truncate {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.diffs {
  margin-top: var(--sp-5);
  padding-top: var(--sp-4);
  border-top: 1px solid var(--line-2);
}

.diffs-title {
  font-size: var(--fs-sm);
  font-weight: 600;
  color: var(--ink);
  margin-bottom: var(--sp-3);
}

.dtable {
  border-radius: var(--r-md);
  overflow: hidden;
  border: 1px solid var(--line-2);
}

.dtr {
  display: grid;
  grid-template-columns: 1fr 1.2fr 1.2fr;
  gap: var(--sp-3);
  padding: 9px 12px;
  font-size: var(--fs-sm);
  border-bottom: 1px solid var(--line-2);
}

.dtr:last-child {
  border-bottom: none;
}

.dth {
  background: #f8f9fc;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.dfield {
  color: var(--slate-600);
}

.dval {
  font-family: var(--font-mono);
  font-size: var(--fs-xs);
  color: var(--ink-2);
}

.dval.is-bad {
  color: var(--crit-text);
  font-weight: 600;
}

.diff-note {
  margin-top: var(--sp-3);
  font-size: var(--fs-xs);
  line-height: 1.7;
  color: var(--slate-500);
}

.result-note {
  margin-top: var(--sp-4);
  padding-top: var(--sp-3);
  border-top: 1px dashed var(--line);
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

@media (max-width: 720px) {
  .search-row {
    flex-direction: column;
  }

  .type-select {
    width: 100%;
  }

  .detail-grid {
    grid-template-columns: 1fr;
  }
}
</style>
