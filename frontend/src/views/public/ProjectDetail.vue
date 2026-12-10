<template>
  <div class="page">
    <button class="back" type="button" @click="goBack">
      <el-icon :size="14"><ArrowLeft /></el-icon>
      返回项目列表
    </button>

    <div v-if="loading" class="layout">
      <div class="main-col">
        <div class="card card-pad">
          <div class="skeleton" style="height: 26px; width: 60%" />
          <div class="skeleton" style="height: 14px; width: 40%; margin-top: 14px" />
          <div class="skeleton" style="height: 14px; width: 90%; margin-top: 10px" />
        </div>
      </div>
      <aside class="side">
        <div class="card card-pad">
          <div class="skeleton" style="height: 32px; width: 50%" />
          <div class="skeleton" style="height: 8px; margin-top: 18px" />
          <div class="skeleton" style="height: 40px; margin-top: 20px" />
        </div>
      </aside>
    </div>

    <template v-else-if="project">
      <div class="layout">
        <div class="main-col">
          <section class="card card-pad head">
            <div class="badges">
              <StatusTag :code="project.status" />
              <span class="cat">{{ categoryLabel }}</span>
            </div>
            <h1 class="title">{{ project.title }}</h1>
            <p class="meta">
              <span>{{ project.orgName }}</span>
              <span class="sep">·</span>
              <span>{{ formatDate(project.startAt) }} 至 {{ formatDate(project.endAt) }}</span>
            </p>
            <p class="summary">{{ project.summary }}</p>
          </section>

          <section class="card card-pad">
            <h2 class="sec-title">项目详情</h2>
            <div class="rich">
              <p v-for="(para, i) in paragraphs" :key="i">{{ para }}</p>
            </div>
          </section>

          <section class="card card-pad">
            <div class="sec-head">
              <h2 class="sec-title">执行进度</h2>
              <span class="muted small">共 {{ progressList.length }} 条更新</span>
            </div>
            <el-timeline v-if="progressList.length" class="tl">
              <el-timeline-item
                v-for="(p, i) in progressList"
                :key="i"
                :timestamp="formatDateTime(p.createdAt)"
                placement="top"
                :color="i === 0 ? 'var(--slate-700)' : 'var(--slate-300)'"
              >
                <p class="tl-title">{{ p.title }}</p>
                <p class="tl-content">{{ p.content }}</p>
              </el-timeline-item>
            </el-timeline>
            <EmptyState v-else title="暂无进度更新" desc="项目方发布执行进度后会展示在这里。" />
          </section>

          <section class="card card-pad">
            <div class="sec-head">
              <h2 class="sec-title">资金流水</h2>
              <div class="sec-actions">
                <StatusTag label="已上链记录" tone="gray" size="small" />
                <el-button link type="primary" @click="goTrace">资金流向</el-button>
              </div>
            </div>
            <div v-if="records.length" class="table">
              <div class="tr th">
                <span>单号</span>
                <span>类型</span>
                <span>对象</span>
                <span class="ta-r">金额</span>
                <span class="ta-r">时间</span>
              </div>
              <div v-for="r in records" :key="r.bizNo" class="tr">
                <span class="mono">{{ r.bizNo }}</span>
                <span>
                  <StatusTag :label="recordTypeLabel(r.recordType)" :tone="r.recordType === 'EXPENSE' ? 'info' : 'ok'" size="small" />
                </span>
                <span class="muted">{{ r.party }}</span>
                <span class="ta-r"><MoneyText :value="r.amount" size="sm" /></span>
                <span class="ta-r muted small">{{ formatDateTime(r.happenedAt) }}</span>
              </div>
            </div>
            <EmptyState v-else title="还没有资金流水" desc="第一笔捐赠上链后会出现在这里。" />
          </section>
        </div>

        <aside class="side">
          <section class="card card-pad donate sticky">
            <p class="d-label">已募集</p>
            <div class="d-amount">
              <MoneyText :value="project.raisedAmount" size="xl" />
            </div>
            <p class="d-target">
              目标 <MoneyText :value="project.targetAmount" size="sm" muted />
            </p>

            <div class="bar">
              <div class="bar-inner" :style="{ width: `${progressPercent}%` }" />
            </div>
            <div class="bar-meta">
              <span>{{ progressPercent }}% 已完成</span>
              <span>{{ project.donorCount }} 人捐赠</span>
            </div>

            <el-button
              type="primary"
              size="large"
              class="donate-btn"
              :disabled="project.status !== 'PUBLISHED'"
              @click="openDonate"
            >
              {{ project.status === 'PUBLISHED' ? '立即捐赠' : '当前不可捐赠' }}
            </el-button>

            <ul class="trust-list">
              <li>
                <el-icon :size="13"><Lock /></el-icon>
                捐赠记录实时写入区块链
              </li>
              <li>
                <el-icon :size="13"><View /></el-icon>
                可凭单号在核验页自行验证
              </li>
            </ul>
          </section>

          <section class="card card-pad">
            <h3 class="side-title">资金概览</h3>
            <div class="kv">
              <span>已支出</span>
              <MoneyText :value="project.spentAmount" size="sm" />
            </div>
            <div class="kv">
              <span>可用余额</span>
              <MoneyText :value="Math.max(project.raisedAmount - project.spentAmount, 0)" size="sm" />
            </div>
            <div class="kv">
              <span>执行机构</span>
              <span class="kv-strong">{{ project.orgName }}</span>
            </div>
            <el-button class="trace-btn" @click="goTrace">
              查看资金流向
              <el-icon :size="12"><ArrowRight /></el-icon>
            </el-button>
          </section>
        </aside>
      </div>
    </template>

    <div v-else class="card">
      <EmptyState title="项目不存在或已下线" desc="请检查链接是否正确，或返回项目列表重新选择。">
        <el-button @click="$router.push({ name: 'projects' })">返回项目列表</el-button>
      </EmptyState>
    </div>

    <!-- 捐赠弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="result ? '捐赠已提交' : '确认捐赠'"
      width="460px"
      :close-on-click-modal="!submitting"
    >
      <div v-if="!result">
        <div class="amount-presets">
          <button
            v-for="a in presets"
            :key="a"
            type="button"
            class="preset"
            :class="{ 'is-active': amount === a }"
            @click="amount = a"
          >
            ¥{{ a }}
          </button>
        </div>

        <el-form label-position="top" class="donate-form">
          <el-form-item label="捐赠金额（元）">
            <el-input-number v-model="amount" :min="1" :max="1000000" :precision="2" :step="50" controls-position="right" style="width: 100%" />
          </el-form-item>
          <el-form-item label="留言（可选）">
            <el-input v-model="remark" type="textarea" :rows="2" maxlength="100" show-word-limit placeholder="写一句鼓励的话" />
          </el-form-item>
          <el-checkbox v-model="isAnonymous">匿名捐赠（前台不展示我的昵称）</el-checkbox>
        </el-form>
      </div>

      <!-- 提交后：不立即说"成功"，而是展示上链中，让用户看到真实状态 -->
      <div v-else class="result">
        <div class="result-row">
          <span class="r-label">捐赠单号</span>
          <span class="mono">{{ result.donationNo }}</span>
        </div>
        <div class="result-row">
          <span class="r-label">捐赠金额</span>
          <MoneyText :value="result.amount" size="sm" />
        </div>
        <div class="result-row">
          <span class="r-label">链上状态</span>
          <ChainStatus :status="chainStatus.status" :tx-hash="chainStatus.txHash" :block-number="chainStatus.blockNumber" />
        </div>

        <p class="result-tip" :class="{ 'is-done': chainStatus.status === 'CONFIRMED' }">
          <template v-if="chainStatus.status === 'CONFIRMED'">
            已写入区块链，你现在就可以在核验页查到这笔记录。
          </template>
          <template v-else-if="chainStatus.status === 'FAILED'">
            上链未成功，系统会自动重试。这笔捐赠已记录，可稍后在「我的捐赠」查看。
          </template>
          <template v-else>
            正在写入区块链… 通常需要 3–10 秒，请勿关闭窗口。
          </template>
        </p>
      </div>

      <template #footer>
        <template v-if="!result">
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="submitting" @click="submitDonate">
            确认捐赠 ¥{{ amount }}
          </el-button>
        </template>
        <template v-else>
          <el-button @click="closeResult">继续浏览</el-button>
          <el-button type="primary" @click="goVerify">核验这笔捐赠</el-button>
        </template>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { fetchProject, fetchProgress, fetchRecords } from '@/api/project'
import { createDonation, fetchDonation } from '@/api/donation'
import { useAuthStore } from '@/stores/auth'
import { uuid } from '@/api/request'
import { calcProgress, yuanToFen } from '@/utils/money'
import { PROJECT_CATEGORY } from '@/utils/constants'
import { formatDate, formatDateTime } from '@/utils/datetime'
import StatusTag from '@/components/StatusTag.vue'
import MoneyText from '@/components/MoneyText.vue'
import EmptyState from '@/components/EmptyState.vue'
import ChainStatus from '@/components/ChainStatus.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const project = ref(null)
const progressList = ref([])
const records = ref([])
const loading = ref(true)

const dialogVisible = ref(false)
const presets = [50, 100, 500, 1000]
const amount = ref(100)
const remark = ref('')
const isAnonymous = ref(false)
const submitting = ref(false)
const result = ref(null)
const chainStatus = ref({ status: 'PENDING', txHash: '', blockNumber: 0 })

/** 幂等键：在「点击提交」时生成一次，重试时复用同一个 */
let idempotencyKey = ''
let pollTimer = null
let disposed = false

const progressPercent = computed(() => Math.round(calcProgress(project.value?.raisedAmount, project.value?.targetAmount) * 100))
const categoryLabel = computed(() => PROJECT_CATEGORY[project.value?.categoryCode] || '公益项目')
const paragraphs = computed(() => (project.value?.content || '').split('\n').filter((p) => p.trim()))

async function load() {
  loading.value = true
  const no = route.params.projectNo
  try {
    // 三个接口互不依赖，并发发出；用 allSettled 保证任一失败不影响其余内容展示
    const [p, pr, rc] = await Promise.allSettled([
      fetchProject(no),
      fetchProgress(no),
      fetchRecords(no, { page: 1, pageSize: 8 })
    ])
    if (p.status === 'rejected') {
      project.value = null
      return
    }
    project.value = p.value
    progressList.value = pr.status === 'fulfilled' ? pr.value || [] : []
    records.value = rc.status === 'fulfilled' ? rc.value?.list || [] : []
  } catch {
    project.value = null
  } finally {
    loading.value = false
  }
}

function goBack() {
  if (window.history.length > 1) router.back()
  else router.push({ name: 'projects' })
}

/** 资金流向独立页（文档 9.2） */
function goTrace() {
  router.push({ name: 'project-trace', params: { projectNo: project.value.projectNo } })
}

/** 流水类型文案：REVERSAL 是「冲销」，不能和普通支出混为一谈 */
function recordTypeLabel(type) {
  if (type === 'EXPENSE') return '支出'
  if (type === 'REVERSAL') return '冲销'
  return '捐赠'
}

function openDonate() {
  if (!auth.isLoggedIn) {
    router.push({ name: 'login', query: { redirect: route.fullPath } })
    return
  }
  result.value = null
  submitting.value = false
  idempotencyKey = ''
  chainStatus.value = { status: 'PENDING', txHash: '', blockNumber: 0 }
  dialogVisible.value = true
}

async function submitDonate() {
  if (submitting.value) return
  if (!(amount.value > 0)) return

  submitting.value = true
  // 仅在首次点击时生成；若请求失败用户再点，仍复用同一 key（幂等）
  if (!idempotencyKey) idempotencyKey = uuid()

  try {
    const data = await createDonation(
      {
        projectNo: project.value.projectNo,
        amount: yuanToFen(amount.value),
        isAnonymous: isAnonymous.value,
        remark: remark.value || undefined
      },
      idempotencyKey
    )
    result.value = data
    chainStatus.value = { status: data.status || 'PENDING', txHash: '', blockNumber: 0 }
    startPolling(data.donationNo, data.pollAfterMs || 1500)
  } catch {
    // 错误提示已由请求层统一弹出，这里保留幂等键以便重试
  } finally {
    submitting.value = false
  }
}

function startPolling(donationNo, interval) {
  stopPolling()
  const started = Date.now()
  const tick = async () => {
    if (disposed) return
    try {
      const d = await fetchDonation(donationNo)
      // 链上信息在 chain 里（后端 DonationVO 的结构），顶层 txHash 只是兼容字段
      chainStatus.value = {
        status: d.status,
        txHash: d.chain?.txHash || d.txHash || '',
        blockNumber: d.chain?.blockNumber || d.blockNumber || 0
      }
      if (d.status !== 'PENDING') {
        stopPolling()
        return
      }
    } catch {
      /* 网络抖动不中断轮询 */
    }
    if (Date.now() - started > 30000) {
      stopPolling()
      return
    }
    pollTimer = setTimeout(tick, interval)
  }
  pollTimer = setTimeout(tick, interval)
}

function stopPolling() {
  if (pollTimer) clearTimeout(pollTimer)
  pollTimer = null
}

function closeResult() {
  dialogVisible.value = false
  stopPolling()
  load()
}

function goVerify() {
  stopPolling()
  dialogVisible.value = false
  router.push({ name: 'verify', query: { bizNo: result.value.donationNo, recordType: 'DONATION' } })
}

onMounted(load)
onBeforeUnmount(() => {
  disposed = true
  stopPolling()
})
</script>

<style scoped>
.back {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border: none;
  background: transparent;
  color: var(--slate-500);
  font-size: var(--fs-sm);
  cursor: pointer;
  padding: 4px 0;
  margin-bottom: var(--sp-4);
}

.back:hover {
  color: var(--ink);
}

.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
  gap: var(--sp-5);
  align-items: start;
}

.main-col {
  display: flex;
  flex-direction: column;
  gap: var(--sp-4);
  min-width: 0;
}

.badges {
  display: flex;
  align-items: center;
  gap: 8px;
}

.cat {
  font-size: var(--fs-xs);
  color: var(--slate-500);
  padding: 3px 10px;
  border-radius: var(--r-pill);
  background: var(--slate-100);
}

.title {
  margin-top: var(--sp-3);
  font-size: 24px;
  font-weight: 700;
  color: var(--ink);
  letter-spacing: -0.4px;
  line-height: 1.4;
}

.meta {
  margin-top: 8px;
  font-size: var(--fs-sm);
  color: var(--slate-500);
}

.sep {
  margin: 0 6px;
  color: var(--slate-300);
}

.summary {
  margin-top: var(--sp-3);
  font-size: var(--fs-sm);
  line-height: 1.8;
  color: var(--ink-2);
}

.sec-title {
  font-size: var(--fs-h2);
  font-weight: 600;
  color: var(--ink);
}

.sec-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--sp-4);
}

.sec-actions {
  display: flex;
  align-items: center;
  gap: var(--sp-3);
}

.small {
  font-size: var(--fs-xs);
}

.rich p {
  font-size: var(--fs-sm);
  line-height: 1.9;
  color: var(--ink-2);
  margin-top: var(--sp-3);
}

.rich p:first-child {
  margin-top: 0;
}

.tl {
  padding-left: 2px;
}

.tl-title {
  font-size: var(--fs-sm);
  font-weight: 600;
  color: var(--ink);
}

.tl-content {
  margin-top: 4px;
  font-size: var(--fs-sm);
  color: var(--slate-500);
  line-height: 1.7;
}

/* 流水表：表头 slate-500、行线 line-2、无垂直网格 */
.table {
  border-top: 1px solid var(--line-2);
}

.tr {
  display: grid;
  grid-template-columns: 1.5fr 0.7fr 1.1fr 0.9fr 1fr;
  align-items: center;
  gap: var(--sp-3);
  padding: 11px 4px;
  border-bottom: 1px solid var(--line-2);
  font-size: var(--fs-sm);
}

.tr.th {
  font-size: var(--fs-xs);
  color: var(--slate-500);
  background: #f8f9fc;
  border-radius: var(--r-sm);
  padding: 9px 8px;
  border-bottom: none;
}

.tr .muted {
  color: var(--slate-500);
  font-size: var(--fs-xs);
}

.ta-r {
  text-align: right;
}

/* ---------------- 侧栏 ---------------- */
.side {
  display: flex;
  flex-direction: column;
  gap: var(--sp-4);
}

.sticky {
  position: sticky;
  top: 84px;
}

.d-label {
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.d-amount {
  margin-top: 2px;
}

.d-target {
  margin-top: 4px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.bar {
  margin-top: var(--sp-4);
  height: 6px;
  border-radius: var(--r-pill);
  background: var(--slate-100);
  overflow: hidden;
}

.bar-inner {
  height: 100%;
  background: var(--slate-500);
  border-radius: var(--r-pill);
  transition: width 0.4s ease;
}

.bar-meta {
  margin-top: 8px;
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: var(--slate-500);
}

.donate-btn {
  width: 100%;
  margin-top: var(--sp-4);
}

.trust-list {
  margin-top: var(--sp-4);
  padding-top: var(--sp-4);
  border-top: 1px solid var(--line-2);
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.trust-list li {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.side-title {
  font-size: var(--fs-sm);
  font-weight: 600;
  color: var(--ink);
  margin-bottom: var(--sp-3);
}

.kv {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 7px 0;
  font-size: var(--fs-sm);
  color: var(--slate-500);
}

.kv-strong {
  color: var(--ink-2);
  font-weight: 500;
}

.trace-btn {
  width: 100%;
  margin-top: var(--sp-4);
}

/* ---------------- 弹窗 ---------------- */
.amount-presets {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: var(--sp-2);
  margin-bottom: var(--sp-4);
}

.preset {
  height: 40px;
  border-radius: var(--r-md);
  border: 1px solid var(--line);
  background: var(--card);
  color: var(--slate-600);
  font-size: var(--fs-sm);
  font-weight: 500;
  cursor: pointer;
  transition: all 0.16s ease;
}

.preset:hover {
  border-color: #cfd4df;
  background: var(--slate-50);
}

.preset.is-active {
  border-color: var(--slate-900);
  background: var(--slate-50);
  color: var(--ink);
  font-weight: 600;
}

.donate-form :deep(.el-form-item) {
  margin-bottom: var(--sp-4);
}

.result {
  padding: var(--sp-2) 0;
}

.result-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0;
  border-bottom: 1px solid var(--line-2);
}

.r-label {
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.result-tip {
  margin-top: var(--sp-4);
  font-size: var(--fs-xs);
  line-height: 1.7;
  color: var(--slate-500);
  background: var(--slate-50);
  padding: 10px 12px;
  border-radius: var(--r-md);
}

.result-tip.is-done {
  background: var(--ok-bg);
  color: var(--ok-text);
}

@media (max-width: 1080px) {
  .layout {
    grid-template-columns: 1fr;
  }

  .sticky {
    position: static;
  }
}
</style>
