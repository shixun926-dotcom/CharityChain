<template>
  <div class="page">
    <div class="container">
      <button type="button" class="back" @click="goBack">
        <el-icon :size="12"><ArrowLeft /></el-icon>
        返回链上浏览
      </button>

      <div v-if="loading" class="card card-pad skeleton">
        <div class="sk-line w40" />
        <div class="sk-line w70" />
        <div class="sk-line w60" />
      </div>

      <template v-else-if="tx">
        <header class="head">
          <div class="head-main">
            <div class="head-row">
              <h1 class="title">链上交易</h1>
              <StatusTag
                :label="tx.status === 'SUCCESS' ? '已确认' : '失败'"
                :tone="tx.status === 'SUCCESS' ? 'ok' : 'crit'"
              />
            </div>
            <p class="hash mono">{{ tx.txHash }}</p>
            <p class="head-sub">
              {{ typeLabel(tx.bizType) }} · <span class="mono">{{ tx.bizNo }}</span>
              <template v-if="tx.recordedAt"> · {{ formatDateTime(tx.recordedAt) }}</template>
            </p>
          </div>
          <el-button size="small" @click="copyHash">
            <el-icon :size="12" style="margin-right: 4px"><DocumentCopy /></el-icon>
            复制哈希
          </el-button>
        </header>

        <div class="grid">
          <section class="card card-pad">
            <h2 class="sec-title">交易信息</h2>
            <div class="kv">
              <span>业务类型</span>
              <span class="kv-strong">{{ typeLabel(tx.bizType) }}</span>
            </div>
            <div class="kv">
              <span>业务单号</span>
              <span class="mono">{{ tx.bizNo }}</span>
            </div>
            <div class="kv">
              <span>合约方法</span>
              <span class="mono">{{ tx.method }}</span>
            </div>
            <div class="kv">
              <span>记录键</span>
              <span class="mono kv-break">{{ tx.recordKey || '—' }}</span>
            </div>
            <div class="kv">
              <span>区块高度</span>
              <span class="num">{{ tx.blockNumber ?? '—' }}</span>
            </div>
            <div class="kv">
              <span>Gas 用量</span>
              <span class="num">{{ tx.gasUsed ?? '—' }}</span>
            </div>
            <div class="kv">
              <span>Gas 价格</span>
              <span class="num">{{ gasPriceText }}</span>
            </div>
            <div class="kv">
              <span>上链时间</span>
              <span>{{ tx.recordedAt ? formatDateTime(tx.recordedAt, 'YYYY-MM-DD HH:mm:ss') : '—' }}</span>
            </div>
          </section>

          <section class="card card-pad">
            <h2 class="sec-title">地址</h2>
            <div class="kv">
              <span>合约地址</span>
              <span class="mono kv-break">{{ tx.contractAddress || '—' }}</span>
            </div>
            <div class="kv">
              <span>发起地址</span>
              <span class="mono kv-break">{{ tx.fromAddress || '—' }}</span>
            </div>
            <p class="tip">
              发起地址是平台记账账户派生的地址，不是捐赠人本人的钱包地址。
              这样链上能证明「记录由平台写入」，但不会把捐赠人身份暴露在链上。
            </p>

            <div v-if="tx.status !== 'SUCCESS'" class="revert">
              <p class="revert-title">失败原因</p>
              <p class="revert-text mono">{{ tx.revertReason || '未返回原因（节点超时或回执丢失）' }}</p>
              <p class="revert-tip">
                写入失败不会改变业务数据：该笔记录仍停留在等待状态，由上链任务重试或管理员重推。
              </p>
            </div>
          </section>
        </div>

        <section class="card card-pad verify-box">
          <div class="verify-main">
            <h2 class="sec-title">这条记录被改过吗？</h2>
            <p class="verify-desc">
              核验会按固定字段重新计算摘要，再和链上存的值逐位比对。改一个字节就会出现不一致。
            </p>
          </div>
          <el-button type="primary" @click="goVerify">核验这条记录</el-button>
        </section>
      </template>

      <EmptyState
        v-else
        title="找不到这笔交易"
        desc="哈希可能输错了，或者这条记录还没写入链上。"
      >
        <el-button @click="router.push('/chain')">回到链上浏览</el-button>
      </EmptyState>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import StatusTag from '@/components/StatusTag.vue'
import EmptyState from '@/components/EmptyState.vue'
import { fetchTransaction } from '@/api/chain'
import { formatDateTime } from '@/utils/datetime'

const route = useRoute()
const router = useRouter()

const tx = ref(null)
const loading = ref(true)

const TYPE_LABEL = {
  PROJECT: '项目存证',
  DONATION: '捐赠存证',
  EXPENSE: '支出存证',
  REVERSAL: '冲销存证'
}

const typeLabel = (code) => TYPE_LABEL[code] || code || '—'

/** gasPrice 单位是 wei，换算成 gwei 才看得懂 */
const gasPriceText = computed(() => {
  const wei = Number(tx.value?.gasPrice)
  if (!Number.isFinite(wei) || wei <= 0) return '—'
  return `${(wei / 1e9).toFixed(2)} gwei`
})

async function load() {
  loading.value = true
  try {
    tx.value = await fetchTransaction(route.params.txHash)
  } catch {
    tx.value = null
  } finally {
    loading.value = false
  }
}

async function copyHash() {
  try {
    await navigator.clipboard.writeText(tx.value.txHash)
    ElMessage.success('哈希已复制')
  } catch {
    // 非 HTTPS 或用户拒绝授权时 clipboard 不可用，退回手动选中
    ElMessage.warning('浏览器未授权剪贴板，请手动选中复制')
  }
}

function goVerify() {
  router.push({ name: 'verify', query: { bizNo: tx.value.bizNo, recordType: tx.value.bizType } })
}

function goBack() {
  if (window.history.length > 1) router.back()
  else router.push('/chain')
}

onMounted(load)
</script>

<style scoped>
.page {
  padding: var(--sp-6) 0 var(--sp-7);
}

.container {
  max-width: var(--container);
  margin: 0 auto;
  padding: 0 var(--sp-5);
}

.back {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-bottom: var(--sp-4);
  padding: 0;
  border: 0;
  background: none;
  font-size: var(--fs-xs);
  color: var(--slate-500);
  cursor: pointer;
}

.back:hover {
  color: var(--ink);
}

.head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--sp-4);
  margin-bottom: var(--sp-4);
}

.head-row {
  display: flex;
  align-items: center;
  gap: var(--sp-3);
}

.title {
  font-size: var(--fs-2xl);
  font-weight: 700;
  color: var(--ink);
}

.hash {
  margin-top: 6px;
  font-size: var(--fs-xs);
  color: var(--slate-600);
  word-break: break-all;
  line-height: 1.7;
}

.head-sub {
  margin-top: 6px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: var(--sp-4);
  margin-bottom: var(--sp-4);
}

.sec-title {
  font-size: var(--fs-sm);
  font-weight: 600;
  color: var(--ink);
  margin-bottom: var(--sp-3);
}

.kv {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--sp-3);
  padding: 9px 0;
  border-bottom: 1px solid var(--line);
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.kv > :last-child {
  color: var(--ink-2);
  text-align: right;
}

.kv-strong {
  font-weight: 500;
  color: var(--ink) !important;
}

.kv-break {
  word-break: break-all;
}

.tip {
  margin-top: var(--sp-3);
  font-size: 11px;
  line-height: 1.8;
  color: var(--slate-400);
}

.revert {
  margin-top: var(--sp-4);
  padding: var(--sp-3);
  border-radius: var(--r-md);
  background: var(--crit-bg);
}

.revert-title {
  font-size: var(--fs-xs);
  font-weight: 600;
  color: var(--crit-text);
  margin-bottom: 4px;
}

.revert-text {
  font-size: 11px;
  line-height: 1.7;
  color: var(--crit-text);
  word-break: break-all;
}

.revert-tip {
  margin-top: 6px;
  font-size: 11px;
  line-height: 1.7;
  color: var(--crit-text);
  opacity: 0.85;
}

.verify-box {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-4);
}

.verify-desc {
  margin-top: 4px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
  line-height: 1.7;
}

.skeleton {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.sk-line {
  height: 14px;
  border-radius: var(--r-sm);
  background: var(--slate-100);
}

.sk-line.w40 {
  width: 40%;
}

.sk-line.w70 {
  width: 70%;
}

.sk-line.w60 {
  width: 60%;
}

@media (max-width: 860px) {
  .grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .verify-box {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
