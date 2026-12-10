<template>
  <div class="wrap">
    <PageHeader title="我的项目" subtitle="草稿需提交审核并完成链上存证后，才会对外募捐">
      <el-button type="primary" @click="goCreate">
        <el-icon :size="14" style="margin-right: 4px"><Plus /></el-icon>
        新建项目
      </el-button>
    </PageHeader>

    <!-- 筛选：状态 + 关键词。状态筛选走服务端（API-25 status 参数），不是本地过滤 -->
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
        <el-table-column label="项目" min-width="300">
          <template #default="{ row }">
            <div class="proj">
              <p class="proj-title">{{ row.title }}</p>
              <p class="proj-meta">
                <span class="mono">{{ row.projectNo }}</span>
                <span class="sep">·</span>
                <span>{{ categoryLabel(row.categoryCode) }}</span>
              </p>
              <p v-if="row.status === 'REJECTED' && row.reviewRemark" class="reject">
                驳回原因：{{ row.reviewRemark }}
              </p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <StatusTag :code="row.status" />
          </template>
        </el-table-column>

        <el-table-column label="目标金额" width="130" align="right">
          <template #default="{ row }">
            <MoneyText :value="row.targetAmount" size="sm" />
          </template>
        </el-table-column>

        <el-table-column label="已筹 / 进度" width="190">
          <template #default="{ row }">
            <div class="raised">
              <MoneyText :value="row.raisedAmount" size="sm" />
              <div class="bar-row">
                <div class="bar">
                  <div class="bar-inner" :style="{ width: `${percentOf(row)}%` }" />
                </div>
                <span class="pct num">{{ percentOf(row) }}%</span>
              </div>
            </div>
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

        <el-table-column label="操作" width="230" align="right">
          <template #default="{ row }">
            <div class="ops">
              <el-button v-if="canEdit(row)" link type="primary" @click="goEdit(row)">编辑</el-button>
              <el-button v-if="canSubmit(row)" link type="primary" @click="onSubmit(row)">提交审核</el-button>
              <el-button v-if="row.status === 'PUBLISHED'" link type="primary" @click="openProgress(row)">
                发进度
              </el-button>
              <el-button v-if="canView(row)" link @click="goPublic(row)">前台查看</el-button>
              <el-button v-if="row.status === 'DRAFT'" link type="danger" @click="onDelete(row)">删除</el-button>
              <span v-if="row.status === 'PENDING_REVIEW'" class="ops-hint">审核中，暂不可操作</span>
              <span v-if="row.status === 'PUBLISHING'" class="ops-hint">正在上链，请稍候</span>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else-if="!loading"
        :title="status || keyword ? '没有符合条件的项目' : '还没有创建项目'"
        :desc="status || keyword ? '换一个状态或关键词试试。' : '项目创建后先保存为草稿，材料齐全再提交审核。'"
      >
        <el-button v-if="status || keyword" @click="reset">清除筛选</el-button>
        <el-button v-else type="primary" @click="goCreate">新建第一个项目</el-button>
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

    <!-- 发布执行进度（F-PJ-09）：只有已发布/已结束项目可发 -->
    <el-dialog v-model="progressVisible" title="发布执行进度" width="480px">
      <el-form ref="progressFormRef" :model="progressForm" :rules="progressRules" label-position="top">
        <el-form-item label="进度标题" prop="title">
          <el-input v-model="progressForm.title" maxlength="100" show-word-limit placeholder="例如：首批物资已发放" />
        </el-form-item>
        <el-form-item label="进度详情" prop="content">
          <el-input
            v-model="progressForm.content"
            type="textarea"
            :rows="4"
            maxlength="2000"
            show-word-limit
            placeholder="做了什么、覆盖多少人、有哪些凭证"
          />
        </el-form-item>
        <el-form-item label="整体进度（可选）">
          <el-slider v-model="progressForm.progressPercent" :step="5" show-stops :format-tooltip="(v) => `${v}%`" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="progressVisible = false">取消</el-button>
        <el-button type="primary" :loading="progressSubmitting" @click="submitProgress">发布</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import StatusTag from '@/components/StatusTag.vue'
import MoneyText from '@/components/MoneyText.vue'
import EmptyState from '@/components/EmptyState.vue'
import { deleteProject, fetchOrgProjects, publishProgress, submitProject } from '@/api/org'
import { calcProgress } from '@/utils/money'
import { PROJECT_CATEGORY, PROJECT_STATUS } from '@/utils/constants'
import { formatDate } from '@/utils/datetime'

const router = useRouter()

const statusFilters = [
  { value: '', label: '全部' },
  ...Object.entries(PROJECT_STATUS).map(([value, meta]) => ({ value, label: meta.label }))
]

const list = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const status = ref('')
const keyword = ref('')
const loading = ref(true)

const progressVisible = ref(false)
const progressSubmitting = ref(false)
const progressFormRef = ref(null)
const progressTarget = ref('')
const progressForm = reactive({ title: '', content: '', progressPercent: 0 })
const progressRules = {
  title: [{ required: true, message: '请填写进度标题', trigger: 'blur' }],
  content: [{ required: true, message: '请填写进度详情', trigger: 'blur' }]
}

const categoryLabel = (code) => PROJECT_CATEGORY[code] || '其他公益'
const percentOf = (row) => Math.round(calcProgress(row.raisedAmount, row.targetAmount) * 100)
const canEdit = (row) => ['DRAFT', 'REJECTED'].includes(row.status)
const canSubmit = (row) => ['DRAFT', 'REJECTED'].includes(row.status)
const canView = (row) => ['PUBLISHED', 'CLOSED'].includes(row.status)

async function load() {
  loading.value = true
  try {
    const data = await fetchOrgProjects({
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
  keyword.value = ''
  reload()
}

function goCreate() {
  router.push({ name: 'org-project-new' })
}

function goEdit(row) {
  router.push({ name: 'org-project-edit', params: { projectNo: row.projectNo } })
}

function goPublic(row) {
  router.push({ name: 'project-detail', params: { projectNo: row.projectNo } })
}

async function onSubmit(row) {
  try {
    await ElMessageBox.confirm(
      `提交后项目进入平台审核，审核期间不可编辑。确定提交「${row.title}」？`,
      '提交审核？',
      { confirmButtonText: '提交审核', cancelButtonText: '再改改', customClass: 'cc-confirm' }
    )
  } catch {
    return
  }
  try {
    await submitProject(row.projectNo)
    ElMessage.success('已提交审核，请等待平台核验')
    load()
  } catch {
    /* 错误提示由请求层统一弹出 */
  }
}

async function onDelete(row) {
  try {
    await ElMessageBox.confirm(
      '删除后草稿无法恢复，仅草稿状态可删除。确定删除？',
      '删除草稿？',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  try {
    await deleteProject(row.projectNo)
    ElMessage.success('草稿已删除')
    // 删掉当前页最后一条时回退一页，避免停在空页
    if (list.value.length === 1 && page.value > 1) page.value -= 1
    load()
  } catch {
    /* 已提示 */
  }
}

function openProgress(row) {
  progressTarget.value = row.projectNo
  progressForm.title = ''
  progressForm.content = ''
  progressForm.progressPercent = 0
  progressVisible.value = true
}

async function submitProgress() {
  if (!progressFormRef.value) return
  try {
    await progressFormRef.value.validate()
  } catch {
    return
  }
  progressSubmitting.value = true
  try {
    await publishProgress(progressTarget.value, {
      title: progressForm.title.trim(),
      content: progressForm.content.trim(),
      progressPercent: progressForm.progressPercent
    })
    ElMessage.success('进度已发布，前台项目页可见')
    progressVisible.value = false
  } catch {
    /* 已提示 */
  } finally {
    progressSubmitting.value = false
  }
}

onMounted(load)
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

.search {
  width: 240px;
}

.table-card {
  padding: var(--sp-2) var(--sp-4) var(--sp-2);
}

.proj-title {
  font-size: var(--fs-sm);
  font-weight: 600;
  color: var(--ink);
  line-height: 1.5;
}

.proj-meta {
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

.raised {
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.bar-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 34px;
  align-items: center;
  gap: 8px;
}

.bar {
  height: 5px;
  border-radius: var(--r-pill);
  background: var(--slate-100);
  overflow: hidden;
}

.bar-inner {
  height: 100%;
  background: var(--slate-500);
  border-radius: var(--r-pill);
}

.pct {
  font-size: 11px;
  color: var(--slate-500);
  text-align: right;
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

@media (max-width: 720px) {
  .search {
    width: 100%;
  }
}
</style>
