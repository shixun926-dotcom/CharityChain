<template>
  <div class="wrap">
    <PageHeader title="支出管理" subtitle="每笔支出都要经平台审核并在链上存证，任何人都能按项目核对去向">
      <el-button type="primary" @click="goCreate">
        <el-icon :size="14" style="margin-right: 4px"><Plus /></el-icon>
        申请支出
      </el-button>
    </PageHeader>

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
        </button>
      </div>

      <el-select
        v-model="projectNo"
        placeholder="全部项目"
        clearable
        class="picker"
        @change="reload"
      >
        <el-option v-for="p in projects" :key="p.projectNo" :label="p.title" :value="p.projectNo" />
      </el-select>
    </div>

    <section v-loading="loading" class="card table-card">
      <el-table v-if="list.length" :data="list" row-key="expenseNo" class="table">
        <el-table-column label="支出" min-width="280">
          <template #default="{ row }">
            <div class="cell-main">
              <p class="title" :title="row.purpose">
                {{ row.purpose }}
                <span v-if="row.recordType === 'REVERSAL'" class="rev-flag">冲销</span>
              </p>
              <p class="meta">
                <span class="mono">{{ row.expenseNo }}</span>
                <span class="sep">·</span>
                <span>{{ row.projectTitle }}</span>
              </p>
              <p v-if="row.status === 'REJECTED' && row.reviewRemark" class="reject">
                驳回原因：{{ row.reviewRemark }}
              </p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="分类" width="110">
          <template #default="{ row }">
            <span class="muted">{{ categoryLabel(row.categoryCode) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="金额" width="130" align="right">
          <template #default="{ row }">
            <MoneyText :value="row.amount" size="sm" :strong="row.recordType !== 'REVERSAL'" />
          </template>
        </el-table-column>

        <el-table-column label="发生时间" width="150">
          <template #default="{ row }">
            <span class="muted small">{{ formatDateTime(row.occurredAt) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <StatusTag :code="row.status" />
          </template>
        </el-table-column>

        <el-table-column label="凭证" width="90">
          <template #default="{ row }">
            <el-button v-if="row.proof" link type="primary" @click="downloadProof(row)">查看</el-button>
            <span v-else class="ops-hint">无</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="100" align="right">
          <template #default="{ row }">
            <el-button link @click="openDetail(row)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else-if="!loading"
        :title="status || projectNo ? '没有符合条件的支出' : '还没有提交过支出'"
        :desc="
          status || projectNo
            ? '换一个状态或项目试试。'
            : '项目通过审核并完成链上存证后，就可以申请支出；每笔支出都会公开可查。'
        "
      >
        <el-button v-if="status || projectNo" @click="reset">清除筛选</el-button>
        <el-button v-else type="primary" @click="goCreate">申请第一笔支出</el-button>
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

    <el-drawer v-model="detailVisible" title="支出详情" size="440px">
      <div v-if="current" class="detail">
        <div class="detail-head">
          <MoneyText :value="current.amount" size="lg" />
          <StatusTag :code="current.status" />
        </div>
        <p class="detail-purpose">{{ current.purpose }}</p>

        <div class="kv">
          <span>支出单号</span>
          <span class="mono">{{ current.expenseNo }}</span>
        </div>
        <div class="kv">
          <span>所属项目</span>
          <span class="kv-strong">{{ current.projectTitle }}</span>
        </div>
        <div class="kv">
          <span>分类</span>
          <span>{{ categoryLabel(current.categoryCode) }}</span>
        </div>
        <div class="kv">
          <span>发生时间</span>
          <span>{{ formatDateTime(current.occurredAt) }}</span>
        </div>
        <div v-if="current.reviewedAt" class="kv">
          <span>审核时间</span>
          <span>{{ formatDateTime(current.reviewedAt) }}</span>
        </div>
        <div v-if="current.reviewRemark" class="kv">
          <span>审核意见</span>
          <span class="kv-strong">{{ current.reviewRemark }}</span>
        </div>

        <div class="block">
          <p class="block-title">凭证与存证</p>
          <div v-if="current.proof" class="proof">
            <div class="proof-row">
              <span class="proof-name">{{ current.proof.originalName }}</span>
              <el-button link type="primary" @click="downloadProof(current)">下载</el-button>
            </div>
            <p class="proof-sha mono">SHA-256 {{ current.proof.sha256 }}</p>
            <p class="proof-tip">链上摘要使用该文件的 SHA-256 计算，改动文件即对不上。</p>
          </div>
          <p v-else class="proof-empty">未上传凭证文件，链上摘要不含凭证信息。</p>

          <div v-if="current.chain" class="chain">
            <div class="kv">
              <span>交易哈希</span>
              <!-- 链上浏览器页（/chain/tx/:hash）尚未交付，先展示哈希原文，不做死链 -->
              <span class="mono">{{ shortHash(current.chain.txHash) }}</span>
            </div>
            <div v-if="current.chain.blockNumber" class="kv">
              <span>区块高度</span>
              <span class="num">{{ current.chain.blockNumber }}</span>
            </div>
          </div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import PageHeader from '@/components/PageHeader.vue'
import StatusTag from '@/components/StatusTag.vue'
import MoneyText from '@/components/MoneyText.vue'
import EmptyState from '@/components/EmptyState.vue'
import { fetchOrgExpenses, fileDownloadUrl } from '@/api/expense'
import { fetchOrgProjects } from '@/api/org'
import { downloadBlob } from '@/api/request'
import { EXPENSE_CATEGORY, EXPENSE_STATUS } from '@/utils/constants'
import { formatDateTime } from '@/utils/datetime'

const router = useRouter()

const statusFilters = [
  { value: '', label: '全部' },
  ...Object.entries(EXPENSE_STATUS).map(([value, meta]) => ({ value, label: meta.label }))
]

const list = ref([])
const projects = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const status = ref('')
const projectNo = ref('')
const loading = ref(true)

const detailVisible = ref(false)
const current = ref(null)

const categoryLabel = (code) => EXPENSE_CATEGORY[code] || '其他'
const shortHash = (hash) => (hash ? `${hash.slice(0, 10)}…${hash.slice(-8)}` : '—')

async function load() {
  loading.value = true
  try {
    const data = await fetchOrgExpenses({
      page: page.value,
      pageSize,
      status: status.value || undefined,
      projectNo: projectNo.value || undefined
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

/** 只列可申请支出的项目（募捐中 / 已结束），下拉才有意义 */
async function loadProjects() {
  try {
    const data = await fetchOrgProjects({ page: 1, pageSize: 100 })
    projects.value = (data?.list || []).filter((p) => ['PUBLISHED', 'CLOSED'].includes(p.status))
  } catch {
    projects.value = []
  }
}

function reload() {
  page.value = 1
  load()
}

function onStatus(value) {
  status.value = value
  reload()
}

function onPage(p) {
  page.value = p
  load()
}

function reset() {
  status.value = ''
  projectNo.value = ''
  reload()
}

function goCreate() {
  router.push({ name: 'org-expense-new' })
}

function openDetail(row) {
  current.value = row
  detailVisible.value = true
}

async function downloadProof(row) {
  if (!row.proof) return
  try {
    await downloadBlob(fileDownloadUrl(row.proof.fileId), row.proof.originalName)
  } catch {
    /* 401/403 由请求层提示；这里不吞掉后续逻辑 */
  }
}

onMounted(() => {
  load()
  loadProjects()
})
</script>

<style scoped>
.wrap {
  width: 100%;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-4);
  margin-bottom: var(--sp-4);
  flex-wrap: wrap;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.chip {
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

.picker {
  width: 240px;
}

.table-card {
  padding: var(--sp-2) var(--sp-4) var(--sp-2);
}

.title {
  font-size: var(--fs-sm);
  font-weight: 600;
  color: var(--ink);
  line-height: 1.5;
  /* 长用途只占一行：多行会把行高撑成 2~3 行，表格看起来参差不齐 */
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rev-flag {
  margin-left: 6px;
  font-size: 11px;
  font-weight: 500;
  color: var(--slate-500);
  background: var(--slate-100);
  border-radius: var(--r-sm);
  padding: 1px 6px;
}

.meta {
  margin-top: 2px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.sep {
  margin: 0 6px;
  color: var(--slate-300);
}

.reject {
  margin-top: 6px;
  font-size: var(--fs-xs);
  line-height: 1.6;
  color: var(--crit-text);
  background: var(--crit-bg);
  border-radius: var(--r-sm);
  padding: 5px 8px;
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

/* 抽屉 */
.detail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-3);
}

.detail-purpose {
  margin: 6px 0 var(--sp-4);
  font-size: var(--fs-sm);
  color: var(--ink-2);
  line-height: 1.7;
}

.kv {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--sp-3);
  padding: 9px 0;
  border-bottom: 1px solid var(--line-soft, #f1f2f5);
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.kv > :last-child {
  color: var(--ink-2);
  text-align: right;
  word-break: break-all;
}

.kv-strong {
  font-weight: 500;
  color: var(--ink) !important;
}

.block {
  margin-top: var(--sp-4);
}

.block-title {
  font-size: var(--fs-xs);
  font-weight: 600;
  color: var(--slate-600);
  margin-bottom: var(--sp-2);
}

.proof {
  border: 1px solid var(--line);
  border-radius: var(--r-md);
  padding: 10px 12px;
}

.proof-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-3);
}

.proof-name {
  font-size: var(--fs-xs);
  color: var(--ink-2);
  word-break: break-all;
}

.proof-sha {
  margin-top: 4px;
  font-size: 11px;
  color: var(--slate-400);
  word-break: break-all;
}

.proof-tip {
  margin-top: 6px;
  font-size: 11px;
  color: var(--slate-400);
  line-height: 1.6;
}

.proof-empty {
  font-size: var(--fs-xs);
  color: var(--slate-400);
}

.chain {
  margin-top: var(--sp-2);
}

.link {
  color: var(--ink);
  text-decoration: underline;
  text-underline-offset: 3px;
}

@media (max-width: 720px) {
  .picker {
    width: 100%;
  }
}
</style>
