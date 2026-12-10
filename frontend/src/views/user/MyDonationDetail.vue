<template>
  <div class="page">
    <div class="container">
      <button type="button" class="back" @click="goBack">
        <el-icon :size="12"><ArrowLeft /></el-icon>
        返回我的捐赠
      </button>

      <div v-if="loading" class="card card-pad skeleton">
        <div class="sk-line w40" />
        <div class="sk-line w70" />
        <div class="sk-line w60" />
      </div>

      <template v-else-if="donation">
        <header class="head">
          <div class="head-main">
            <div class="head-row">
              <h1 class="title">捐赠凭证</h1>
              <StatusTag :code="donation.status" />
            </div>
            <p class="no mono">{{ donation.donationNo }}</p>
            <p class="head-sub">
              <template v-if="donation.isAnonymous">匿名捐赠</template>
              <template v-else>实名捐赠</template>
              <span class="sep">·</span>
              {{ formatDateTime(donation.donatedAt, 'YYYY-MM-DD HH:mm:ss') }}
            </p>
          </div>
          <div class="head-ops">
            <el-button size="small" :disabled="!digest" @click="copyDigest">
              <el-icon :size="12" style="margin-right: 4px"><DocumentCopy /></el-icon>
              复制摘要
            </el-button>
            <el-button size="small" type="primary" @click="goVerify">核验这笔捐赠</el-button>
          </div>
        </header>

        <!-- 金额与去向：一屏内先回答「捐了多少、捐给谁」 -->
        <section class="card card-pad hero">
          <div class="hero-amount">
            <span class="hero-label">捐赠金额</span>
            <MoneyText :value="donation.amount" size="xl" />
          </div>
          <div class="hero-project">
            <span class="hero-label">受赠项目</span>
            <router-link
              v-if="donation.projectNo"
              class="proj-link"
              :to="{ name: 'project-detail', params: { projectNo: donation.projectNo } }"
            >
              {{ donation.projectTitle || donation.projectNo }}
              <el-icon :size="12"><ArrowRight /></el-icon>
            </router-link>
            <span v-else class="muted">—</span>
          </div>
        </section>

        <div class="grid">
          <section class="card card-pad">
            <h2 class="sec-title">捐赠信息</h2>
            <div class="kv">
              <span>捐赠单号</span>
              <span class="mono kv-break">{{ donation.donationNo }}</span>
            </div>
            <div class="kv">
              <span>项目编号</span>
              <span class="mono">{{ donation.projectNo || '—' }}</span>
            </div>
            <div class="kv">
              <span>捐赠金额</span>
              <span><MoneyText :value="donation.amount" size="sm" strong /></span>
            </div>
            <div class="kv">
              <span>捐赠时间</span>
              <span>{{ formatDateTime(donation.donatedAt, 'YYYY-MM-DD HH:mm:ss') }}</span>
            </div>
            <div class="kv">
              <span>展示方式</span>
              <span>{{ donation.isAnonymous ? '匿名捐赠' : '实名捐赠' }}</span>
            </div>
            <div v-if="donation.remark" class="kv kv-top">
              <span>留言</span>
              <span class="remark">{{ donation.remark }}</span>
            </div>
            <p class="tip">
              匿名只影响对外展示：金额与去向仍然完整上链，平台内部也保留捐赠人身份以便追溯，
              这是「可核验」与「可追溯」同时成立的前提。
            </p>
          </section>

          <section class="card card-pad">
            <h2 class="sec-title">链上存证</h2>

            <template v-if="chain">
              <div class="kv">
                <span>交易哈希</span>
                <router-link
                  v-if="chain.txHash"
                  class="kv-link mono kv-break"
                  :to="{ name: 'chain-tx', params: { txHash: chain.txHash } }"
                >
                  {{ chain.txHash }}
                </router-link>
                <span v-else class="mono">—</span>
              </div>
              <div class="kv">
                <span>区块高度</span>
                <span class="num">{{ chain.blockNumber ?? '—' }}</span>
              </div>
              <div class="kv">
                <span>确认时间</span>
                <span>{{ chain.confirmedAt ? formatDateTime(chain.confirmedAt, 'YYYY-MM-DD HH:mm:ss') : '—' }}</span>
              </div>
              <div class="kv">
                <span>记录键</span>
                <span class="mono kv-break">{{ chain.recordKey || '—' }}</span>
              </div>
            </template>

            <div v-else class="pending">
              <div class="pending-head">
                <span class="pending-dot" />
                <span>{{ donation.status === 'FAILED' ? '上链未成功' : '正在写入区块链' }}</span>
              </div>
              <p class="pending-text">
                {{
                  donation.status === 'FAILED'
                    ? '这笔捐赠已记账但链上写入失败，平台会自动重试。金额与记录不会丢失。'
                    : '上链是异步的，通常几秒内完成。页面会在确认后自动刷新，也可以稍后回来查看。'
                }}
              </p>
            </div>

            <h2 class="sec-title sec-title-sub">数据摘要</h2>
            <p class="digest mono">{{ digest || '—' }}</p>
            <p class="tip">
              摘要由项目、金额、时间等固定字段计算得出并写入链上。任何字段被改动，重新计算的摘要都会与链上不一致。
            </p>
          </section>
        </div>

        <section class="card card-pad verify-box">
          <div class="verify-main">
            <h2 class="sec-title">这笔记录可信吗？</h2>
            <p class="verify-desc">
              核验会重新计算摘要并与链上存证逐位比对，结果由平台与链上数据共同决定，不依赖任何一方自证。
            </p>
          </div>
          <div class="verify-ops">
            <el-button @click="goProject">查看项目进展</el-button>
            <el-button type="primary" @click="goVerify">立即核验</el-button>
          </div>
        </section>
      </template>

      <EmptyState v-else title="找不到这笔捐赠" desc="单号可能输错了，或者这笔记录不属于当前账号。">
        <el-button @click="router.push({ name: 'my-donations' })">回到我的捐赠</el-button>
      </EmptyState>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import StatusTag from '@/components/StatusTag.vue'
import MoneyText from '@/components/MoneyText.vue'
import EmptyState from '@/components/EmptyState.vue'
import { fetchDonation } from '@/api/donation'
import { formatDateTime } from '@/utils/datetime'

const route = useRoute()
const router = useRouter()

const donation = ref(null)
const loading = ref(true)
let timer = null
let disposed = false

/** 兼容两种返回：后端 chain 嵌套（新）与旧版顶层 txHash */
const chain = computed(() => {
  const d = donation.value
  if (!d) return null
  if (d.chain) return d.chain
  return d.txHash ? { txHash: d.txHash, blockNumber: d.blockNumber } : null
})

const digest = computed(() => donation.value?.digest || '')

async function load() {
  try {
    donation.value = await fetchDonation(route.params.donationNo)
  } catch {
    donation.value = null
  } finally {
    loading.value = false
  }
}

/** PENDING 时轮询到确认：与捐赠页一致，30 秒上限，避免离开页面后还在打接口 */
function startPolling() {
  const started = Date.now()
  const tick = async () => {
    if (disposed) return
    const status = donation.value?.status
    if (status !== 'PENDING') return
    try {
      donation.value = await fetchDonation(route.params.donationNo)
    } catch {
      /* 网络抖动静默重试 */
    }
    if (donation.value?.status !== 'PENDING') return
    if (Date.now() - started > 30000) return
    timer = setTimeout(tick, 2000)
  }
  timer = setTimeout(tick, 2000)
}

async function copyDigest() {
  try {
    await navigator.clipboard.writeText(digest.value)
    ElMessage.success('摘要已复制')
  } catch {
    ElMessage.warning('浏览器未授权剪贴板，请手动选中复制')
  }
}

function goVerify() {
  router.push({
    name: 'verify',
    query: { bizNo: donation.value.donationNo, recordType: 'DONATION' }
  })
}

function goProject() {
  if (!donation.value?.projectNo) return
  router.push({ name: 'project-detail', params: { projectNo: donation.value.projectNo } })
}

function goBack() {
  if (window.history.length > 1) router.back()
  else router.push({ name: 'my-donations' })
}

onMounted(async () => {
  await load()
  if (donation.value?.status === 'PENDING') startPolling()
})

onBeforeUnmount(() => {
  disposed = true
  if (timer) clearTimeout(timer)
})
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

.no {
  margin-top: 6px;
  font-size: var(--fs-xs);
  color: var(--slate-600);
  word-break: break-all;
}

.head-sub {
  margin-top: 6px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.sep {
  margin: 0 6px;
  color: var(--slate-300);
}

.head-ops {
  display: flex;
  gap: var(--sp-2);
  flex-shrink: 0;
}

.hero {
  display: flex;
  align-items: center;
  gap: var(--sp-7);
  margin-bottom: var(--sp-4);
}

.hero-label {
  display: block;
  margin-bottom: 6px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.hero-project {
  flex: 1;
  min-width: 0;
}

.proj-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: var(--fs-lg);
  font-weight: 600;
  color: var(--ink);
  text-decoration: none;
}

.proj-link:hover {
  color: var(--brand-d);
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

.sec-title-sub {
  margin-top: var(--sp-5);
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
  max-width: 68%;
}

.kv-top {
  align-items: flex-start;
}

.kv-break {
  word-break: break-all;
}

.kv-link {
  color: var(--brand-d);
  text-decoration: none;
  line-height: 1.6;
}

.kv-link:hover {
  text-decoration: underline;
}

.remark {
  line-height: 1.7;
  white-space: pre-wrap;
}

.digest {
  padding: 10px 12px;
  background: #f8f9fc;
  border-radius: var(--r-sm);
  font-size: 11px;
  line-height: 1.7;
  color: var(--slate-600);
  word-break: break-all;
}

.tip {
  margin-top: var(--sp-3);
  font-size: 11px;
  line-height: 1.8;
  color: var(--slate-400);
}

.pending {
  padding: var(--sp-3);
  border-radius: var(--r-md);
  background: var(--info-bg, #eef2ff);
}

.pending-head {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: var(--fs-xs);
  font-weight: 600;
  color: var(--info-text);
}

.pending-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--info);
  animation: pulse 1.4s ease-in-out infinite;
}

@keyframes pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.3;
  }
}

.pending-text {
  margin-top: 6px;
  font-size: 11px;
  line-height: 1.8;
  color: var(--info-text);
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

.verify-ops {
  display: flex;
  gap: var(--sp-2);
  flex-shrink: 0;
}

.muted {
  color: var(--slate-400);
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

  .hero,
  .verify-box {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
