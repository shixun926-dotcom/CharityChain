<template>
  <div class="pub">
    <header class="nav" :class="{ 'is-scrolled': scrolled }">
      <div class="nav-inner">
        <router-link to="/" class="brand">
          <span class="brand-mark" />
          <span class="brand-text">善链</span>
          <span class="brand-en">CharityChain</span>
        </router-link>

        <nav class="links">
          <router-link
            v-for="l in links"
            :key="l.to"
            :to="l.to"
            class="link"
            :class="{ 'is-active': isActive(l.to) }"
          >
            {{ l.label }}
          </router-link>
        </nav>

        <div class="right">
          <template v-if="auth.isLoggedIn">
            <el-dropdown trigger="click" @command="onCommand">
              <button class="user-btn" type="button">
                <span class="avatar">{{ initial }}</span>
                <span class="uname">{{ auth.nickname }}</span>
                <el-icon :size="12"><ArrowDown /></el-icon>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="donations">我的捐赠</el-dropdown-item>
                  <el-dropdown-item v-if="auth.isOrg" command="org">组织后台</el-dropdown-item>
                  <el-dropdown-item v-if="auth.isAdmin" command="admin">管理后台</el-dropdown-item>
                  <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <template v-else>
            <router-link :to="{ name: 'register' }" class="login-link">注册</router-link>
            <router-link :to="{ name: 'login' }" class="login-link">登录</router-link>
            <!-- 顶栏不放主按钮：规范 §5.3 铁律 1，一屏只允许一个主按钮，首页的主按钮在 Hero 内 -->
            <el-button @click="$router.push({ name: 'login' })">我要捐赠</el-button>
          </template>
        </div>
      </div>
    </header>

    <main class="main">
      <router-view />
    </main>

    <footer class="footer">
      <div class="footer-inner">
        <div class="f-brand">
          <span class="brand-mark" />
          <span>善链 CharityChain</span>
        </div>
        <p class="f-desc">每一笔善款都可追溯 —— 基于区块链存证的公益捐赠平台</p>
        <div class="f-meta">
          <span>演示环境 · 数据仅用于教学展示</span>
          <span class="dot-sep">·</span>
          <span>合约地址 0x5FbD…0aa3</span>
        </div>
      </div>
    </footer>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const links = [
  { label: '首页', to: '/' },
  { label: '公益项目', to: '/projects' },
  { label: '链上浏览', to: '/chain' },
  { label: '链上核验', to: '/verify' }
]

const scrolled = ref(false)
const initial = computed(() => (auth.nickname || 'U').slice(0, 1))

function isActive(to) {
  if (to === '/') return route.path === '/'
  return route.path.startsWith(to)
}

function onScroll() {
  scrolled.value = window.scrollY > 8
}

function onCommand(cmd) {
  if (cmd === 'logout') {
    auth.logout()
    router.push({ name: 'home' })
    return
  }
  if (cmd === 'donations') router.push({ name: 'my-donations' })
  if (cmd === 'org') router.push({ name: 'org-dashboard' })
  if (cmd === 'admin') router.push({ name: 'admin-dashboard' })
}

onMounted(() => {
  window.addEventListener('scroll', onScroll, { passive: true })
  onScroll()
})

onUnmounted(() => window.removeEventListener('scroll', onScroll))
</script>

<style scoped>
.pub {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background: var(--bg);
}

.nav {
  position: sticky;
  top: 0;
  z-index: 50;
  height: var(--header-h);
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(8px);
  border-bottom: 1px solid transparent;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
}

.nav.is-scrolled {
  border-bottom-color: var(--line-2);
  box-shadow: 0 1px 2px rgba(20, 24, 40, 0.03);
}

.nav-inner {
  max-width: var(--page-max);
  margin: 0 auto;
  height: 100%;
  padding: 0 var(--sp-5);
  display: flex;
  align-items: center;
  gap: var(--sp-6);
}

.brand {
  display: flex;
  align-items: baseline;
  gap: 7px;
  flex-shrink: 0;
}

.brand-mark {
  width: 9px;
  height: 9px;
  border-radius: 3px;
  background: var(--brand);
  align-self: center;
}

.brand-text {
  font-size: 16px;
  font-weight: 700;
  color: var(--ink);
  letter-spacing: 1px;
}

.brand-en {
  font-size: 11px;
  color: var(--slate-400);
  letter-spacing: 0.3px;
}

.links {
  display: flex;
  align-items: center;
  gap: var(--sp-5);
  flex: 1;
}

.link {
  font-size: var(--fs-sm);
  color: var(--slate-600);
  font-weight: 500;
  padding: 6px 0;
  position: relative;
  transition: color 0.16s ease;
}

.link:hover {
  color: var(--ink);
}

.link.is-active {
  color: var(--ink);
  font-weight: 600;
}

.link.is-active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 2px;
  background: var(--slate-900);
  border-radius: 2px;
}

.right {
  display: flex;
  align-items: center;
  gap: var(--sp-3);
  flex-shrink: 0;
}

.login-link {
  font-size: var(--fs-sm);
  color: var(--slate-600);
  font-weight: 500;
  padding: 6px 4px;
}

.login-link:hover {
  color: var(--ink);
}

.user-btn {
  display: flex;
  align-items: center;
  gap: 8px;
  border: none;
  background: transparent;
  cursor: pointer;
  padding: 4px 6px;
  border-radius: var(--r-pill);
  transition: background 0.16s ease;
}

.user-btn:hover {
  background: var(--slate-50);
}

.avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--slate-100);
  color: var(--slate-700);
  display: grid;
  place-items: center;
  font-size: var(--fs-xs);
  font-weight: 600;
}

.uname {
  font-size: var(--fs-sm);
  color: var(--ink-2);
  max-width: 96px;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.main {
  flex: 1;
}

.footer {
  background: var(--card);
  border-top: 1px solid var(--line-2);
  margin-top: var(--sp-7);
}

.footer-inner {
  max-width: var(--page-max);
  margin: 0 auto;
  padding: var(--sp-6) var(--sp-5);
}

.f-brand {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: var(--fs-sm);
  font-weight: 600;
  color: var(--ink-2);
}

.f-desc {
  margin-top: 8px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
}

.f-meta {
  margin-top: var(--sp-4);
  display: flex;
  gap: 8px;
  font-size: 11px;
  color: var(--slate-400);
}

.dot-sep {
  color: var(--slate-300);
}
</style>
