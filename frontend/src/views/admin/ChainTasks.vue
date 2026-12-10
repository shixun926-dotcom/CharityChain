<template>
  <div class="wrap">
    <PageHeader title="上链任务" subtitle="所有写链操作先落任务表，由调度器投递，失败按退避重试">
      <el-button :loading="loading" @click="refresh">刷新</el-button>
    </PageHeader>

    <!-- 健康度：先看整体有没有积压，再看单条 -->
    <section v-loading="healthLoading" class="health">
      <div class="health-item">
        <span class="h-label">网关模式</span>
        <span class="h-value">{{ health.gatewayMode || '—' }}</span>
      </div>
      <div class="health-item">
        <span class="h-label">调度器</span>
        <span class="h-value" :class="health.schedulerEnabled ? 'ok' : 'off'">
          {{ health.schedulerEnabled ? '运行中' : '已关闭' }}
        </span>
      </div>
      <div class="health-item">
        <span class="h-label">任务总数</span>
        <span class="h-value num">{{ health.totalTasks ?? '—' }}</span>
      </div>
      <div class="health-item">
        <span class="h-label">成功率</span>
        <span class="h-value num">{{ successRateText }}</span>
      </div>
      <div class="health-item">
        <span class="h-label">待投递 / 投递中</span>
        <span class="h-value num">{{ health.pending ?? 0 }} / {{ health.sending ?? 0 }}</span>
      </div>
      <div class="health-item">
        <span class="h-label">需人工处理</span>
        <span class="h-value num" :class="{ danger: health.dead > 0 }">{{ health.dead ?? 0 }}</span>
      </div>
    </section>

    <el-alert
      v-if="health.dead > 0"
      class="alert"
      type="error"
      :closable="false"
      show-icon
      :title="`有 ${health.dead} 个任务重试耗尽（DEAD），不会自动恢复`"
      description="先确认链节点与合约状态正常，再点「重推」。盲目重推只会再失败一次。"
    />

    <div class="toolbar">
      <div class="chips" role="tablist">
        <button
          v-for="c in statusFilters"
          :key="c.value"
          type="button"
          class="chip"
          :class="{ 'is-active': status === c.value }"
          @click="onStatus(c.value)"
        >
          {{ c.label }}
          <span v-if="c.value && counts[c.value]" class="chip-count">{{ counts[c.value] }}</span>
        </button>
      </div>
    </div>

    <section v-loading="loading" class="card table-card">
      <el-table v-if="list.length" :data="list" row-key="taskNo" class="table">
        <el-table-column label="任务" min-width="260">
          <template #default="{ row }">
            <div class="cell-main">
              <p class="title">
                {{ typeLabel(row.bizType) }}
                <span class="biz-no mono">{{ row.bizNo }}</span>
              </p>
              <p class="meta mono">{{ row.taskNo }}</p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <StatusTag :code="row.status" />
          </template>
        </el-table-column>

        <el-table-column label="重试" width="80" align="right">
          <template #default="{ row }">
            <span class="num" :class="{ 'num-warn': row.retryCount >= 3 }">{{ row.retryCount }}</span>
          </template>
        </el-table-column>

        <el-table-column label="最近错误" min-width="280">
          <template #default="{ row }">
            <p v-if="row.lastError" class="err" :title="row.lastError">{{ row.lastError }}</p>
            <span v-else class="ops-hint">—</span>
          </template>
        </el-table-column>

        <el-table-column label="下次重试" width="150">
          <template #default="{ row }">
            <span class="muted small">
              {{ row.status === 'RETRY_WAIT' && row.nextRetryAt ? formatDateTime(row.nextRetryAt) : '—' }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="120" align="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'DEAD'" link type="primary" @click="onRetry(row)">重推</el-button>
            <el-button v-else-if="row.lastTxHash" link @click="openTx(row)">看交易</el-button>
            <span v-else class="ops-hint">自动处理中</span>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else-if="!loading"
        :title="status ? '该状态下没有任务' : '还没有上链任务'"
        :desc="status ? '换一个状态看看。' : '审核通过项目或支出后，会自动生成上链任务。'"
      >
        <el-button v-if="status" @click="onStatus('')">查看全部</el-button>
      </EmptyState>
    </section>

    <div v-if="total > pageSize" class="pager">
      <el-pagination
        background
        layout="prev, pager, next"
        :current-page="page"
        :page-size="pageSize"
        :total="total"
        @current-change="onPage"
      />
    </div>

    <p class="foot-note">
      退避策略：失败后依次等待 5s / 15s / 45s / 135s / 405s，共 5 次；仍失败转 DEAD，
      需人工确认后重推。SENDING 超过 5 分钟未回执会被回收重新排队。
    </p>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import StatusTag from '@/components/StatusTag.vue'
import EmptyState from '@/components/EmptyState.vue'
import { fetchChainHealth, fetchChainTasks, retryChainTask } from '@/api/sys'
import { CHAIN_TASK_STATUS } from '@/utils/constants'
import { formatDateTime } from '@/utils/datetime'

const router = useRouter()

const statusFilters = [
  { value: '', label: '全部' },
  ...Object.entries(CHAIN_TASK_STATUS).map(([value, meta]) => ({ value, label: meta.label }))
]

const TYPE_LABEL = {
  PROJECT: '项目存证',
  DONATION: '捐赠存证',
  EXPENSE: '支出存证',
  REVERSAL: '冲销存证'
}

const list = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const status = ref('')
const loading = ref(false)
const healthLoading = ref(false)

const health = reactive({
  gatewayMode: '',
  schedulerEnabled: false,
  pending: 0,
  sending: 0,
  retryWait: 0,
  success: 0,
  dead: 0,
  totalTasks: 0,
  successRate: 0
})

/** 各状态的角标数量，用来提示「哪个状态积压了」 */
const counts = computed(() => ({
  PENDING: health.pending,
  SENDING: health.sending,
  RETRY_WAIT: health.retryWait,
  SUCCESS: health.success,
  DEAD: health.dead
}))

const successRateText = computed(() => {
  const rate = Number(health.successRate)
  if (!Number.isFinite(rate)) return '—'
  return `${(rate * 100).toFixed(1)}%`
})

const typeLabel = (code) => TYPE_LABEL[code] || code || '—'

async function load() {
  loading.value = true
  try {
    const data = await fetchChainTasks({
      page: page.value,
      pageSize,
      status: status.value || undefined
    })
    list.value = data?.list || []
    total.value = data?.total || 0
  } catch {
    list.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

async function loadHealth() {
  healthLoading.value = true
  try {
    Object.assign(health, await fetchChainHealth())
  } catch {
    /* 健康度失败不影响任务列表 */
  } finally {
    healthLoading.value = false
  }
}

function refresh() {
  load()
  loadHealth()
}

function onStatus(value) {
  status.value = value
  page.value = 1
  load()
}

function onPage(p) {
  page.value = p
  load()
}

function openTx(row) {
  router.push(`/chain/tx/${row.lastTxHash}`)
}

async function onRetry(row) {
  try {
    await ElMessageBox.confirm(
      `任务 ${row.taskNo} 重试已耗尽（${row.retryCount} 次）。请先确认链节点可用，再重推。`,
      '重推该任务？',
      { confirmButtonText: '重推', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  try {
    const res = await retryChainTask(row.taskNo)
    ElMessage.success(res?.hint || '任务已重新入队')
    refresh()
  } catch {
    /* 已提示 */
  }
}

onMounted(refresh)
</script>

<style scoped>
.wrap {
  width: 100%;
}

.health {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: var(--sp-3);
  padding: var(--sp-4);
  margin-bottom: var(--sp-4);
  background: var(--slate-50);
  border-radius: var(--r-md);
}

.health-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.h-label {
  font-size: 11px;
  color: var(--slate-500);
}

.h-value {
  font-size: var(--fs-base);
  font-weight: 600;
  color: var(--ink);
}

.h-value.ok {
  color: var(--ok-text);
}

.h-value.off {
  color: var(--slate-400);
}

.h-value.danger {
  color: var(--crit-text);
}

.alert {
  margin-bottom: var(--sp-4);
}

.toolbar {
  margin-bottom: var(--sp-4);
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border: 1px solid var(--line);
  background: var(--card);
  color: var(--slate-600);
  font-size: var(--fs-xs);
  padding: 6px 14px;
  border-radius: var(--r-pill);
  cursor: pointer;
  transition: all 0.16s ease;
}

.chip:hover {
  border-color: #cfd4df;
  color: var(--ink);
}

.chip.is-active {
  background: var(--slate-900);
  border-color: var(--slate-900);
  color: #fff;
}

.chip-count {
  font-size: 11px;
  opacity: 0.7;
}

.table-card {
  padding: var(--sp-2) var(--sp-4) var(--sp-2);
}

.title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: var(--fs-sm);
  font-weight: 600;
  color: var(--ink);
}

.biz-no {
  font-size: 11px;
  font-weight: 400;
  color: var(--slate-500);
}

.meta {
  margin-top: 2px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.err {
  font-size: var(--fs-xs);
  color: var(--crit-text);
  line-height: 1.6;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.num-warn {
  color: var(--crit-text);
  font-weight: 600;
}

.ops-hint {
  font-size: var(--fs-xs);
  color: var(--slate-400);
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: var(--sp-4);
}

.foot-note {
  margin-top: var(--sp-4);
  font-size: var(--fs-xs);
  line-height: 1.8;
  color: var(--slate-400);
}

@media (max-width: 1100px) {
  .health {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 720px) {
  .health {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
