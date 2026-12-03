<script setup>
import { onMounted, ref } from "vue";
import { RouterLink } from "vue-router";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import EmptyState from "@shared/components/EmptyState.vue";
import Pager from "@shared/components/Pager.vue";
import { notifyApi } from "@shared/api/endpoints.js";
import { notifyTypeLabel, relativeTime } from "@shared/utils/format.js";
import { useToastStore } from "@shared/stores/toast.js";

const toast = useToastStore();

const list = ref([]);
const total = ref(0);
const unread = ref(0);
const pageNum = ref(1);
const pageSize = 10;
const loading = ref(true);
const error = ref("");
const markingId = ref(null);

async function load(page = pageNum.value) {
  loading.value = true;
  error.value = "";
  try {
    const data = await notifyApi.list({ pageNum: page, pageSize });
    list.value = data.list || [];
    total.value = data.total || 0;
    unread.value = data.unreadCount || 0;
    pageNum.value = page;
  } catch (e) {
    error.value = e.message || "消息加载失败";
  } finally {
    loading.value = false;
  }
}

async function markRead(item) {
  if (item.readFlag || markingId.value) return;
  markingId.value = item.id;
  try {
    await notifyApi.read(item.id);
    item.readFlag = true;
    unread.value = Math.max(0, unread.value - 1);
  } catch (e) {
    toast.error(e.message || "标记失败");
  } finally {
    markingId.value = null;
  }
}

onMounted(() => load(1));
</script>

<template>
  <div class="card card-pad">
    <div class="head">
      <h2>消息中心</h2>
      <span class="muted small">未读 {{ unread }} 条 · 共 {{ total }} 条</span>
    </div>
    <p class="desc">审核结果、报名进度、信用变动都会在这里通知，不发送短信。</p>

    <LoadingBlock v-if="loading" variant="list" :rows="4" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load(pageNum)" />
    <EmptyState v-else-if="!list.length" title="还没有消息" desc="报名或发布活动后，进展会通知到这里。" />
    <template v-else>
      <ul class="msg-list">
        <li v-for="item in list" :key="item.id" class="msg" :class="{ unread: !item.readFlag }">
          <div class="msg-top">
            <span class="badge">{{ notifyTypeLabel(item.type) }}</span>
            <span class="title">{{ item.title }}</span>
            <span class="time">{{ relativeTime(item.createTime) }}</span>
          </div>
          <p class="content">{{ item.content }}</p>
          <div class="msg-foot">
            <RouterLink v-if="item.bizId" :to="`/activities/${item.bizId}`" class="link">查看相关活动</RouterLink>
            <span v-else class="muted small">系统消息</span>
            <button
              v-if="!item.readFlag"
              class="btn btn-quiet btn-sm"
              type="button"
              :disabled="markingId === item.id"
              @click="markRead(item)"
            >
              标为已读
            </button>
          </div>
        </li>
      </ul>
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

.small {
  font-size: 12px;
}

.msg-list {
  list-style: none;
  margin: 16px 0 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.msg {
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  padding: 16px;
  background: #fff;
}

.msg.unread {
  border-color: rgba(243, 26, 124, 0.28);
  background: linear-gradient(180deg, rgba(243, 26, 124, 0.04), #fff);
}

.msg-top {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.title {
  font-size: 14px;
  font-weight: 600;
}

.time {
  margin-left: auto;
  font-size: 12px;
  color: var(--ink-soft);
}

.content {
  margin-top: 8px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--muted);
}

.msg-foot {
  margin-top: 10px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.link {
  font-size: 13px;
  color: var(--accent);
  text-decoration: none;
}
</style>
