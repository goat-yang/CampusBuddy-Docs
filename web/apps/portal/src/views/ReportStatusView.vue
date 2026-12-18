<script setup>
import { computed, onMounted, ref } from "vue";
import { RouterLink, useRoute } from "vue-router";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import { reportApi } from "@shared/api/endpoints.js";
import { formatDateTime, reasonTypeLabel, reportStatusLabel } from "@shared/utils/format.js";

const route = useRoute();

const report = ref(null);
const loading = ref(true);
const error = ref("");

const tone = computed(() => {
  const status = report.value && report.value.status;
  if (status === "CONFIRMED") return "badge-danger";
  if (status === "DENIED") return "badge";
  if (status === "PROCESSING") return "badge-warn";
  return "badge-warn";
});

async function load() {
  loading.value = true;
  error.value = "";
  try {
    report.value = await reportApi.detail(route.params.id);
  } catch (e) {
    error.value = e.message || "举报进度加载失败";
    report.value = null;
  } finally {
    loading.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div class="container page">
    <LoadingBlock v-if="loading" :rows="2" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load" />

    <template v-else-if="report">
      <section class="card card-pad">
        <span class="badge" :class="tone">{{ reportStatusLabel(report.status) }}</span>
        <h1>举报进度</h1>
        <p class="muted small">工单编号 {{ report.id }} · 提交于 {{ formatDateTime(report.createTime) }}</p>

        <dl class="facts">
          <div>
            <dt>举报对象</dt>
            <dd>{{ report.targetType === "ACTIVITY" ? "活动" : "用户" }} #{{ report.targetId }}</dd>
          </div>
          <div>
            <dt>举报原因</dt>
            <dd>{{ reasonTypeLabel(report.reasonType) }}</dd>
          </div>
          <div class="full">
            <dt>补充说明</dt>
            <dd>{{ report.content }}</dd>
          </div>
          <div class="full">
            <dt>处理结果</dt>
            <dd>{{ report.result || "运营还在核实，结果会通过站内消息通知。" }}</dd>
          </div>
        </dl>

        <div class="actions">
          <RouterLink v-if="report.targetType === 'ACTIVITY'" :to="`/activities/${report.targetId}`" class="btn btn-ghost">
            查看被举报活动
          </RouterLink>
          <RouterLink to="/me/notifications" class="btn btn-primary">去消息中心</RouterLink>
        </div>
      </section>
    </template>
  </div>
</template>

<style scoped>
h1 {
  margin-top: 12px;
  font-size: 28px;
  font-weight: 600;
}

.small {
  font-size: 12px;
}

.facts {
  margin: 24px 0 0;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  padding-top: 20px;
  border-top: 1px solid var(--line);
}

.facts .full {
  grid-column: 1 / -1;
}

.facts dt {
  font-size: 12px;
  color: var(--ink-soft);
}

.facts dd {
  margin: 4px 0 0;
  font-size: 14px;
  line-height: 1.7;
}

.actions {
  margin-top: 24px;
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}
</style>
