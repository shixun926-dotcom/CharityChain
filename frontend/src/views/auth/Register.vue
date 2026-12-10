<template>
  <div class="register">
    <aside class="brand-side">
      <router-link to="/" class="logo">
        <span class="logo-mark" />
        <span class="logo-text">善链</span>
        <span class="logo-en">CharityChain</span>
      </router-link>

      <div class="brand-body">
        <h2 class="brand-title">捐出去的钱<br />你能一直看得见</h2>
        <p class="brand-desc">
          注册后每一笔捐赠都会生成链上存证。什么时候拨付、花在哪、谁签收，都能自己核。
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

    <main class="form-side">
      <div class="form-wrap">
        <h1 class="form-title">注册善链账号</h1>
        <p class="form-sub">公开注册仅开通捐赠人账号；公益组织账号由平台核验资质后开通</p>

        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          class="form"
          @submit.prevent="onSubmit"
        >
          <el-form-item label="账号" prop="username">
            <el-input v-model="form.username" size="large" placeholder="4~50 位字母、数字或下划线" autocomplete="username">
              <template #prefix><el-icon><User /></el-icon></template>
            </el-input>
          </el-form-item>

          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              type="password"
              size="large"
              show-password
              placeholder="8~64 位"
              autocomplete="new-password"
            >
              <template #prefix><el-icon><Lock /></el-icon></template>
            </el-input>
          </el-form-item>

          <el-form-item label="确认密码" prop="confirm">
            <el-input
              v-model="form.confirm"
              type="password"
              size="large"
              show-password
              placeholder="再输一次"
              autocomplete="new-password"
              @keyup.enter="onSubmit"
            >
              <template #prefix><el-icon><Lock /></el-icon></template>
            </el-input>
          </el-form-item>

          <div class="two-col">
            <el-form-item label="昵称（可选）" prop="nickname">
              <el-input v-model="form.nickname" size="large" maxlength="50" placeholder="展示在捐赠记录里" />
            </el-form-item>
            <el-form-item label="邮箱（可选）" prop="email">
              <el-input v-model="form.email" size="large" maxlength="100" placeholder="用于接收回执" />
            </el-form-item>
          </div>

          <el-button type="primary" size="large" class="submit" :loading="loading" @click="onSubmit">
            注册
          </el-button>
        </el-form>

        <p class="alt">
          已有账号？<router-link :to="{ name: 'login' }" class="alt-link">去登录</router-link>
        </p>
        <p class="note">
          注册不需要手机号，也不收集身份证。捐赠记录里的身份用派生地址表示，
          公开可知的只有「有人捐了多少」，不是「谁捐的」。
        </p>
      </div>
    </main>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { register } from '@/api/auth'

const router = useRouter()

const formRef = ref(null)
const loading = ref(false)

const form = reactive({
  username: '',
  password: '',
  confirm: '',
  nickname: '',
  email: ''
})

const points = [
  { title: '单号即回执', desc: '每个项目、每笔捐赠和支出都有独立单号，可凭单号核验' },
  { title: '拨付有据', desc: '支出需上传凭证并经平台审核，摘要写入链上' },
  { title: '可重算比对', desc: '按固定字段重算摘要，与链上值逐位比对，改一个字节就对不上' }
]

const rules = {
  username: [
    { required: true, message: '请输入账号', trigger: 'blur' },
    {
      pattern: /^[a-zA-Z0-9_]{4,50}$/,
      message: '只能包含字母、数字、下划线，长度 4~50',
      trigger: 'blur'
    }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 8, max: 64, message: '密码长度必须在 8~64 之间', trigger: 'blur' }
  ],
  confirm: [
    { required: true, message: '请再输入一次密码', trigger: 'blur' },
    {
      validator: (_, value, cb) => {
        if (value !== form.password) return cb(new Error('两次输入的密码不一致'))
        return cb()
      },
      trigger: 'blur'
    }
  ],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }]
}

async function onSubmit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid || loading.value) return

  loading.value = true
  try {
    await register({
      username: form.username.trim(),
      password: form.password,
      nickname: form.nickname.trim() || undefined,
      email: form.email.trim() || undefined
    })
    ElMessage.success('注册成功，请登录')
    // 把账号带到登录页，省一次输入
    router.replace({ name: 'login', query: { username: form.username.trim() } })
  } catch {
    /* 用户名已存在等错误已由请求层提示 */
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.register {
  min-height: 100vh;
  display: grid;
  grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.1fr);
  background: var(--card);
}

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
  color: #f8fafc;
  font-weight: 600;
}

.brand-desc {
  margin-top: var(--sp-3);
  font-size: var(--fs-sm);
  line-height: 1.85;
  color: var(--slate-400);
}

.brand-points {
  margin-top: var(--sp-6);
  display: flex;
  flex-direction: column;
  gap: var(--sp-3);
}

.brand-points li {
  display: flex;
  gap: 10px;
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
  color: #e2e8f0;
  font-weight: 500;
}

.p-desc {
  font-size: var(--fs-xs);
  color: var(--slate-500);
  line-height: 1.7;
  margin-top: 2px;
}

.brand-foot {
  font-size: var(--fs-xs);
  color: var(--slate-600);
}

.form-side {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--sp-7) var(--sp-6);
}

.form-wrap {
  width: 100%;
  max-width: 400px;
}

.form-title {
  font-size: var(--fs-2xl);
  font-weight: 700;
  color: var(--ink);
}

.form-sub {
  margin-top: 6px;
  margin-bottom: var(--sp-5);
  font-size: var(--fs-sm);
  color: var(--slate-500);
  line-height: 1.7;
}

.two-col {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: var(--sp-3);
}

.submit {
  width: 100%;
  margin-top: var(--sp-2);
}

.alt {
  margin-top: var(--sp-4);
  font-size: var(--fs-sm);
  color: var(--slate-500);
  text-align: center;
}

.alt-link {
  color: var(--ink);
  text-decoration: underline;
  text-underline-offset: 3px;
}

.note {
  margin-top: var(--sp-5);
  padding-top: var(--sp-4);
  border-top: 1px solid var(--line);
  font-size: var(--fs-xs);
  line-height: 1.8;
  color: var(--slate-400);
}

@media (max-width: 900px) {
  .register {
    grid-template-columns: minmax(0, 1fr);
  }

  .brand-side {
    display: none;
  }

  .two-col {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
