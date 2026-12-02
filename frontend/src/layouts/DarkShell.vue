<template>
  <div class="shell">
    <aside class="sider">
      <router-link to="/" class="brand">
        <span class="brand-mark" />
        <span class="brand-text">善链</span>
        <span class="brand-sub">CharityChain</span>
      </router-link>

      <p class="nav-group">{{ groupLabel }}</p>

      <nav class="nav">
        <router-link
          v-for="m in menus"
          :key="m.to"
          :to="m.to"
          class="nav-item"
          :class="{ 'is-active': isActive(m.to) }"
        >
          <el-icon :size="16"><component :is="m.icon" /></el-icon>
          <span>{{ m.label }}</span>
        </router-link>
      </nav>

      <div class="sider-foot">
        <div class="user">
          <span class="avatar">{{ initial }}</span>
          <div class="user-text">
            <span class="user-name">{{ auth.nickname }}</span>
            <span class="user-role">{{ roleLabel }}</span>
          </div>
        </div>
        <button class="logout" type="button" @click="onLogout">
          <el-icon :size="14"><SwitchButton /></el-icon>
        </button>
      </div>
    </aside>

    <div class="main">
      <header class="topbar">
        <div class="crumb">
          <span class="crumb-muted">{{ groupLabel }}</span>
          <span class="crumb-sep">/</span>
          <span class="crumb-current">{{ currentTitle }}</span>
        </div>
        <div class="topbar-right">
          <router-link to="/" class="to-site">
            <el-icon :size="14"><View /></el-icon>
            返回前台
          </router-link>
        </div>
      </header>

      <main class="content">
        <slot />
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

/**
 * 后台外壳 —— 规范 §5.7「侧边栏与深色区域」
 *
 * 三条铁律（此处逐条落实）：
 * 1. 选中态用**实心白底 + slate-900 字 + 投影**，不用半透明白（会透出底层光晕色相）；
 * 2. 不用品牌红药丸做选中；
 * 3. 装饰光晕只用同色系灰（rgba(100,116,139,.18~.22)），不叠异色光。
 */
const props = defineProps({
  menus: { type: Array, required: true },
  groupLabel: { type: String, default: '工作台' },
  roleLabel: { type: String, default: '' }
})

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const currentTitle = computed(() => route.meta.title || props.groupLabel)
const initial = computed(() => (auth.nickname || 'U').slice(0, 1))

function isActive(to) {
  return route.path === to || route.path.startsWith(`${to}/`)
}

async function onLogout() {
  try {
    await ElMessageBox.confirm('退出后需要重新登录才能访问工作台。', '确认退出登录？', {
      confirmButtonText: '退出登录',
      cancelButtonText: '继续使用',
      type: '',
      customClass: 'cc-confirm'
    })
    auth.logout()
    router.push({ name: 'home' })
  } catch {
    /* 取消 */
  }
}
</script>

<style scoped>
.shell {
  display: flex;
  min-height: 100vh;
  background: var(--bg);
}

/* ---------------- 侧边栏 ---------------- */
.sider {
  width: var(--sider-w);
  flex-shrink: 0;
  background:
    radial-gradient(520px 320px at 90% -10%, rgba(100, 116, 139, 0.22), transparent 62%),
    radial-gradient(420px 300px at 0% 110%, rgba(71, 85, 105, 0.18), transparent 60%),
    linear-gradient(160deg, #0f172a 0%, #1e293b 55%, #0b1220 100%);
  display: flex;
  flex-direction: column;
  padding: var(--sp-5) var(--sp-3) var(--sp-4);
  position: sticky;
  top: 0;
  height: 100vh;
}

.brand {
  display: flex;
  align-items: baseline;
  gap: 8px;
  padding: 0 var(--sp-2) var(--sp-5);
}

.brand-mark {
  width: 10px;
  height: 10px;
  border-radius: 3px;
  background: var(--brand);
  align-self: center;
  flex-shrink: 0;
}

.brand-text {
  font-size: 16px;
  font-weight: 700;
  color: var(--slate-50);
  letter-spacing: 1px;
}

.brand-sub {
  font-size: 11px;
  color: var(--slate-500);
  letter-spacing: 0.4px;
}

.nav-group {
  padding: 0 var(--sp-2);
  margin-bottom: var(--sp-2);
  font-size: 11px;
  color: var(--slate-500);
  letter-spacing: 0.6px;
}

.nav {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.nav-item {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 38px;
  padding: 0 10px;
  border-radius: var(--r-md);
  color: var(--slate-400);
  font-size: var(--fs-sm);
  font-weight: 500;
  transition: background 0.16s ease, color 0.16s ease;
}

.nav-item:hover {
  background: rgba(255, 255, 255, 0.07);
  color: var(--slate-50);
}

/* 选中：实心白底 + 深字 + 投影 */
.nav-item.is-active {
  background: #ffffff;
  color: var(--slate-900);
  box-shadow: 0 4px 14px rgba(0, 0, 0, 0.22);
}

.sider-foot {
  margin-top: auto;
  padding-top: var(--sp-4);
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  display: flex;
  align-items: center;
  gap: var(--sp-2);
}

.user {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  flex: 1;
}

.avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.12);
  color: var(--slate-50);
  display: grid;
  place-items: center;
  font-size: var(--fs-xs);
  font-weight: 600;
  flex-shrink: 0;
}

.user-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.3;
}

.user-name {
  font-size: var(--fs-xs);
  color: var(--slate-50);
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.user-role {
  font-size: 11px;
  color: var(--slate-500);
}

.logout {
  border: none;
  background: transparent;
  color: var(--slate-400);
  cursor: pointer;
  padding: 6px;
  border-radius: var(--r-sm);
  display: grid;
  place-items: center;
  transition: all 0.16s ease;
}

.logout:hover {
  background: rgba(255, 255, 255, 0.08);
  color: var(--slate-50);
}

/* ---------------- 主区域 ---------------- */
.main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.topbar {
  height: 60px;
  flex-shrink: 0;
  background: var(--card);
  border-bottom: 1px solid var(--line-2);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 var(--sp-5);
  position: sticky;
  top: 0;
  z-index: 10;
}

.crumb {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: var(--fs-sm);
}

.crumb-muted {
  color: var(--slate-500);
}

.crumb-sep {
  color: var(--slate-300);
}

.crumb-current {
  color: var(--ink);
  font-weight: 500;
}

.to-site {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: var(--fs-xs);
  color: var(--slate-500);
  padding: 6px 10px;
  border-radius: var(--r-sm);
  transition: all 0.16s ease;
}

.to-site:hover {
  background: var(--slate-50);
  color: var(--ink);
}

.content {
  padding: var(--sp-5);
  max-width: 1280px;
  width: 100%;
}
</style>
