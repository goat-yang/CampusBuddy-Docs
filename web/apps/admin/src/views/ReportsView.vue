<script setup>
import { onMounted, reactive, ref } from "vue";
import ModalDialog from "@shared/components/ModalDialog.vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import EmptyState from "@shared/components/EmptyState.vue";
import Pager from "@shared/components/Pager.vue";
import { adminApi } from "@shared/api/endpoints.js";
import {
  REPORT_STATUS,
  codeText,
  formatDateTime,
  reasonTypeLabel,
  reportStatusLabel
} from "@shared/utils/format.js";
import { useToastStore } from "@shared/stores/toast.js";

const toast = useToastStore();

const summary = ref(null);
const statusFilter = ref("");
const list = ref([]);
const total = ref(0);
const pageNum = ref(1);
const pageSize = 10;
const loading = ref(true);
const error = ref("");

const target = ref(null);
const form = reactive({ action: "CONFIRM", result: "" });
const busy = ref(false);
const formError = ref("");

function closed(status) {
  return status === "CONFIRMED" || status === "DENIED" || status === "HANDLED";
}

function tone(status) {
  if (status === "CONFIRMED") return "badge-danger";
  if (status === "DENIED" || status === "HANDLED") return "badge";
  if (status === "PROCESSING") return "badge-warn";
  return "badge-warn";
}

async function load(page = pageNum.value) {
  loading.value = true;
  error.value = "";
  try {
    const query = { pageNum: page, pageSize };
    if (statusFilter.value) query.status = statusFilter.value;
    const [data, sum] = await Promise.all([
      adminApi.reports(query),
      adminApi.reportSummary().catch(() => null)
    ]);
    list.value = data.list || [];
    total.value = data.total || 0;
    pageNum.value = page;
    if (sum) summary.value = sum;
  } catch (e) {
    error.value = e.message || "举报列表加载失败";
  } finally {
    loading.value = false;
  }
}

function changeFilter(value) {
  statusFilter.value = value;
  load(1);
}

async function claim(item) {
  try {
    await adminApi.claimReport(item.id);
    toast.success("已认领，请在 24 小时时限内处理");
    await load(pageNum.value);
  } catch (e) {
    toast.error(e.message || "认领失败");
  }
}

function openHandle(item) {
  target.value = item;
  form.action = "CONFIRM";
  form.result = "";
  formError.value = "";
}

async function submit() {
  if (!target.value) return;
  if (form.result.trim().length < 2) {
    formError.value = "请填写处理结果";
    return;
  }
  busy.value = true;
  formError.value = "";
  try {
    await adminApi.handleReport(target.value.id, form.action, form.result.trim());
    toast.success(form.action === "CONFIRM" ? "已认定并记录处理结果" : "已标记为未认定");
    target.value = null;
    await load();
  } catch (e) {
    formError.value = e.message || codeText(e.code);
  } finally {
    busy.value = false;
  }
}

onMounted(async () => {
  try {
    summary.value = await adminApi.reportSummary();
  } catch (e) {
    summary.value = null;
  }
  load(1);
});
</script>

<template>
  <div>
    <header class="page-head">
      <div>
        <span class="eyebrow">举报工单</span>
        <h1>举报处理</h1>
        <p class="desc">核实后选择认定或未认定，处理结果会同步给举报人。认定后可在用户管理中调分。</p>
        <div class="chip-row">
        <button class="chip" :class="{ 'is-active': !statusFilter }" type="button" @click="changeFilter('')">
          全部
        </button>
        <button
          v-for="(label, key) in REPORT_STATUS"
          :key="key"
          class="chip"
          :class="{ 'is-active': statusFilter === key }"
          type="button"
          @click="changeFilter(key)"
        >
          {{ label }}
        </button>
        </div>
      </div>
    </header>

    <section v-if="summary" class="stats">
      <div>
        <span>未处理</span>
        <strong class="mono-nums">{{ summary.open }}</strong>
      </div>
      <div>
        <span>超过 24 小时</span>
        <strong class="mono-nums">{{ summary.overdue }}</strong>
      </div>
      <div>
        <span>平均处理时长</span>
        <strong class="mono-nums">{{ summary.avgHandleMinutes == null ? "—" : summary.avgHandleMinutes + " 分钟" }}</strong>
      </div>
    </section>

    <LoadingBlock v-if="loading" variant="list" :rows="4" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load(pageNum)" />
    <EmptyState v-else-if="!list.length" title="没有举报工单" desc="当前筛选条件下没有记录。" />
    <template v-else>
      <ul class="tickets">
        <li v-for="item in list" :key="item.id" class="ticket card card-pad">
          <div class="ticket-head">
            <span class="badge" :class="tone(item.status)">{{ reportStatusLabel(item.status) }}</span>
            <span class="badge">{{ item.targetType === "ACTIVITY" ? "活动" : "用户" }} #{{ item.targetId }}</span>
            <span class="muted small">{{ reasonTypeLabel(item.reasonType) }}</span>
            <span v-if="item.overdue" class="badge badge-danger">超过 24 小时</span>
            <span v-else-if="item.dueTime" class="muted small">时限 {{ item.dueTime }}</span>
            <span v-if="item.claimed" class="badge">已认领</span>
            <span class="muted small mono-nums ticket-time">{{ formatDateTime(item.createTime) }}</span>
          </div>
          <p class="content">{{ item.content }}</p>
          <div class="ticket-foot">
            <span class="muted small">
              处理结果：{{ item.result || "尚未处理" }}
            </span>
            <button
              v-if="!item.claimed && !closed(item.status)"
              class="btn btn-ghost btn-sm"
              type="button"
              @click="claim(item)"
            >
              认领
            </button>
            <button
              v-if="!closed(item.status)"
              class="btn btn-primary btn-sm"
              type="button"
              @click="openHandle(item)"
            >
              处理工单
            </button>
          </div>
        </li>
      </ul>
      <Pager :total="total" :page-num="pageNum" :page-size="pageSize" @change="load" />
    </template>

    <ModalDialog v-if="target" title="处理举报工单" @close="target = null">
      <div class="modal-form">
        <p class="muted small">工单 {{ target.id }} · {{ reasonTypeLabel(target.reasonType) }}</p>
        <div class="choice">
          <label class="choice-item" :class="{ 'is-active': form.action === 'CONFIRM' }">
            <input v-model="form.action" type="radio" value="CONFIRM" />
            <span>
              <strong>认定举报属实</strong>
              <em>会标记为已认定，可另行对用户调分或下架活动</em>
            </span>
          </label>
          <label class="choice-item" :class="{ 'is-active': form.action === 'DENY' }">
            <input v-model="form.action" type="radio" value="DENY" />
            <span>
              <strong>未认定</strong>
              <em>证据不足或不属于违规，工单关闭</em>
            </span>
          </label>
        </div>
        <label class="field">
          <span class="field-label">处理结果（至少 2 个字）</span>
          <textarea v-model="form.result" class="textarea" maxlength="200" placeholder="例如：已核实并下架活动，扣信用 10 分" />
        </label>
        <p v-if="formError" class="field-error">{{ formError }}</p>
      </div>
      <template #footer>
        <button class="btn btn-ghost" type="button" @click="target = null">取消</button>
        <button class="btn btn-primary" type="button" :disabled="busy" @click="submit">
          {{ busy ? "提交中" : "提交处理" }}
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

.chip-row {
  margin-top: 14px;
}

.stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.stats div {
  padding: 14px 16px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: #fff;
}

.stats span {
  display: block;
  font-size: 12px;
  color: var(--ink-soft);
}

.stats strong {
  display: block;
  margin-top: 6px;
  font-size: 20px;
  font-weight: 600;
}

.small {
  font-size: 12px;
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

.ticket-head {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.ticket-time {
  margin-left: auto;
}

.content {
  font-size: 14px;
  line-height: 1.7;
  color: var(--muted);
}

.ticket-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-top: 10px;
  border-top: 1px solid var(--line);
  flex-wrap: wrap;
}

.modal-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.choice {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.choice-item {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  border: 1px solid var(--line);
  border-radius: var(--radius-sm);
  padding: 10px 12px;
  cursor: pointer;
}

.choice-item.is-active {
  border-color: var(--ink);
}

.choice-item input {
  margin-top: 3px;
  accent-color: var(--ink);
}

.choice-item strong {
  display: block;
  font-size: 13px;
  font-weight: 600;
}

.choice-item em {
  font-style: normal;
  font-size: 12px;
  color: var(--ink-soft);
}
</style>
