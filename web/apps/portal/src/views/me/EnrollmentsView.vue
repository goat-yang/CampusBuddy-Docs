<script setup>
import { onMounted, ref } from "vue";
import { useRouter } from "vue-router";
import ActivityCard from "@shared/components/ActivityCard.vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import EmptyState from "@shared/components/EmptyState.vue";
import Pager from "@shared/components/Pager.vue";
import { userApi } from "@shared/api/endpoints.js";

const router = useRouter();

const list = ref([]);
const total = ref(0);
const pageNum = ref(1);
const pageSize = 9;
const loading = ref(true);
const error = ref("");

async function load(page = pageNum.value) {
  loading.value = true;
  error.value = "";
  try {
    const data = await userApi.myActivities("enrolled", { pageNum: page, pageSize });
    list.value = data.list || [];
    total.value = data.total || 0;
    pageNum.value = page;
  } catch (e) {
    error.value = e.message || "报名记录加载失败";
  } finally {
    loading.value = false;
  }
}

onMounted(() => load(1));
</script>

<template>
  <div class="card card-pad">
    <div class="head">
      <h2>我的报名</h2>
      <span class="muted small">共 {{ total }} 个活动</span>
    </div>
    <p class="desc">这里列出你已报名的活动。具体的报名状态（待确认 / 已通过 / 候补）以活动详情页为准。</p>

    <LoadingBlock v-if="loading" :rows="3" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load(pageNum)" />
    <EmptyState
      v-else-if="!list.length"
      title="还没有报名任何活动"
      desc="挑一个感兴趣的活动，报名后这里会显示。"
      action-text="去看看活动"
      @action="router.push('/activities')"
    />
    <template v-else>
      <div class="grid-cards grid-wrap">
        <ActivityCard v-for="item in list" :key="item.id" :activity="item" />
      </div>
      <Pager :total="total" :page-num="pageNum" :page-size="pageSize" @change="load" />
    </template>
  </div>
</template>

<style scoped>
.head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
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

.small {
  font-size: 12px;
}

.grid-wrap {
  margin-top: 20px;
}

@media (max-width: 1023px) {
  .grid-wrap {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 767px) {
  .grid-wrap {
    grid-template-columns: 1fr;
  }
}
</style>
