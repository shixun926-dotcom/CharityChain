<template>
  <div class="wrap">
    <PageHeader title="项目审核" subtitle="通过后自动创建上链存证任务，上链完成才开始募捐">
      <el-button :loading="loading" @click="load">刷新</el-button>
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
          <span v-if="c.value === 'PENDING_REVIEW' && pendingTotal" class="chip-badge">{{ pendingTotal }}</span>
        </button>
      </div>
      <el-input
        v-model="keyword"
        placeholder="搜索项目名称"
        clearable
        class="search"
        @keyup.enter="reload"
        @clear="reload"
      >
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
    </div>

    <section v-loading="loading" class="card table-card">
      <el-table v-if="list.length" :data="list" row-key="projectNo" class="table">
        <el-table-column label="项目" min-width="320">
          <template #default="{ row }">
            <div class="cell-main">
              <p class="title" :title="row.title">{{ row.title }}</p>
              <p class="meta">
                <span class="mono">{{ row.projectNo }}</span>
                <span class="sep">·</span>
                <span>{{ categoryLabel(row.categoryCode) }}</span>
              </p>
              <p v-if="row.reviewRemark" class="reject">审核意见：{{ row.reviewRemark }}</p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="组织" min-width="150">
          <template #default="{ row }">
            <span class="org">{{ row.orgName }}</span>
          </template>
        </el-table-column>

        <el-table-column label="目标金额" width="130" align="right">
          <template #default="{ row }">
            <MoneyText :value="row.targetAmount" size="sm" />
          </template>
        </el-table-column>

        <el-table-column label="起止时间" width="180">
          <template #default="{ row }">
            <div class="period">
              <span>{{ formatDate(row.startAt) }}</span>
              <span class="muted">至 {{ formatDate(row.endAt) }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <StatusTag :code="row.status" />
          </template>
        </el-table-column>

        <el-table-column label="操作" width="200" align="right">
          <template #default="{ row }">
            <div class="ops">
              <template v-if="row.status === 'PENDING_REVIEW'">
                <el-button link type="primary" @click="openApprove(row)">通过</el-button>
                <el-button link type="danger" @click="openReject(row)">驳回</el-button>
              </template>
              <el-button v-if="canView(row)" link @click="goPublic(row)">前台查看</el-button>
              <span v-if="row.status === 'PUBLISHING'" class="ops-hint">正在上链…</span>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else-if="!loading"
        :title="status === 'PENDING_REVIEW' ? '没有待审核的项目' : '没有符合条件的项目'"
        :desc="status === 'PENDING_REVIEW' ? '组织提交项目后会出现在这里。' : '换一个状态或关键词试试。'"
      >
        <el-button v-if="keyword" @click="keyword = ''; reload()">清除搜索</el-button>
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

    <!-- 通过：先看清材料再点，链上存证不可撤回 -->
    <el-dialog v-model="approveVisible" title="确认通过该项目？" width="560px">
      <div v-if="target" class="confirm">
        <p class="confirm-title">{{ target.title }}</p>
        <p class="confirm-purpose">{{ target.summary }}</p>

        <div class="kv">
          <span>项目单号</span>
          <span class="mono">{{ target.projectNo }}</span>
        </div>
        <div class="kv">
          <span>发起组织</span>
          <span class="kv-strong">{{ target.orgName }}</span>
        </div>
        <div class="kv">
          <span>分类</span>
          <span>{{ categoryLabel(target.categoryCode) }}</span>
        </div>
        <div class="kv">
          <span>目标金额</span>
          <span class="kv-strong"><MoneyText :value="target.targetAmount" size="sm" /></span>
        </div>
        <div class="kv">
          <span>募捐周期</span>
          <span>{{ formatDate(target.startAt) }} 至 {{ formatDate(target.endAt) }}</span>
        </div>

        <div class="content-box">
          <p class="content-title">项目详情</p>
          <p class="content-text">{{ target.content || '（组织未填写详情）' }}</p>
        </div>

        <p class="confirm-warn">
          通过后会立即创建链上存证任务，<b>摘要与项目核心信息将永久写入链上</b>。
          上链完成后项目自动开始募捐，审核结果不可撤销。
        </p>
      </div>
      <template #footer>
        <el-button @click="approveVisible = false">取消</el-button>
        <el-button type="primary" :loading="acting" @click="doApprove">确认通过</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="rejectVisible" title="驳回项目" width="480px">
      <el-form label-position="top">
        <el-form-item label="驳回原因（组织端可见，需可执行）" required>
          <el-input
            v-model="rejectReason"
            type="textarea"
            :rows="4"
            maxlength="200"
            show-word-limit
            placeholder="例如：缺少项目执行计划与预算明细，请在项目详情中补充每笔预算的用途与数量后重新提交"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rejectVisible = false">取消</el-button>
        <el-button type="danger" :loading="acting" @click="doReject">确认驳回</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import StatusTag from '@/components/StatusTag.vue'
import MoneyText from '@/components/MoneyText.vue'
import EmptyState from '@/components/EmptyState.vue'
import { fetchAdminProjects, reviewProject } from '@/api/admin'
import { PROJECT_CATEGORY, PROJECT_STATUS } from '@/utils/constants'
import { formatDate } from '@/utils/datetime'

const router = useRouter()

const statusFilters = [
  { value: 'PENDING_REVIEW', label: '待审核' },
  { value: '', label: '全部' },
  ...Object.entries(PROJECT_STATUS)
    .filter(([code]) => code !== 'PENDING_REVIEW')
    .map(([value, meta]) => ({ value, label: meta.label }))
]

const list = ref([])
const total = ref(0)
const pendingTotal = ref(0)
const page = ref(1)
const pageSize = 10
const status = ref('PENDING_REVIEW')
const keyword = ref('')
const loading = ref(false)

const approveVisible = ref(false)
const rejectVisible = ref(false)
const acting = ref(false)
const target = ref(null)
const rejectReason = ref('')

const categoryLabel = (code) => PROJECT_CATEGORY[code] || '其他公益'
const canView = (row) => ['PUBLISHED', 'CLOSED'].includes(row.status)

async function load() {
  loading.value = true
  try {
    const data = await fetchAdminProjects({
      page: page.value,
      pageSize,
      status: status.value || undefined,
      keyword: keyword.value.trim() || undefined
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

async function loadPendingCount() {
  try {
    const data = await fetchAdminProjects({ page: 1, size: 1, status: 'PENDING_REVIEW' })
    pendingTotal.value = data?.total || 0
  } catch {
    pendingTotal.value = 0
  }
}

function reload() {
  page.value = 1
  load()
  loadPendingCount()
}

function onStatus(value) {
  status.value = value
  reload()
}

function onPage(p) {
  page.value = p
  load()
}

function openApprove(row) {
  target.value = row
  approveVisible.value = true
}

function openReject(row) {
  target.value = row
  rejectReason.value = ''
  rejectVisible.value = true
}

async function doApprove() {
  acting.value = true
  try {
    const res = await reviewProject(target.value.projectNo, { approved: true })
    ElMessage.success(res?.hint || '已通过，正在上链存证')
    approveVisible.value = false
    reload()
  } catch {
    /* 已由请求层提示 */
  } finally {
    acting.value = false
  }
}

async function doReject() {
  if (!rejectReason.value.trim()) {
    ElMessage.warning('驳回必须填写原因')
    return
  }
  acting.value = true
  try {
    await reviewProject(target.value.projectNo, {
      approved: false,
      remark: rejectReason.value.trim()
    })
    ElMessage.success('已驳回，组织可修改后重新提交')
    rejectVisible.value = false
    reload()
  } catch {
    /* 已提示 */
  } finally {
    acting.value = false
  }
}

function goPublic(row) {
  router.push({ name: 'project-detail', params: { projectNo: row.projectNo } })
}

onMounted(() => {
  load()
  loadPendingCount()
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

.chip-badge {
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: var(--r-pill);
  background: var(--crit);
  color: #fff;
  font-size: 11px;
  line-height: 18px;
  text-align: center;
}

.search {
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
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.meta {
  margin-top: 2px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.org {
  font-size: var(--fs-xs);
  color: var(--ink-2);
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

.period {
  display: flex;
  flex-direction: column;
  font-size: var(--fs-xs);
  color: var(--ink-2);
  line-height: 1.6;
}

.ops {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 2px;
  flex-wrap: wrap;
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

.confirm-title {
  font-size: var(--fs-base);
  font-weight: 600;
  color: var(--ink);
  line-height: 1.5;
}

.confirm-purpose {
  margin: 4px 0 var(--sp-3);
  font-size: var(--fs-xs);
  color: var(--slate-500);
  line-height: 1.7;
}

.kv {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--sp-3);
  padding: 7px 0;
  border-bottom: 1px solid var(--line);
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

.content-box {
  margin-top: var(--sp-3);
  padding: 10px 12px;
  background: var(--slate-50);
  border-radius: var(--r-md);
  max-height: 180px;
  overflow-y: auto;
}

.content-title {
  font-size: 11px;
  font-weight: 600;
  color: var(--slate-500);
  margin-bottom: 4px;
}

.content-text {
  font-size: var(--fs-xs);
  color: var(--ink-2);
  line-height: 1.75;
  white-space: pre-wrap;
}

.confirm-warn {
  margin-top: var(--sp-3);
  padding: 9px 12px;
  background: var(--warn-bg);
  border-radius: var(--r-sm);
  font-size: var(--fs-xs);
  line-height: 1.7;
  color: var(--warn-text);
}

.confirm-warn b {
  font-weight: 600;
}

@media (max-width: 720px) {
  .search {
    width: 100%;
  }
}
</style>
