<template>
  <div class="page">
    <PageHeader title="公益项目" subtitle="所有项目通过平台审核并完成链上存证后才对外募捐">
      <template v-if="auth.isOrg">
        <el-button type="primary">发起项目</el-button>
      </template>
    </PageHeader>

    <div class="toolbar">
      <div class="chips" role="tablist">
        <button
          v-for="c in categories"
          :key="c.value"
          type="button"
          class="chip"
          :class="{ 'is-active': category === c.value }"
          @click="onCategory(c.value)"
        >
          {{ c.label }}
          <span v-if="c.value === 'ALL' && total" class="chip-count num">{{ total }}</span>
        </button>
      </div>

      <el-input
        v-model="keyword"
        placeholder="搜索项目名称或机构"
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

    <div v-if="loading" class="grid">
      <div v-for="i in 6" :key="i" class="skeleton-card">
        <div class="skeleton sk-cover" />
        <div class="skeleton sk-line" style="width: 72%" />
        <div class="skeleton sk-line" style="width: 92%" />
        <div class="skeleton sk-line" style="width: 44%" />
      </div>
    </div>

    <template v-else-if="list.length">
      <div class="grid">
        <ProjectCard v-for="p in list" :key="p.projectNo" :project="p" />
      </div>
      <div class="pager">
        <el-pagination
          background
          layout="prev, pager, next"
          :current-page="page"
          :page-size="pageSize"
          :total="total"
          @current-change="onPage"
        />
      </div>
    </template>

    <div v-else class="card">
      <EmptyState title="没有符合条件的项目" desc="换一个分类或关键词试试，也可以查看全部项目。">
        <el-button @click="reset">清除筛选条件</el-button>
      </EmptyState>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import PageHeader from '@/components/PageHeader.vue'
import ProjectCard from '@/components/ProjectCard.vue'
import EmptyState from '@/components/EmptyState.vue'
import { fetchProjects } from '@/api/project'
import { useAuthStore } from '@/stores/auth'
import { PROJECT_CATEGORY } from '@/utils/constants'

const auth = useAuthStore()

const categories = [{ value: 'ALL', label: '全部' }, ...Object.entries(PROJECT_CATEGORY).map(([value, label]) => ({ value, label }))]

const list = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 9
const category = ref('ALL')
const keyword = ref('')
const loading = ref(true)

async function load() {
  loading.value = true
  try {
    const data = await fetchProjects({
      page: page.value,
      pageSize,
      categoryCode: category.value === 'ALL' ? undefined : category.value,
      keyword: keyword.value || undefined,
      status: 'PUBLISHED'
    })
    list.value = data?.list || []
    total.value = data?.total || 0
  } finally {
    loading.value = false
  }
}

function reload() {
  page.value = 1
  load()
}

function onCategory(v) {
  category.value = v
  reload()
}

function onPage(p) {
  page.value = p
  load()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

function reset() {
  category.value = 'ALL'
  keyword.value = ''
  reload()
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--sp-4);
  margin-bottom: var(--sp-5);
  flex-wrap: wrap;
}

.chips {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

/* 分类筛选：选中用"深一档描边 + 淡灰底 + 加粗"，不用彩色边框（规范 §5.12） */
.chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 32px;
  padding: 0 14px;
  border-radius: var(--r-pill);
  border: 1px solid transparent;
  background: transparent;
  color: var(--slate-600);
  font-size: var(--fs-sm);
  font-weight: 500;
  cursor: pointer;
  transition: all 0.16s ease;
}

.chip:hover {
  background: var(--slate-100);
}

.chip.is-active {
  background: var(--slate-100);
  border-color: var(--slate-300);
  color: var(--ink);
  font-weight: 600;
}

.chip-count {
  font-size: 11px;
  color: var(--slate-500);
}

.search {
  width: 260px;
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

.pager {
  display: flex;
  justify-content: center;
  margin-top: var(--sp-6);
}

@media (max-width: 1080px) {
  .grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 720px) {
  .grid {
    grid-template-columns: 1fr;
  }

  .search {
    width: 100%;
  }
}
</style>
