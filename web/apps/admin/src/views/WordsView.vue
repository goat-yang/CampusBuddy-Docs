<script setup>
import { onMounted, ref } from "vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import EmptyState from "@shared/components/EmptyState.vue";
import { adminApi } from "@shared/api/endpoints.js";
import { useToastStore } from "@shared/stores/toast.js";

const toast = useToastStore();
const list = ref([]);
const word = ref("");
const loading = ref(true);
const error = ref("");
const busy = ref(false);

async function load() {
  loading.value = true;
  error.value = "";
  try {
    const data = await adminApi.sensitiveWords();
    list.value = Array.isArray(data) ? data : [];
  } catch (err) {
    error.value = err.message || "加载失败";
  } finally {
    loading.value = false;
  }
}

async function add() {
  const text = word.value.trim();
  if (text.length < 2 || busy.value) return;
  busy.value = true;
  try {
    await adminApi.addSensitiveWord(text);
    word.value = "";
    toast.success("已加入词库，一分钟内生效");
    await load();
  } catch (err) {
    toast.error(err.message || "添加失败");
  } finally {
    busy.value = false;
  }
}

async function disable(id) {
  busy.value = true;
  try {
    await adminApi.disableSensitiveWord(id);
    toast.success("已停用");
    await load();
  } catch (err) {
    toast.error(err.message || "停用失败");
  } finally {
    busy.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div>
    <header class="page-head">
      <div>
        <span class="eyebrow">内容安全</span>
        <h1>敏感词</h1>
        <p class="desc">用于活动标题、补充说明、地点、昵称和简介。停用后不再拦截，历史记录保留。</p>
      </div>
      <span class="badge">{{ list.length }} 个词</span>
    </header>

    <section class="card card-pad add-card">
      <form class="add-row" @submit.prevent="add">
        <label class="field">
          <span class="field-label">新词</span>
          <input v-model="word" class="input" maxlength="16" placeholder="2 到 16 个字" />
        </label>
        <button class="btn btn-primary" type="submit" :disabled="busy || word.trim().length < 2">
          {{ busy ? "处理中" : "加入词库" }}
        </button>
      </form>
    </section>

    <LoadingBlock v-if="loading" variant="list" :rows="4" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load" />
    <EmptyState v-else-if="!list.length" title="词库是空的" desc="添加后，一分钟内会开始拦截。" />
    <div v-else class="table-wrap">
      <table class="table">
        <thead>
          <tr>
            <th>词语</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in list" :key="item.id">
            <td class="word">{{ item.word }}</td>
            <td>
              <span class="badge" :class="item.enabled ? 'badge-ok' : ''">{{ item.enabled ? "启用" : "已停用" }}</span>
            </td>
            <td>
              <button
                v-if="item.enabled"
                class="btn btn-ghost btn-sm"
                type="button"
                :disabled="busy"
                @click="disable(item.id)"
              >
                停用
              </button>
              <span v-else class="muted small">不再拦截</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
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
  max-width: 620px;
}

.add-card {
  margin-bottom: 16px;
}

.add-row {
  display: flex;
  align-items: flex-end;
  gap: 12px;
}

.add-row .field {
  flex: 1;
  max-width: 360px;
}

.word {
  font-weight: 500;
}
</style>
