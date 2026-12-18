<script setup>
import { onMounted, ref } from "vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import EmptyState from "@shared/components/EmptyState.vue";
import Pager from "@shared/components/Pager.vue";
import { adminApi } from "@shared/api/endpoints.js";
import { formatDateTime } from "@shared/utils/format.js";

const MODULE_LABEL = {
  ACTIVITY: "活动审核",
  USER: "用户",
  REPORT: "举报"
};

const ACTION_LABEL = {
  AUDIT_PASS: "通过",
  AUDIT_REJECT: "驳回",
  STATUS: "调整状态",
  CREDIT: "调整信用分",
  CONFIRM: "确认举报",
  DENY: "驳回举报"
};

function moduleText(value) {
  return MODULE_LABEL[value] || value || "";
}

function actionText(value) {
  return ACTION_LABEL[value] || value || "";
}

const list = ref([]);
const total = ref(0);
const pageNum = ref(1);
const pageSize = 20;
const loading = ref(true);
const error = ref("");

async function load(page = pageNum.value) {
  loading.value = true;
  error.value = "";
  try {
    const data = await adminApi.logs({ pageNum: page, pageSize });
    list.value = data.list || [];
    total.value = data.total || 0;
    pageNum.value = page;
  } catch (e) {
    error.value = e.message || "操作日志加载失败";
  } finally {
    loading.value = false;
  }
}

onMounted(() => load(1));
</script>

<template>
  <div>
    <header class="page-head">
      <div>
        <span class="eyebrow">操作日志</span>
        <h1>后台留痕</h1>
        <p class="desc">记录审核、调分、举报与推荐参数变更。日志不保留验证码、JWT、完整手机号或学号。</p>
      </div>
      <span class="badge">{{ total }} 条记录</span>
    </header>

    <LoadingBlock v-if="loading" variant="list" :rows="6" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load(pageNum)" />
    <EmptyState v-else-if="!list.length" title="还没有操作记录" desc="后台操作发生后会写入这里。" />
    <template v-else>
      <div class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th>时间</th>
              <th>管理员</th>
              <th>模块</th>
              <th>动作</th>
              <th>对象</th>
              <th>IP</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(log, index) in list" :key="`${log.createTime}-${index}`">
              <td class="mono-nums">{{ formatDateTime(log.createTime) }}</td>
              <td>{{ log.adminName || log.adminId }}</td>
              <td>{{ moduleText(log.module) }}</td>
              <td>{{ actionText(log.action) }}</td>
              <td>{{ log.targetText || log.target }}</td>
              <td class="mono-nums muted">{{ log.ip }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager :total="total" :page-num="pageNum" :page-size="pageSize" @change="load" />
    </template>
  </div>
</template>

<style scoped>
.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 20px;
}

.page-head h1 {
  margin-top: 6px;
  font-size: 28px;
  font-weight: 600;
  letter-spacing: -0.02em;
}

.desc {
  margin-top: 6px;
  font-size: 13px;
  color: var(--ink-soft);
  max-width: 680px;
}
</style>
