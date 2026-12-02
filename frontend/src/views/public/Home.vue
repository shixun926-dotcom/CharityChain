<template>
  <div class="home">
    <!-- 深色横幅：一层线性渐变 + 两处同色系径向光晕（规范 §4.2） -->
    <section class="hero">
      <div class="hero-inner">
        <div class="hero-text">
          <span class="eyebrow">
            <span class="dot" />
            区块链存证 · 全流程可核验
          </span>
          <h1 class="hero-title">每一笔善款，<br />都能查到它去了哪里</h1>
          <p class="hero-sub">
            捐赠、拨付、采购、验收，每一步都写入区块链。任何人都能用单号核验记录是否被修改 ——
            不需要相信平台，只需要验证。
          </p>
          <div class="hero-actions">
            <el-button class="btn-on-dark" size="large" @click="$router.push({ name: 'projects' })">
              浏览公益项目
            </el-button>
            <el-button class="btn-ghost-dark" size="large" @click="$router.push({ name: 'verify' })">
              核验一笔记录
            </el-button>
          </div>
        </div>

        <div class="hero-panel">
          <p class="panel-label">平台累计</p>
          <div class="panel-main">
            <span class="panel-num num">{{ compactRaised }}</span>
          </div>
          <p class="panel-note">已募集善款 · 全部上链存证</p>
          <div class="panel-grid">
            <div>
              <p class="pg-num num">{{ overview.donationCount || 0 }}</p>
              <p class="pg-label">笔捐赠</p>
            </div>
            <div>
              <p class="pg-num num">{{ overview.publishedCount || 0 }}</p>
              <p class="pg-label">个在募项目</p>
            </div>
            <div>
              <p class="pg-num num">{{ overview.chainRecordCount || 0 }}</p>
              <p class="pg-label">条链上记录</p>
            </div>
          </div>
        </div>
      </div>
    </section>

    <div class="page">
      <!-- 指标区：四张卡色相一致，靠图标与文案区分（规范 §5.8） -->
      <section class="stats">
        <StatCard label="累计募集" :value="compactRaised" hint="含已结束项目" icon="Wallet" emphasis />
        <StatCard label="累计支出" :value="compactSpent" hint="全部凭证已上链" icon="Tickets" />
        <StatCard label="捐赠人次" :value="overview.donationCount || 0" unit="次" hint="去重后捐赠人 42 位" icon="User" />
        <StatCard label="链上记录" :value="overview.chainRecordCount || 0" unit="条" hint="合约实时同步" icon="Connection" />
      </section>

      <!-- 趋势：单序列只用同色系明度分层（规范 §5.9） -->
      <section class="card card-pad trend-card">
        <div class="section-head">
          <div>
            <h2>近 14 天捐赠趋势</h2>
            <p class="muted sub">每日到账金额，单位：元</p>
          </div>
          <StatusTag label="数据来自链上事件" tone="gray" size="small" />
        </div>
        <TrendChart :data="trend" />
      </section>

      <section class="projects">
        <div class="section-head">
          <div>
            <h2>正在募捐的项目</h2>
            <p class="muted sub">所有项目均通过平台审核并完成链上存证</p>
          </div>
          <el-button text @click="$router.push({ name: 'projects' })">
            查看全部
            <el-icon class="ml-1"><ArrowRight /></el-icon>
          </el-button>
        </div>

        <div v-if="loading" class="grid">
          <div v-for="i in 3" :key="i" class="skeleton-card">
            <div class="skeleton sk-cover" />
            <div class="skeleton sk-line" style="width: 70%" />
            <div class="skeleton sk-line" style="width: 90%" />
            <div class="skeleton sk-line" style="width: 40%" />
          </div>
        </div>

        <div v-else-if="projects.length" class="grid">
          <ProjectCard v-for="p in projects" :key="p.projectNo" :project="p" />
        </div>

        <EmptyState v-else title="暂时还没有在募项目" desc="项目通过审核并完成上链后会自动出现在这里。" />
      </section>

      <!-- 信任说明：三步，纯中性色，编号用面积而非色相区分 -->
      <section class="how">
        <div class="section-head center">
          <div>
            <h2>为什么这套数据可以相信</h2>
            <p class="muted sub">不是"我们保证"，而是"你可以自己验"</p>
          </div>
        </div>
        <div class="steps">
          <div v-for="(s, i) in steps" :key="s.title" class="step">
            <span class="step-idx num">{{ String(i + 1).padStart(2, '0') }}</span>
            <h3>{{ s.title }}</h3>
            <p>{{ s.desc }}</p>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import StatCard from '@/components/StatCard.vue'
import ProjectCard from '@/components/ProjectCard.vue'
import StatusTag from '@/components/StatusTag.vue'
import EmptyState from '@/components/EmptyState.vue'
import TrendChart from '@/components/charts/TrendChart.vue'
import { fetchOverview, fetchTrend } from '@/api/stats'
import { fetchProjects } from '@/api/project'
import { formatMoneyCompact } from '@/utils/money'

const overview = ref({})
const trend = ref([])
const projects = ref([])
const loading = ref(true)

const compactRaised = computed(() => (overview.value.totalRaised ? formatMoneyCompact(overview.value.totalRaised) : '¥0'))
const compactSpent = computed(() => (overview.value.totalSpent ? formatMoneyCompact(overview.value.totalSpent) : '¥0'))

const steps = [
  {
    title: '写入即固定',
    desc: '捐赠与支出在提交时生成摘要，写入合约。合约没有修改方法，链上记录无法被任何人改写。'
  },
  {
    title: '摘要可重算',
    desc: '系统按固定字段顺序重算摘要，与链上值逐位比对。不一致时会指出是哪个字段变了。'
  },
  {
    title: '错账靠冲销',
    desc: '业务出错不做"修改"，而是新增一条冲销记录抵掉原账，再用新记录重新入账，全程留痕。'
  }
]

onMounted(async () => {
  try {
    const [ov, tr, pl] = await Promise.all([
      fetchOverview(),
      fetchTrend(14),
      fetchProjects({ page: 1, pageSize: 3, status: 'PUBLISHED' })
    ])
    overview.value = ov || {}
    trend.value = tr || []
    projects.value = pl?.list || []
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
/* ---------------- Hero ---------------- */
.hero {
  background:
    radial-gradient(760px 420px at 92% -30%, rgba(100, 116, 139, 0.5), transparent 62%),
    radial-gradient(520px 360px at 4% 130%, rgba(71, 85, 105, 0.42), transparent 62%),
    linear-gradient(125deg, #0f172a 0%, #1e293b 48%, #0b1220 100%);
  padding: 56px 0 60px;
}

.hero-inner {
  max-width: var(--page-max);
  margin: 0 auto;
  padding: 0 var(--sp-5);
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(0, 0.85fr);
  gap: var(--sp-7);
  align-items: center;
}

.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: var(--fs-xs);
  color: var(--slate-400);
  letter-spacing: 0.4px;
  padding: 5px 12px;
  border-radius: var(--r-pill);
  background: rgba(255, 255, 255, 0.06);
  border: 1px solid rgba(255, 255, 255, 0.08);
}

.eyebrow .dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--ok);
}

.hero-title {
  margin-top: var(--sp-5);
  font-size: 34px;
  line-height: 1.32;
  font-weight: 700;
  color: #f8fafc;
  letter-spacing: -0.6px;
}

.hero-sub {
  margin-top: var(--sp-4);
  max-width: 520px;
  font-size: var(--fs-sm);
  line-height: 1.85;
  color: var(--slate-300);
}

.hero-actions {
  margin-top: var(--sp-6);
  display: flex;
  gap: var(--sp-3);
}

/* 深色区主按钮用亮面反色，不叠品牌渐变（规范 §5.3 铁律 3） */
.btn-on-dark {
  background: var(--slate-50);
  border-color: var(--slate-50);
  color: var(--slate-900);
  font-weight: 600;
}

.btn-on-dark:hover {
  background: #ffffff;
  border-color: #ffffff;
  color: var(--slate-900);
}

.btn-ghost-dark {
  background: transparent;
  border-color: rgba(255, 255, 255, 0.16);
  color: var(--slate-300);
}

.btn-ghost-dark:hover {
  background: rgba(255, 255, 255, 0.08);
  border-color: rgba(255, 255, 255, 0.24);
  color: #f8fafc;
}

.hero-panel {
  background: rgba(255, 255, 255, 0.05);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: var(--r-xl);
  padding: var(--sp-5);
}

.panel-label {
  font-size: var(--fs-xs);
  color: var(--slate-400);
}

.panel-main {
  margin-top: 6px;
}

.panel-num {
  font-size: 32px;
  font-weight: 700;
  color: #f8fafc;
  letter-spacing: -0.8px;
}

.panel-note {
  margin-top: 4px;
  font-size: 11px;
  color: var(--slate-500);
}

.panel-grid {
  margin-top: var(--sp-5);
  padding-top: var(--sp-4);
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: var(--sp-3);
}

.pg-num {
  font-size: 17px;
  font-weight: 600;
  color: var(--slate-100);
}

.pg-label {
  margin-top: 2px;
  font-size: 11px;
  color: var(--slate-500);
}

/* ---------------- 内容区 ---------------- */
.stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: var(--sp-4);
  margin-top: -28px;
}

.trend-card {
  margin-top: var(--sp-5);
}

.section-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--sp-4);
  margin-bottom: var(--sp-4);
}

.section-head.center {
  justify-content: center;
  text-align: center;
}

.sub {
  margin-top: 4px;
  font-size: var(--fs-xs);
}

.projects {
  margin-top: var(--sp-7);
}

.grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: var(--sp-4);
}

.skeleton-card {
  background: var(--card);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-1);
  padding: var(--sp-4) var(--sp-5) var(--sp-5);
}

.sk-cover {
  height: 88px;
  margin: -16px -20px 16px;
  border-radius: var(--r-lg) var(--r-lg) 0 0;
}

.sk-line {
  height: 12px;
  margin-top: 10px;
}

.how {
  margin-top: var(--sp-7);
  padding: var(--sp-6) 0 0;
  border-top: 1px solid var(--line);
}

.steps {
  margin-top: var(--sp-5);
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: var(--sp-5);
}

.step-idx {
  font-size: var(--fs-xs);
  color: var(--slate-400);
  letter-spacing: 0.6px;
}

.step h3 {
  margin-top: 8px;
  font-size: var(--fs-body);
  font-weight: 600;
  color: var(--ink);
}

.step p {
  margin-top: 6px;
  font-size: var(--fs-sm);
  line-height: 1.75;
  color: var(--slate-500);
}

.ml-1 {
  margin-left: 2px;
}

@media (max-width: 1080px) {
  .hero-inner {
    grid-template-columns: 1fr;
  }

  .stats {
    grid-template-columns: repeat(2, 1fr);
  }

  .grid,
  .steps {
    grid-template-columns: 1fr;
  }
}
</style>
