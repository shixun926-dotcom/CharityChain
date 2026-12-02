<template>
  <div class="nf">
    <p class="code num">404</p>
    <h1>页面不存在</h1>
    <p class="desc">链接可能已失效，或者你输入了一个不存在的地址。</p>
    <el-button type="primary" @click="$router.push({ name: 'home' })">回到首页</el-button>
  </div>
</template>

<style scoped>
.nf {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--sp-2);
  background: var(--bg);
  text-align: center;
  padding: var(--sp-5);
}

.code {
  font-size: 48px;
  font-weight: 700;
  color: var(--slate-200);
  letter-spacing: -2px;
  line-height: 1;
}

h1 {
  font-size: var(--fs-h1);
  font-weight: 700;
  color: var(--ink);
}

.desc {
  font-size: var(--fs-sm);
  color: var(--slate-500);
  margin-bottom: var(--sp-4);
}
</style>
