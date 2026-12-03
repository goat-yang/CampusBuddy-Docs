<script setup>
import { RouterLink } from "vue-router";
</script>

<template>
  <div class="container page">
    <div class="box card card-pad">
      <span class="eyebrow">404</span>
      <h1>这个页面不存在</h1>
      <p>链接可能已经失效，或者活动已下架。</p>
      <div class="actions">
        <RouterLink to="/" class="btn btn-primary">回到首页</RouterLink>
        <RouterLink to="/activities" class="btn btn-ghost">浏览活动</RouterLink>
      </div>
    </div>
  </div>
</template>

<style scoped>
.box {
  max-width: 560px;
  margin: 64px auto;
  text-align: center;
}

h1 {
  margin-top: 12px;
  font-size: 28px;
  font-weight: 600;
}

p {
  margin-top: 8px;
  color: var(--ink-soft);
  font-size: 14px;
}

.actions {
  margin-top: 24px;
  display: flex;
  gap: 12px;
  justify-content: center;
}
</style>
