<script setup>
import { onMounted, reactive, ref } from "vue";
import ModalDialog from "@shared/components/ModalDialog.vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import EmptyState from "@shared/components/EmptyState.vue";
import Pager from "@shared/components/Pager.vue";
import { adminApi } from "@shared/api/endpoints.js";
import { useToastStore } from "@shared/stores/toast.js";

const toast = useToastStore();
const list = ref([]);
const total = ref(0);
const pageNum = ref(1);
const pageSize = 10;
const loading = ref(true);
const error = ref("");
const busy = ref(false);
const target = ref(null);
const form = reactive({ action: "UPHOLD", result: "" });
const formError = ref("");

async function load(page = pageNum.value) {
  loading.value = true;
  error.value = "";
  try {
    const data = await adminApi.appeals({ status: "PENDING", pageNum: page, pageSize });
    list.value = data.list || [];
    total.value = data.total || 0;
    pageNum.value = page;
  } catch (err) {
    error.value = err.message || "加载失败";
  } finally {
    loading.value = false;
  }
}

function openDecide(item, action) {
  target.value = item;
  form.action = action;
  form.result = "";
  formError.value = "";
}

async function submit() {
  if (!target.value) return;
  if (form.result.trim().length < 2) {
    formError.value = "请填写说明";
    return;
  }
  busy.value = true;
  formError.value = "";
  try {
    await adminApi.decideAppeal(target.value.id, form.action, form.result.trim());
    toast.success(form.action === "UPHOLD" ? "已冲正，原扣分记录还在" : "已驳回");
    target.value = null;
    await load(pageNum.value);
  } catch (err) {
    formError.value = err.message || "处理失败";
  } finally {
    busy.value = false;
  }
}

onMounted(() => load(1));
</script>

<template>
  <div>
    <header class="page-head">
      <div>
        <span class="eyebrow">信用申诉</span>
        <h1>扣分申诉</h1>
        <p class="desc">成立时追加一笔相反的信用流水。原来的扣分记录保留，不会被删掉。</p>
      </div>
      <span class="badge">{{ total }} 条待处理</span>
    </header>

    <LoadingBlock v-if="loading" variant="list" :rows="4" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load(pageNum)" />
    <EmptyState v-else-if="!list.length" title="没有待处理申诉" desc="同学对扣分提起申诉后会出现在这里。" />
    <template v-else>
      <ul class="tickets">
        <li v-for="item in list" :key="item.id" class="ticket card card-pad">
          <div class="ticket-head">
            <span class="badge badge-warn">待处理</span>
            <span class="muted small mono-nums">用户 {{ item.userId }} · 流水 {{ item.recordId }}</span>
            <span class="time">{{ item.createTime }}</span>
          </div>
          <p class="reason">{{ item.reason }}</p>
          <div class="ticket-foot">
            <span class="muted small">处理前原记录保持不变</span>
            <div class="actions">
              <button class="btn btn-ghost btn-sm" type="button" @click="openDecide(item, 'REJECT')">驳回</button>
              <button class="btn btn-primary btn-sm" type="button" @click="openDecide(item, 'UPHOLD')">成立并冲正</button>
            </div>
          </div>
        </li>
      </ul>
      <Pager :total="total" :page-num="pageNum" :page-size="pageSize" @change="load" />
    </template>

    <ModalDialog v-if="target" :title="form.action === 'UPHOLD' ? '成立并冲正' : '驳回申诉'" @close="target = null">
      <div class="modal-form">
        <p class="muted small">{{ target.reason }}</p>
        <label class="field">
          <span class="field-label">说明（至少 2 个字）</span>
          <textarea
            v-model="form.result"
            class="textarea"
            maxlength="200"
            :placeholder="form.action === 'UPHOLD' ? '例如：签到记录有误，恢复本次扣分' : '例如：未到场记录与发起人标记一致'"
          />
        </label>
        <p v-if="formError" class="field-error">{{ formError }}</p>
      </div>
      <template #footer>
        <button class="btn btn-ghost" type="button" @click="target = null">取消</button>
        <button class="btn btn-primary" type="button" :disabled="busy" @click="submit">
          {{ busy ? "提交中" : "确认" }}
        </button>
      </template>
    </ModalDialog>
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

.tickets {
  list-style: none;
  margin: 0 0 8px;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.ticket {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.ticket-head,
.ticket-foot,
.actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.ticket-foot {
  justify-content: space-between;
}

.time {
  margin-left: auto;
  font-size: 12px;
  color: var(--ink-soft);
}

.reason {
  margin: 0;
  font-size: 14px;
  line-height: 1.7;
}
</style>
