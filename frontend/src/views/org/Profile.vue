<template>
  <div class="wrap">
    <PageHeader title="组织信息" subtitle="这些信息会随项目一起展示给捐赠人，请保持与登记证件一致">
      <el-button :disabled="!dirty" @click="reset">放弃修改</el-button>
      <el-button type="primary" :loading="saving" :disabled="!dirty" @click="submit">保存</el-button>
    </PageHeader>

    <div class="grid">
      <section class="card card-pad">
        <h2 class="sec-title">组织资料</h2>

        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" class="form">
          <el-form-item label="组织名称" prop="orgName">
            <el-input v-model="form.orgName" maxlength="100" show-word-limit placeholder="与登记证书上的名称一致" />
          </el-form-item>

          <el-form-item label="统一社会信用代码" prop="orgLicense">
            <el-input v-model="form.orgLicense" maxlength="50" placeholder="18 位大写字母或数字，例如 53530000MJY1234567" />
            <p class="field-tip">用于捐赠人核对组织资质，选填但建议填写。</p>
          </el-form-item>

          <el-form-item label="组织简介" prop="orgIntro">
            <el-input
              v-model="form.orgIntro"
              type="textarea"
              :rows="4"
              maxlength="1000"
              show-word-limit
              placeholder="一段话说清组织做什么、做了多久、覆盖哪些地区"
            />
          </el-form-item>

          <div class="row">
            <el-form-item label="联系人昵称" prop="nickname" class="row-item">
              <el-input v-model="form.nickname" maxlength="50" placeholder="展示在后台与你提交的记录上" />
            </el-form-item>
            <el-form-item label="联系邮箱" prop="email" class="row-item">
              <el-input v-model="form.email" maxlength="100" placeholder="用于接收审核结果通知" />
            </el-form-item>
          </div>
        </el-form>

        <p v-if="dirty" class="dirty-hint">有未保存的修改</p>
      </section>

      <div class="side">
        <section class="card card-pad">
          <h2 class="sec-title">账号信息</h2>
          <div class="kv">
            <span>登录账号</span>
            <span class="mono">{{ user?.username || '—' }}</span>
          </div>
          <div class="kv">
            <span>账号角色</span>
            <span>{{ roleLabel }}</span>
          </div>
          <div class="kv">
            <span>账号 ID</span>
            <span class="num">{{ user?.id ?? '—' }}</span>
          </div>
          <div class="kv">
            <span>可修改项</span>
            <span>组织资料、昵称、邮箱</span>
          </div>
          <p class="tip">
            账号角色与登录名由平台管理员分配，组织端不能自行修改。忘记密码请走登录页的找回流程。
          </p>
        </section>

        <section class="card card-pad notice">
          <h2 class="sec-title">修改会怎样生效</h2>
          <ul class="notice-list">
            <li>组织名称与简介会立即更新到项目详情页、资金流向页的「发起组织」位置。</li>
            <li>已经上链的存证无法修改：链上记录的是当时的摘要，改了资料也不会影响历史记录的有效性。</li>
            <li>信用代码一旦填写，建议与项目材料保持一致，避免捐赠人核对时对不上。</li>
          </ul>
        </section>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import { updateProfile } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'
import { ROLE_LABEL } from '@/utils/constants'

const auth = useAuthStore()

const formRef = ref(null)
const saving = ref(false)
const user = computed(() => auth.user)

const blank = { orgName: '', orgLicense: '', orgIntro: '', nickname: '', email: '' }
const form = reactive({ ...blank })
/** 保存成功后的快照，用于判断是否有未保存修改 */
const saved = ref({ ...blank })

const rules = {
  orgName: [
    { required: true, message: '请填写组织名称', trigger: 'blur' },
    { max: 100, message: '组织名称最长 100 字', trigger: 'blur' }
  ],
  orgLicense: [
    {
      // 统一社会信用代码固定 18 位（数字 + 大写字母），不做更细的校验位计算
      pattern: /^[0-9A-Z]{18}$/,
      message: '统一社会信用代码为 18 位大写字母或数字',
      trigger: 'blur'
    }
  ],
  nickname: [{ required: true, message: '请填写联系人昵称', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }]
}

const roleLabel = computed(() => ROLE_LABEL[user.value?.roleCode] || user.value?.roleCode || '—')

const dirty = computed(() =>
  Object.keys(blank).some((k) => (form[k] || '') !== (saved.value[k] || ''))
)

function fill() {
  const u = user.value || {}
  const next = {
    orgName: u.orgName || '',
    orgLicense: u.orgLicense || '',
    orgIntro: u.orgIntro || '',
    nickname: u.nickname || '',
    email: u.email || ''
  }
  Object.assign(form, next)
  saved.value = { ...next }
}

function reset() {
  fill()
  formRef.value?.clearValidate()
}

async function submit() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }

  saving.value = true
  try {
    // 只提交本页字段：后端按 null 忽略，不存在「顺手改掉别的字段」的可能
    await updateProfile({
      orgName: form.orgName.trim(),
      orgLicense: form.orgLicense.trim(),
      orgIntro: form.orgIntro.trim(),
      nickname: form.nickname.trim(),
      email: form.email.trim()
    })
    await auth.refreshMe()
    fill()
    ElMessage.success('组织信息已更新')
  } catch {
    /* 错误提示由请求层统一弹出 */
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  // 进页面先拉一次：切账号或别处改过资料时，本地缓存可能是旧的
  try {
    await auth.refreshMe()
  } catch {
    /* 失败则用本地缓存渲染 */
  }
  fill()
})
</script>

<style scoped>
.wrap {
  width: 100%;
  max-width: 1080px;
}

.grid {
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) minmax(0, 1fr);
  gap: var(--sp-4);
  align-items: start;
}

.sec-title {
  font-size: var(--fs-sm);
  font-weight: 600;
  color: var(--ink);
  margin-bottom: var(--sp-4);
}

.form :deep(.el-form-item) {
  margin-bottom: var(--sp-4);
}

.row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: var(--sp-4);
}

.row-item {
  min-width: 0;
}

.field-tip {
  margin-top: 4px;
  font-size: 11px;
  line-height: 1.7;
  color: var(--slate-400);
}

.dirty-hint {
  margin-top: var(--sp-2);
  font-size: var(--fs-xs);
  color: var(--warn-text);
}

.side {
  display: flex;
  flex-direction: column;
  gap: var(--sp-4);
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
  word-break: break-all;
}

.tip {
  margin-top: var(--sp-3);
  font-size: 11px;
  line-height: 1.8;
  color: var(--slate-400);
}

.notice-list {
  margin: 0;
  padding-left: 16px;
  list-style: disc;
}

.notice-list li {
  margin-bottom: 8px;
  font-size: var(--fs-xs);
  line-height: 1.8;
  color: var(--slate-600);
}

.notice-list li:last-child {
  margin-bottom: 0;
}

@media (max-width: 980px) {
  .grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .row {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
