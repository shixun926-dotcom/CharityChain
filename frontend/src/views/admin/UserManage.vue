<template>
  <div class="wrap">
    <PageHeader title="用户管理" subtitle="组织账号由系统管理员开通；管理员账号不通过创建接口产生">
      <el-button type="primary" @click="openCreate">
        <el-icon :size="14" style="margin-right: 4px"><Plus /></el-icon>
        新建组织账号
      </el-button>
    </PageHeader>

    <div class="toolbar">
      <div class="chips" role="tablist">
        <button
          v-for="c in roleFilters"
          :key="c.value"
          type="button"
          class="chip"
          :class="{ 'is-active': roleCode === c.value }"
          @click="onRole(c.value)"
        >
          {{ c.label }}
        </button>
      </div>

      <div class="toolbar-right">
        <el-select v-model="status" placeholder="全部状态" clearable class="status-picker" @change="reload">
          <el-option label="启用" value="1" />
          <el-option label="禁用" value="0" />
        </el-select>
        <el-input
          v-model="keyword"
          placeholder="搜索账号 / 昵称 / 组织"
          clearable
          class="search"
          @keyup.enter="reload"
          @clear="reload"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>
    </div>

    <section v-loading="loading" class="card table-card">
      <el-table v-if="list.length" :data="list" row-key="id" class="table">
        <el-table-column label="账号" min-width="250">
          <template #default="{ row }">
            <div class="cell-main">
              <p class="title">
                {{ row.nickname || row.username }}
                <span v-if="row.id === myId" class="self">本人</span>
              </p>
              <p class="meta">
                <span class="mono">{{ row.username }}</span>
                <span v-if="row.orgName" class="sep">·</span>
                <span v-if="row.orgName">{{ row.orgName }}</span>
                <span v-else-if="row.email" class="sep">·</span>
                <span v-if="!row.orgName && row.email">{{ row.email }}</span>
                <span v-if="row.loginFailCnt > 0" class="fail">失败 {{ row.loginFailCnt }} 次</span>
              </p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="角色" width="110">
          <template #default="{ row }">
            <StatusTag :label="roleLabel(row.roleCode)" tone="gray" size="small" />
          </template>
        </el-table-column>

        <el-table-column label="状态" width="130">
          <template #default="{ row }">
            <div class="state">
              <StatusTag
                :label="row.status === 1 ? '启用' : '已禁用'"
                :tone="row.status === 1 ? 'ok' : 'crit'"
                size="small"
              />
              <span v-if="row.lockedUntil" class="lock">已锁定</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="最近登录" width="130">
          <template #default="{ row }">
            <span class="muted small">{{ row.lastLoginAt ? formatDateTime(row.lastLoginAt) : '从未登录' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="196" align="right">
          <template #default="{ row }">
            <div class="ops">
              <template v-if="row.id !== myId">
                <el-button link type="primary" @click="openRole(row)">改角色</el-button>
                <el-button link @click="openReset(row)">重置密码</el-button>
                <el-button
                  link
                  :type="row.status === 1 ? 'danger' : 'primary'"
                  @click="toggleStatus(row)"
                >
                  {{ row.status === 1 ? '禁用' : '启用' }}
                </el-button>
              </template>
              <span v-else class="ops-hint">不能操作自己</span>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <EmptyState
        v-else-if="!loading"
        title="没有符合条件的账号"
        desc="换一个角色、状态或关键词试试。"
      >
        <el-button v-if="roleCode || status || keyword" @click="reset">清除筛选</el-button>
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

    <!-- 新建组织账号 -->
    <el-dialog v-model="createVisible" title="新建组织账号" width="520px">
      <el-form ref="createRef" :model="createForm" :rules="createRules" label-position="top">
        <div class="two-col">
          <el-form-item label="登录账号" prop="username">
            <el-input v-model="createForm.username" maxlength="50" placeholder="字母/数字/下划线，4~50 位" />
          </el-form-item>
          <el-form-item label="初始密码" prop="password">
            <el-input v-model="createForm.password" maxlength="64" show-password placeholder="至少 8 位" />
          </el-form-item>
        </div>
        <div class="two-col">
          <el-form-item label="组织名称" prop="orgName">
            <el-input v-model="createForm.orgName" maxlength="100" placeholder="展示在项目页" />
          </el-form-item>
          <el-form-item label="联系人 / 昵称" prop="nickname">
            <el-input v-model="createForm.nickname" maxlength="50" placeholder="用于后台显示" />
          </el-form-item>
        </div>
        <el-form-item label="统一社会信用代码（可选）">
          <el-input v-model="createForm.orgLicense" maxlength="50" placeholder="18 位信用代码" />
        </el-form-item>
        <el-form-item label="组织简介（可选）">
          <el-input
            v-model="createForm.orgIntro"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            placeholder="主要做什么、覆盖哪个地区"
          />
        </el-form-item>
        <el-form-item label="邮箱（可选）">
          <el-input v-model="createForm.email" maxlength="100" placeholder="用于接收平台通知" />
        </el-form-item>
        <p class="form-tip">
          该接口只能创建公益组织账号。管理员账号需要直接操作数据库或走运维流程，
          避免通过接口提权。
        </p>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="acting" @click="doCreate">创建</el-button>
      </template>
    </el-dialog>

    <!-- 改角色 -->
    <el-dialog v-model="roleVisible" title="调整角色" width="440px">
      <p class="dialog-line">
        {{ target?.nickname || target?.username }} 当前角色：
        <b>{{ roleLabel(target?.roleCode) }}</b>
      </p>
      <el-select v-model="newRole" style="width: 100%">
        <el-option v-for="r in roleOptions" :key="r.value" :label="r.label" :value="r.value" />
      </el-select>
      <p class="dialog-warn">
        改角色会立即影响该账号能访问的接口。把普通用户提升为组织账号前，
        请先在现实中完成资质核验。
      </p>
      <template #footer>
        <el-button @click="roleVisible = false">取消</el-button>
        <el-button type="primary" :loading="acting" @click="doChangeRole">保存</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码 -->
    <el-dialog v-model="resetVisible" title="重置密码" width="440px">
      <p class="dialog-line">
        为 {{ target?.nickname || target?.username }} 设置新密码，同时会解除锁定与失败计数。
      </p>
      <el-form label-position="top">
        <el-form-item label="新密码" required>
          <el-input v-model="newPassword" maxlength="64" show-password placeholder="8~64 位" />
        </el-form-item>
      </el-form>
      <p class="dialog-warn">重置后请通过安全渠道告知本人，不要写在聊天记录或工单里。</p>
      <template #footer>
        <el-button @click="resetVisible = false">取消</el-button>
        <el-button type="primary" :loading="acting" @click="doReset">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import StatusTag from '@/components/StatusTag.vue'
import EmptyState from '@/components/EmptyState.vue'
import {
  changeUserRole,
  changeUserStatus,
  createOrgAccount,
  fetchUsers,
  resetUserPassword
} from '@/api/sys'
import { ROLE, ROLE_LABEL } from '@/utils/constants'
import { useAuthStore } from '@/stores/auth'
import { formatDateTime } from '@/utils/datetime'

const auth = useAuthStore()

const roleFilters = [
  { value: '', label: '全部' },
  { value: ROLE.USER, label: ROLE_LABEL.USER },
  { value: ROLE.ORG, label: ROLE_LABEL.ORG },
  { value: ROLE.PLATFORM_ADMIN, label: ROLE_LABEL.PLATFORM_ADMIN },
  { value: ROLE.SYS_ADMIN, label: ROLE_LABEL.SYS_ADMIN }
]

const roleOptions = roleFilters.filter((r) => r.value)

const list = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const roleCode = ref('')
const status = ref('')
const keyword = ref('')
const loading = ref(true)
const myId = ref(null)

const createVisible = ref(false)
const roleVisible = ref(false)
const resetVisible = ref(false)
const acting = ref(false)
const target = ref(null)
const newRole = ref('')
const newPassword = ref('')
const createRef = ref(null)

const createForm = reactive({
  username: '',
  password: '',
  orgName: '',
  nickname: '',
  orgLicense: '',
  orgIntro: '',
  email: ''
})

const createRules = {
  username: [
    { required: true, message: '请输入登录账号', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]{4,50}$/, message: '只能包含字母、数字、下划线，长度 4~50', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    { min: 8, max: 64, message: '密码长度必须在 8~64 之间', trigger: 'blur' }
  ],
  orgName: [{ required: true, message: '请输入组织名称', trigger: 'blur' }],
  nickname: [{ required: true, message: '请输入联系人或昵称', trigger: 'blur' }]
}

const roleLabel = (code) => ROLE_LABEL[code] || code || '—'

async function load() {
  loading.value = true
  try {
    const data = await fetchUsers({
      page: page.value,
      pageSize,
      roleCode: roleCode.value || undefined,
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

function onRole(value) {
  roleCode.value = value
  reload()
}

function onPage(p) {
  page.value = p
  load()
}

function reset() {
  roleCode.value = ''
  status.value = ''
  keyword.value = ''
  reload()
}

function openCreate() {
  Object.assign(createForm, {
    username: '',
    password: '',
    orgName: '',
    nickname: '',
    orgLicense: '',
    orgIntro: '',
    email: ''
  })
  createVisible.value = true
}

async function doCreate() {
  const valid = await createRef.value?.validate().catch(() => false)
  if (!valid) return
  acting.value = true
  try {
    await createOrgAccount({
      username: createForm.username.trim(),
      password: createForm.password,
      nickname: createForm.nickname.trim(),
      orgName: createForm.orgName.trim(),
      orgLicense: createForm.orgLicense.trim() || undefined,
      orgIntro: createForm.orgIntro.trim() || undefined,
      email: createForm.email.trim() || undefined
    })
    ElMessage.success('组织账号已创建')
    createVisible.value = false
    reload()
  } catch {
    /* 已提示 */
  } finally {
    acting.value = false
  }
}

async function toggleStatus(row) {
  const next = row.status === 1 ? '0' : '1'
  const verb = next === '1' ? '启用' : '禁用'
  try {
    await ElMessageBox.confirm(
      next === '1'
        ? `启用后 ${row.username} 可以重新登录并访问授权接口。`
        : `禁用后 ${row.username} 立即无法登录，已签发的 token 会在下次校验时失效。`,
      `确认${verb}该账号？`,
      { confirmButtonText: verb, cancelButtonText: '取消', type: next === '1' ? 'info' : 'warning' }
    )
  } catch {
    return
  }
  try {
    await changeUserStatus(row.id, next)
    ElMessage.success(`已${verb}`)
    load()
  } catch {
    /* 已提示 */
  }
}

function openRole(row) {
  target.value = row
  newRole.value = row.roleCode
  roleVisible.value = true
}

async function doChangeRole() {
  if (!newRole.value) return
  acting.value = true
  try {
    await changeUserRole(target.value.id, newRole.value)
    ElMessage.success('角色已调整')
    roleVisible.value = false
    load()
  } catch {
    /* 已提示 */
  } finally {
    acting.value = false
  }
}

function openReset(row) {
  target.value = row
  newPassword.value = ''
  resetVisible.value = true
}

async function doReset() {
  if (newPassword.value.length < 8) {
    ElMessage.warning('密码至少 8 位')
    return
  }
  acting.value = true
  try {
    await resetUserPassword(target.value.id, newPassword.value)
    ElMessage.success('密码已重置，锁定状态已解除')
    resetVisible.value = false
    load()
  } catch {
    /* 已提示 */
  } finally {
    acting.value = false
  }
}

onMounted(() => {
  // 判断「不能操作自己」：auth.user 来自登录响应
  myId.value = auth.user?.id ?? null
  load()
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

.toolbar-right {
  display: flex;
  gap: 8px;
}

.status-picker {
  width: 130px;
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
}

.self {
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

.org {
  font-size: var(--fs-xs);
  color: var(--ink-2);
}

.state {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: nowrap;
}

.lock {
  font-size: 11px;
  color: var(--crit-text);
  /* 不折行：否则「已锁定」会被压成竖排两行 */
  white-space: nowrap;
}

.fail {
  margin-left: 6px;
  font-size: 11px;
  color: var(--warn-text);
  white-space: nowrap;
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

.two-col {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: var(--sp-3);
}

.form-tip {
  font-size: var(--fs-xs);
  line-height: 1.7;
  color: var(--slate-400);
}

.dialog-line {
  margin-bottom: var(--sp-3);
  font-size: var(--fs-sm);
  color: var(--ink-2);
  line-height: 1.7;
}

.dialog-warn {
  margin-top: var(--sp-3);
  padding: 9px 12px;
  background: var(--warn-bg);
  border-radius: var(--r-sm);
  font-size: var(--fs-xs);
  line-height: 1.7;
  color: var(--warn-text);
}

@media (max-width: 720px) {
  .search,
  .status-picker {
    width: 100%;
  }

  .two-col {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
