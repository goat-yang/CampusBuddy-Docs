<script setup>
import { onMounted, ref } from "vue";
import { RouterLink } from "vue-router";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import EmptyState from "@shared/components/EmptyState.vue";
import { userApi } from "@shared/api/endpoints.js";

const list = ref([]);
const loading = ref(true);
const error = ref("");

async function load() {
  loading.value = true;
  error.value = "";
  try {
    const data = await userApi.footprints();
    list.value = Array.isArray(data) ? data : data.list || [];
  } catch (err) {
    error.value = err.message || "加载失败";
  } finally {
    loading.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div class="card card-pad">
    <div class="head">
      <h2>浏览足迹</h2>
      <span class="muted small">最近 {{ list.length }} 条 · 最多 100 条</span>
    </div>
    <p class="desc">打开活动详情后记在这里。同一活动只保留最近一次，不占名额。</p>

    <LoadingBlock v-if="loading" variant="list" :rows="4" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load" />
    <EmptyState v-else-if="!list.length" title="还没有足迹" desc="去活动详情看一场，回来就能在这里找到。" />
    <ul v-else class="rows">
      <li v-for="item in list" :key="`${item.activityId}-${item.viewTime}`">
        <RouterLink :to="`/activities/${item.activityId}`" class="title">{{ item.title }}</RouterLink>
        <span class="time">{{ item.viewTime }}</span>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.head h2 {
  font-size: 20px;
  font-weight: 600;
}

.desc {
  margin-top: 8px;
  font-size: 13px;
  color: var(--ink-soft);
}

.rows {
  list-style: none;
  margin: 16px 0 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.rows li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 16px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: #fff;
}

.title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
  text-decoration: none;
}

.title:hover {
  color: var(--accent);
}

.time {
  flex-shrink: 0;
  font-size: 12px;
  color: var(--ink-soft);
  font-variant-numeric: tabular-nums;
}
</style>
