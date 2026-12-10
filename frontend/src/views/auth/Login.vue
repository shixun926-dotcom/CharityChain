<template>
  <div class="login">
    <!-- 品牌侧：深色渐变 + 同色系光晕（规范 §4.2），不叠异色 -->
    <aside class="brand-side">
      <router-link to="/" class="logo">
        <span class="logo-mark" />
        <span class="logo-text">善链</span>
        <span class="logo-en">CharityChain</span>
      </router-link>

      <div class="brand-body">
        <h2 class="brand-title">让每一份善意<br />都有一张回执</h2>
        <p class="brand-desc">
          捐赠、拨付、采购、验收，全流程写入区块链。任何人凭单号即可核验记录是否被修改。
        </p>

        <ul class="brand-points">
          <li v-for="p in points" :key="p.title">
            <span class="p-dot" />
            <div>
              <p class="p-title">{{ p.title }}</p>
              <p class="p-desc">{{ p.desc }}</p>
            </div>
          </li>
        </ul>
      </div>

      <p class="brand-foot">演示环境 · 数据仅用于教学展示</p>
    </aside>

    <!-- 表单侧 -->
    <main class="form-side">
      <div class="form-wrap">
        <h1 class="form-title">登录善链</h1>
        <p class="form-sub">使用平台账号登录，或从下方选择一个演示身份</p>

        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" class="form" @submit.prevent="onSubmit">
          <el-form-item label="账号" prop="username">
            <el-input v-model="form.username" size="large" placeholder="邮箱或用户名" autocomplete="username">
              <template #prefix>
                <el-icon><User /></el-icon>
              </template>
            </el-input>
          </el-form-item>

          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              type="password"
              size="large"
              show-password
              placeholder="请输入密码"
              autocomplete="current-password"
              @keyup.enter="onSubmit"
            >
              <template #prefix>
                <el-icon><Lock /></el-icon>
              </template>
            </el-input>
          </el-form-item>

          <el-button type="primary" size="large" class="submit" :loading="loading" @click="onSubmit">
            登录
          </el-button>
        </el-form>

        <div class="demo">
          <p class="demo-label">演示账号（点击自动填充）</p>
          <div class="demo-list">
            <button v-for="d in demos" :key="d.username" type="button" class="demo-item" @click="fillDemo(d)">
              <span class="demo-role">{{ d.role }}</span>
              <span class="demo-mail">{{ d.username }}</span>
            </button>
          </div>
          <p class="demo-tip">统一密码：Demo@123456</p>
        </div>
      </div>
    </main>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const formRef = ref(null)
const loading = ref(false)

// 从注册页跳过来时带上账号，省一次输入
const form = reactive({ username: String(route.query.username || ''), password: '' })

const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const points = [
  { title: '记录不可篡改', desc: '合约不提供修改与删除方法，写入即固定' },
  { title: '摘要可重算', desc: '按固定字段重算摘要，与链上值逐位比对' },
  { title: '错误靠冲销', desc: '不修改历史，用冲销记录抵账，全程留痕' }
]

const demos = [
  { role: '捐赠人', username: 'donor@demo.com' },
  { role: '公益组织', username: 'org@demo.com' },
  { role: '平台管理员', username: 'admin@demo.com' }
]

function fillDemo(d) {
  form.username = d.username
  form.password = 'Demo@123456'
}

async function onSubmit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid || loading.value) return

  loading.value = true
  try {
    await auth.login({ username: form.username, password: form.password })
    ElMessage.success(`欢迎回来，${auth.nickname}`)

    const redirect = route.query.redirect
    if (redirect) {
      router.replace(String(redirect))
    } else if (auth.isOrg) {
      router.replace({ name: 'org-dashboard' })
    } else if (auth.isAdmin) {
      router.replace({ name: 'admin-dashboard' })
    } else {
      router.replace({ name: 'home' })
    }
  } catch {
    /* 提示已由请求层统一处理 */
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login {
  min-height: 100vh;
  display: grid;
  grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.1fr);
  background: var(--card);
}

/* ---------------- 品牌侧 ---------------- */
.brand-side {
  position: relative;
  padding: var(--sp-6) var(--sp-7);
  display: flex;
  flex-direction: column;
  background:
    radial-gradient(680px 420px at 88% -20%, rgba(100, 116, 139, 0.42), transparent 62%),
    radial-gradient(480px 340px at 0% 120%, rgba(71, 85, 105, 0.36), transparent 60%),
    linear-gradient(150deg, #0f172a 0%, #1e293b 52%, #0b1220 100%);
  overflow: hidden;
}

.logo {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.logo-mark {
  width: 10px;
  height: 10px;
  border-radius: 3px;
  background: var(--brand);
  align-self: center;
}

.logo-text {
  font-size: 17px;
  font-weight: 700;
  color: #f8fafc;
  letter-spacing: 1.2px;
}

.logo-en {
  font-size: 11px;
  color: var(--slate-500);
}

.brand-body {
  margin: auto 0;
  max-width: 420px;
}

.brand-title {
  font-size: 30px;
  line-height: 1.42;
  font-weight: 700;
  color: #f8fafc;
  letter-spacing: -0.4px;
}

.brand-desc {
  margin-top: var(--sp-4);
  font-size: var(--fs-sm);
  line-height: 1.85;
  color: var(--slate-300);
}

.brand-points {
  margin-top: var(--sp-6);
  display: flex;
  flex-direction: column;
  gap: var(--sp-4);
}

.brand-points li {
  display: flex;
  gap: 10px;
  align-items: flex-start;
}

.p-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--slate-500);
  margin-top: 8px;
  flex-shrink: 0;
}

.p-title {
  font-size: var(--fs-sm);
  font-weight: 500;
  color: var(--slate-100);
}

.p-desc {
  margin-top: 2px;
  font-size: var(--fs-xs);
  color: var(--slate-400);
  line-height: 1.6;
}

.brand-foot {
  font-size: 11px;
  color: var(--slate-400);
}

/* ---------------- 表单侧 ---------------- */
.form-side {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--sp-7) var(--sp-5);
}

.form-wrap {
  width: 100%;
  max-width: 368px;
}

.form-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--ink);
  letter-spacing: -0.3px;
}

.form-sub {
  margin-top: 6px;
  font-size: var(--fs-sm);
  color: var(--slate-500);
}

.form {
  margin-top: var(--sp-6);
}

.form :deep(.el-form-item) {
  margin-bottom: var(--sp-4);
}

.submit {
  width: 100%;
  margin-top: var(--sp-2);
}

.demo {
  margin-top: var(--sp-6);
  padding-top: var(--sp-5);
  border-top: 1px solid var(--line-2);
}

.demo-label {
  font-size: var(--fs-xs);
  color: var(--slate-500);
  margin-bottom: var(--sp-3);
}

.demo-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.demo-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-3);
  height: 38px;
  padding: 0 12px;
  border-radius: var(--r-md);
  border: 1px solid var(--line-2);
  background: var(--card);
  cursor: pointer;
  transition: all 0.16s ease;
}

.demo-item:hover {
  border-color: #cfd4df;
  background: var(--slate-50);
}

.demo-role {
  font-size: var(--fs-xs);
  color: var(--slate-600);
  font-weight: 500;
}

.demo-mail {
  font-size: 11px;
  color: var(--slate-400);
  font-family: var(--font-mono);
}

.demo-tip {
  margin-top: var(--sp-3);
  font-size: 11px;
  color: var(--slate-400);
}

@media (max-width: 900px) {
  .login {
    grid-template-columns: 1fr;
  }

  .brand-side {
    display: none;
  }
}
</style>
