<template>
  <div class="wrap">
    <PageHeader title="操作日志" subtitle="只追加、不可修改，用于事后追查谁在什么时候做了什么">
      <el-button :loading="loading" @click="load">刷新</el-button>
    </PageHeader>

    <div class="toolbar">
      <el-select v-model="action" placeholder="全部动作" clearable filterable class="picker" @change="reload">
        <el-option v-for="a in ACTIONS" :key="a.value" :label="a.label" :value="a.value" />
      </el-select>

      <el-select v-model="success" placeholder="全部结果" clearable class="picker narrow" @change="reload">
        <el-option label="成功" value="true" />
        <el-option label="失败" value="false" />
      </el-select>

      <el-input
        v-model="username"
        placeholder="搜索操作人"
        clearable
        class="search"
        @keyup.enter="reload"
        @clear="reload"
      >
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
    </div>

    <section v-loading="loading" class="card table-card">
      <el-table v-if="list.length" :data="list" row-key="id" class="table">
        <el-table-column type="expand">
          <template #default="{ row }">
            <div class="detail">
              <div class="detail-row">
                <span class="d-label">请求编号</span>
                <span class="mono">{{ row.requestId || '—' }}</span>
              </div>
              <div class="detail-row">
                <span class="d-label">资源主键</span>
                <span class="mono">{{ row.resourceId ?? '—' }}</span>
              </div>
              <div class="detail-row">
                <span class="d-label">请求方法</span>
                <span class="mono">{{ row.httpMethod || '—' }}</span>
              </div>
              <div class="detail-row">
                <span class="d-label">来源 IP</span>
                <span class="mono">{{ row.ip || '—' }}</span>
              </div>
              <div class="detail-row">
                <span class="d-label">资源类型</span>
                <span class="mono">{{ row.resourceType || '—' }}</span>
              </div>
              <div class="detail-row">
                <span class="d-label">来源 IP</span>
                <span class="mono">{{ row.ip || '—' }}</span>
              </div>
              <div class="detail-row">
                <span class="d-label">资源类型</span>
                <span class="mono">{{ row.resourceType || '—' }}</span>
              </div>
              <div class="detail-row full">
                <span class="d-label">参数摘要</span>
                <span class="mono">{{ row.detail || '—' }}</span>
              </div>
              <p class="detail-tip">
                密码、token、证件号等敏感参数在落库前已替换为 ***。
              </p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="时间" width="150">
          <template #default="{ row }">
            <span class="small">{{ formatDateTime(row.createdAt, 'YYYY-MM-DD HH:mm:ss') }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作人" width="130">
          <template #default="{ row }">
            <div class="cell-main">
              <p class="who">{{ row.username || '匿名' }}</p>
              <p class="role">{{ roleLabel(row.roleCode) }}</p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="动作" width="150">
          <template #default="{ row }">
            <div class="cell-main">
              <p class="action">{{ actionLabel(row.action) }}</p>
              <p class="action-code mono">{{ row.action }}</p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="接口" min-width="180">
          <template #default="{ row }">
            <span class="path mono" :title="row.path">{{ row.path }}</span>
          </template>
        </el-table-column>

        <el-table-column label="IP" width="120">
          <template #default="{ row }">
            <span class="mono small">{{ row.ip || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="结果" width="110">
          <template #default="{ row }">
            <div class="result">
              <StatusTag
                :label="row.success ? '成功' : '失败'"
                :tone="row.success ? 'ok' : 'crit'"
                size="small"
              />
              <span v-if="!row.success && row.errorCode" class="err">{{ row.errorCode }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="耗时" width="80" align="right">
          <template #default="{ row }">
            <span class="num small" :class="{ slow: row.costMs > 1000 }">{{ row.costMs }} ms</span>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else-if="!loading"
        title="没有符合条件的日志"
        :desc="hasFilter ? '换一个动作、结果或操作人试试。' : '还没有产生任何写操作记录。'"
      >
        <el-button v-if="hasFilter" @click="reset">清除筛选</el-button>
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
      日志写入使用独立事务：业务失败也会留下记录（结果=失败，带错误码）；
      审计写自己失败只告警，不会回滚已经成功的业务操作。
    </p>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import PageHeader from '@/components/PageHeader.vue'
import StatusTag from '@/components/StatusTag.vue'
import EmptyState from '@/components/EmptyState.vue'
import { fetchOperationLogs } from '@/api/sys'
import { ROLE_LABEL } from '@/utils/constants'
import { formatDateTime } from '@/utils/datetime'

/**
 * 动作字典。后端 @AuditLog 标注的 20 个写接口都在这里，
 * 没列出的历史值会直接显示原始代码，不会被吞掉。
 */
const ACTIONS = [
  { value: 'USER_REGISTER', label: '用户注册' },
  { value: 'USER_LOGIN', label: '用户登录' },
  { value: 'USER_CREATE', label: '创建组织账号' },
  { value: 'USER_STATUS_CHANGE', label: '启用/禁用账号' },
  { value: 'USER_ROLE_CHANGE', label: '调整角色' },
  { value: 'USER_PASSWORD_RESET', label: '重置密码' },
  { value: 'PROFILE_UPDATE', label: '修改资料' },
  { value: 'PASSWORD_CHANGE', label: '修改密码' },
  { value: 'PROJECT_CREATE', label: '创建项目' },
  { value: 'PROJECT_UPDATE', label: '编辑项目' },
  { value: 'PROJECT_SUBMIT', label: '提交审核' },
  { value: 'PROJECT_DELETE', label: '删除草稿' },
  { value: 'PROJECT_REVIEW', label: '审核项目' },
  { value: 'PROGRESS_PUBLISH', label: '发布进度' },
  { value: 'DONATION_CREATE', label: '创建捐赠' },
  { value: 'EXPENSE_CREATE', label: '提交支出' },
  { value: 'EXPENSE_REVIEW', label: '审核支出' },
  { value: 'EXPENSE_REVERSAL', label: '发起冲销' },
  { value: 'FILE_UPLOAD', label: '上传文件' },
  { value: 'CHAIN_TASK_RETRY', label: '重推上链任务' }
]

const ACTION_LABEL = Object.fromEntries(ACTIONS.map((a) => [a.value, a.label]))

const list = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 20
const action = ref('')
const success = ref('')
const username = ref('')
const loading = ref(true)

const hasFilter = computed(() => Boolean(action.value || success.value || username.value))
const actionLabel = (code) => ACTION_LABEL[code] || code || '—'
const roleLabel = (code) => ROLE_LABEL[code] || (code || '—')

async function load() {
  loading.value = true
  try {
    const data = await fetchOperationLogs({
      page: page.value,
      pageSize,
      action: action.value || undefined,
      success: success.value === '' ? undefined : success.value,
      username: username.value.trim() || undefined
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

function onPage(p) {
  page.value = p
  load()
}

function reset() {
  action.value = ''
  success.value = ''
  username.value = ''
  reload()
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
  gap: 8px;
  margin-bottom: var(--sp-4);
  flex-wrap: wrap;
}

.picker {
  width: 200px;
}

.picker.narrow {
  width: 140px;
}

.search {
  width: 240px;
}

.table-card {
  padding: var(--sp-2) var(--sp-4) var(--sp-2);
}

.who {
  font-size: var(--fs-sm);
  color: var(--ink);
  font-weight: 500;
}

.role {
  margin-top: 2px;
  font-size: 11px;
  color: var(--slate-400);
}

.action {
  font-size: var(--fs-xs);
  color: var(--ink-2);
}

.action-code {
  margin-top: 2px;
  font-size: 11px;
  color: var(--slate-400);
}

.path {
  display: block;
  font-size: 11px;
  color: var(--slate-500);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.result {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.err {
  font-size: 11px;
  color: var(--crit-text);
}

.slow {
  color: var(--warn-text);
}

.detail {
  padding: var(--sp-3) var(--sp-4);
  background: var(--slate-50);
  border-radius: var(--r-md);
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px 20px;
}

.detail-row {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.detail-row.full {
  grid-column: 1 / -1;
}

.d-label {
  font-size: 11px;
  color: var(--slate-400);
}

.detail-row > :last-child {
  font-size: var(--fs-xs);
  color: var(--ink-2);
  word-break: break-all;
}

.detail-tip {
  grid-column: 1 / -1;
  margin-top: 4px;
  font-size: 11px;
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

@media (max-width: 900px) {
  .picker,
  .picker.narrow,
  .search {
    width: 100%;
  }

  .detail {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
