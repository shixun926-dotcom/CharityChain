<template>
  <div class="wrap">
    <PageHeader title="支出审核" subtitle="通过后自动创建上链任务；上链确认才计入项目已支出">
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
      <span class="toolbar-hint">审核通过前请核对金额、用途与凭证，链上存证后不可撤销（只能冲销）</span>
    </div>

    <section v-loading="loading" class="card table-card">
      <el-table v-if="list.length" :data="list" row-key="expenseNo" class="table">
        <el-table-column label="支出" min-width="300">
          <template #default="{ row }">
            <div class="cell-main">
              <p class="title" :title="row.purpose">
                {{ row.purpose }}
                <span v-if="row.recordType === 'REVERSAL'" class="rev-flag">冲销</span>
              </p>
              <p class="meta">
                <span class="mono">{{ row.expenseNo }}</span>
                <span class="sep">·</span>
                <span>{{ row.orgName }}</span>
              </p>
              <p v-if="row.status === 'REJECTED' && row.reviewRemark" class="reject">
                驳回原因：{{ row.reviewRemark }}
              </p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="项目" min-width="180">
          <template #default="{ row }">
            <div class="cell-main">
              <p class="proj">{{ row.projectTitle }}</p>
              <p class="meta mono">{{ row.projectNo }}</p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="分类" width="100">
          <template #default="{ row }">
            <span class="muted">{{ categoryLabel(row.categoryCode) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="金额" width="120" align="right">
          <template #default="{ row }">
            <MoneyText :value="row.amount" size="sm" strong />
          </template>
        </el-table-column>

        <el-table-column label="凭证" width="90">
          <template #default="{ row }">
            <el-button v-if="row.proof" link type="primary" @click="downloadProof(row)">查看</el-button>
            <span v-else class="ops-hint">无</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="106">
          <template #default="{ row }">
            <StatusTag :code="row.status" />
          </template>
        </el-table-column>

        <el-table-column label="操作" width="180" align="right">
          <template #default="{ row }">
            <div class="ops">
              <template v-if="row.status === 'PENDING_REVIEW'">
                <el-button link type="primary" @click="openApprove(row)">通过</el-button>
                <el-button link type="danger" @click="openReject(row)">驳回</el-button>
              </template>
              <el-button
                v-else-if="row.status === 'CONFIRMED' && row.recordType !== 'REVERSAL'"
                link
                type="danger"
                @click="openReverse(row)"
              >
                冲销
              </el-button>
              <span v-else class="ops-hint">{{ statusHint(row) }}</span>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else-if="!loading"
        :title="status === 'PENDING_REVIEW' ? '没有待审核的支出' : '没有符合条件的支出'"
        :desc="status === 'PENDING_REVIEW' ? '组织提交支出申请后会出现在这里。' : '换一个状态试试。'"
      />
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

    <!-- 通过：链上不可撤销，必须先确认 -->
    <el-dialog v-model="approveVisible" title="确认通过这笔支出？" width="460px">
      <div v-if="target" class="confirm">
        <div class="confirm-amount"><MoneyText :value="target.amount" size="lg" /></div>
        <p class="confirm-purpose">{{ target.purpose }}</p>
        <div class="kv">
          <span>项目</span>
          <span class="kv-strong">{{ target.projectTitle }}</span>
        </div>
        <div class="kv">
          <span>组织</span>
          <span>{{ target.orgName }}</span>
        </div>
        <div class="kv">
          <span>分类</span>
          <span>{{ categoryLabel(target.categoryCode) }}</span>
        </div>
        <div class="kv">
          <span>凭证</span>
          <span>{{ target.proof ? target.proof.originalName : '未上传' }}</span>
        </div>
        <p class="confirm-warn">
          通过后会立即创建上链任务并写入链上存证。<b>链上记录不可删除</b>，如需更正只能发起冲销。
        </p>
      </div>
      <template #footer>
        <el-button @click="approveVisible = false">取消</el-button>
        <el-button type="primary" :loading="acting" @click="doApprove">确认通过</el-button>
      </template>
    </el-dialog>

    <!-- 驳回：理由必填（组织端要看到） -->
    <el-dialog v-model="rejectVisible" title="驳回支出申请" width="460px">
      <el-form label-position="top">
        <el-form-item label="驳回原因（组织端可见）" required>
          <el-input
            v-model="rejectReason"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="例如：凭证为复印件且无签收人，请补充原件照片后重新提交"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rejectVisible = false">取消</el-button>
        <el-button type="danger" :loading="acting" @click="doReject">确认驳回</el-button>
      </template>
    </el-dialog>

    <!-- 冲销：原因必填，冲销记录也会上链 -->
    <el-dialog v-model="reverseVisible" title="发起冲销" width="460px">
      <div v-if="target" class="confirm">
        <p class="confirm-purpose">
          对 <span class="mono">{{ target.expenseNo }}</span>（<MoneyText :value="target.amount" size="sm" />）发起冲销。
        </p>
        <p class="confirm-warn">
          冲销会生成一条新的链上记录并回补项目余额，原支出标记为「已冲销」，原记录本身不会被删除。
        </p>
        <el-form label-position="top">
          <el-form-item label="冲销原因" required>
            <el-input
              v-model="reverseReason"
              type="textarea"
              :rows="3"
              maxlength="200"
              show-word-limit
              placeholder="例如：供应商退款，款项已原路退回"
            />
          </el-form-item>
        </el-form>
      </div>
      <template #footer>
        <el-button @click="reverseVisible = false">取消</el-button>
        <el-button type="danger" :loading="acting" @click="doReverse">确认冲销</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import StatusTag from '@/components/StatusTag.vue'
import MoneyText from '@/components/MoneyText.vue'
import EmptyState from '@/components/EmptyState.vue'
import {
  fetchAdminExpenses,
  fileDownloadUrl,
  reverseExpense,
  reviewExpense
} from '@/api/expense'
import { downloadBlob } from '@/api/request'
import { EXPENSE_CATEGORY, EXPENSE_STATUS } from '@/utils/constants'

const statusFilters = [
  { value: 'PENDING_REVIEW', label: '待审核' },
  { value: '', label: '全部' },
  ...Object.entries(EXPENSE_STATUS)
    .filter(([code]) => code !== 'PENDING_REVIEW')
    .map(([value, meta]) => ({ value, label: meta.label }))
]

const list = ref([])
const total = ref(0)
const pendingTotal = ref(0)
const page = ref(1)
const pageSize = 10
const status = ref('PENDING_REVIEW')
const loading = ref(false)

const approveVisible = ref(false)
const rejectVisible = ref(false)
const reverseVisible = ref(false)
const acting = ref(false)
const target = ref(null)
const rejectReason = ref('')
const reverseReason = ref('')

const categoryLabel = (code) => EXPENSE_CATEGORY[code] || '其他'

const statusHint = (row) => {
  if (row.status === 'APPROVED') return '等待链上确认'
  if (row.status === 'FAILED') return '上链失败，待重推'
  if (row.status === 'REVERSED') return '已冲销'
  if (row.recordType === 'REVERSAL') return '冲销记录'
  return '—'
}

async function load() {
  loading.value = true
  try {
    const data = await fetchAdminExpenses({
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

/** 待审数量单独取：切到「全部」时 chip 上的角标仍然准确 */
async function loadPendingCount() {
  try {
    const data = await fetchAdminExpenses({ page: 1, size: 1, status: 'PENDING_REVIEW' })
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

function openReverse(row) {
  target.value = row
  reverseReason.value = ''
  reverseVisible.value = true
}

async function doApprove() {
  acting.value = true
  try {
    const res = await reviewExpense(target.value.expenseNo, { approved: true })
    ElMessage.success(res?.hint || '已通过审核，等待链上确认')
    approveVisible.value = false
    reload()
  } catch {
    /* 余额不足等已由请求层提示 */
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
    await reviewExpense(target.value.expenseNo, {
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

async function doReverse() {
  if (!reverseReason.value.trim()) {
    ElMessage.warning('冲销必须填写原因')
    return
  }
  acting.value = true
  try {
    await reverseExpense(target.value.expenseNo, reverseReason.value.trim())
    ElMessage.success('冲销记录已创建，链上确认后生效')
    reverseVisible.value = false
    reload()
  } catch {
    /* 已提示 */
  } finally {
    acting.value = false
  }
}

async function downloadProof(row) {
  if (!row.proof) return
  try {
    await downloadBlob(fileDownloadUrl(row.proof.fileId), row.proof.originalName)
  } catch {
    /* 已提示 */
  }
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

.toolbar-hint {
  font-size: var(--fs-xs);
  color: var(--slate-400);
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

.proj {
  font-size: var(--fs-xs);
  color: var(--ink-2);
  line-height: 1.5;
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

.confirm-amount {
  margin-bottom: 4px;
}

.confirm-purpose {
  margin-bottom: var(--sp-3);
  font-size: var(--fs-sm);
  color: var(--ink-2);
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
  .toolbar-hint {
    display: none;
  }
}
</style>
