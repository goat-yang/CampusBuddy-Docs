<script setup>
import { computed, onMounted, ref } from "vue";
import ModalDialog from "@shared/components/ModalDialog.vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import EmptyState from "@shared/components/EmptyState.vue";
import Pager from "@shared/components/Pager.vue";
import { adminApi } from "@shared/api/endpoints.js";
import {
  campusLabel,
  codeText,
  formatDateTime,
  formatRange,
  statusMeta,
  typeLabel
} from "@shared/utils/format.js";
import { useToastStore } from "@shared/stores/toast.js";

const toast = useToastStore();

const list = ref([]);
const total = ref(0);
const pageNum = ref(1);
const pageSize = 10;
const loading = ref(true);
const error = ref("");
const selectedId = ref(null);
const picked = ref([]);

const confirmAction = ref("");
const rejectReason = ref("");
const busy = ref(false);
const actionError = ref("");

const selected = computed(() => list.value.find((item) => item.id === selectedId.value) || null);

function togglePick(id) {
  picked.value = picked.value.includes(id) ? picked.value.filter((item) => item !== id) : [...picked.value, id];
}

async function passPicked() {
  if (!picked.value.length || busy.value) return;
  busy.value = true;
  try {
    const result = await adminApi.auditBatch(picked.value);
    toast.success(`已通过 ${result.passed || 0} 条，跳过 ${result.skipped || 0} 条`);
    picked.value = [];
    await load(pageNum.value);
  } catch (e) {
    toast.error(e.message || "批量通过失败");
  } finally {
    busy.value = false;
  }
}

async function load(page = pageNum.value) {
  loading.value = true;
  error.value = "";
  try {
    const data = await adminApi.pending({ pageNum: page, pageSize });
    list.value = data.list || [];
    total.value = data.total || 0;
    pageNum.value = page;
    if (!list.value.some((item) => item.id === selectedId.value)) {
      selectedId.value = list.value.length ? list.value[0].id : null;
    }
  } catch (e) {
    error.value = e.message || "待审核列表加载失败";
  } finally {
    loading.value = false;
  }
}

function openConfirm(action) {
  actionError.value = "";
  rejectReason.value = "";
  confirmAction.value = action;
}

async function submitAudit() {
  if (!selected.value) return;
  if (confirmAction.value === "REJECT" && rejectReason.value.trim().length < 5) {
    actionError.value = "驳回理由至少 5 个字";
    return;
  }
  busy.value = true;
  actionError.value = "";
  try {
    await adminApi.audit(selected.value.id, confirmAction.value, rejectReason.value.trim() || null);
    toast.success(confirmAction.value === "PASS" ? "已通过审核，活动进入报名" : "已驳回并通知发起人");
    confirmAction.value = "";
    await load();
  } catch (e) {
    actionError.value = e.message || codeText(e.code);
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
        <span class="eyebrow">审核工作台</span>
        <h1>活动审核</h1>
        <p class="desc">左侧选择待审核活动，右侧查看完整信息。通过后直接进入报名，驳回必须说明理由。</p>
      </div>
      <span class="badge">{{ total }} 条待审核</span>
    </header>

    <LoadingBlock v-if="loading" variant="list" :rows="4" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load(pageNum)" />
    <EmptyState
      v-else-if="!list.length"
      title="没有待审核的活动"
      desc="新的活动提交后会出现在这里。"
    />
    <div v-else class="layout">
      <section class="list card">
        <div class="batch-bar">
          <span class="muted small">已选 {{ picked.length }} 条</span>
          <button class="btn btn-primary btn-sm" type="button" :disabled="!picked.length || busy" @click="passPicked">
            批量通过
          </button>
        </div>
        <button
          v-for="item in list"
          :key="item.id"
          class="list-item"
          :class="{ 'is-active': selectedId === item.id }"
          type="button"
          @click="selectedId = item.id"
        >
          <span class="item-row">
            <input
              class="pick"
              type="checkbox"
              :checked="picked.includes(item.id)"
              @click.stop
              @change="togglePick(item.id)"
            />
            <span class="item-title">{{ item.title }}</span>
          </span>
          <span class="item-meta">
            {{ typeLabel(item.type) }} · {{ campusLabel(item.campus) }} · {{ item.publisher.nickname }}
          </span>
          <span class="item-time">{{ formatRange(item.startTime, item.endTime) }}</span>
        </button>
        <div class="list-foot">
          <Pager :total="total" :page-num="pageNum" :page-size="pageSize" @change="load" />
        </div>
      </section>

      <section v-if="selected" class="detail card card-pad">
        <div class="detail-head">
          <div>
            <h2>{{ selected.title }}</h2>
            <p v-if="selected.pinRequested" class="muted small">社团申请了置顶。通过审核不会自动改变推荐排序。</p>
            <p class="muted small">
              {{ typeLabel(selected.type) }} · {{ campusLabel(selected.campus) }} · 活动编号 {{ selected.id }}
            </p>
          </div>
          <span class="badge" :class="statusMeta(selected.status).tone">{{ statusMeta(selected.status).label }}</span>
        </div>

        <p class="description">{{ selected.description || "发起人没有填写说明。" }}</p>

        <dl class="facts">
          <div>
            <dt>时间</dt>
            <dd>{{ formatRange(selected.startTime, selected.endTime) }}</dd>
          </div>
          <div>
            <dt>报名截止</dt>
            <dd>{{ formatDateTime(selected.enrollDeadline) }}</dd>
          </div>
          <div>
            <dt>地点</dt>
            <dd>{{ selected.place }}</dd>
          </div>
          <div>
            <dt>集合说明</dt>
            <dd>{{ selected.placeNote || "未填写" }}</dd>
          </div>
          <div>
            <dt>人数</dt>
            <dd class="mono-nums">{{ selected.minNum }}–{{ selected.maxNum }} 人</dd>
          </div>
          <div>
            <dt>报名方式</dt>
            <dd>{{ selected.needConfirm ? "发起人确认后占名额" : "报名即占名额" }}</dd>
          </div>
          <div>
            <dt>标签</dt>
            <dd>{{ selected.tags.join("、") }}</dd>
          </div>
          <div>
            <dt>发起人</dt>
            <dd>
              {{ selected.publisher.nickname }} · 信用 {{ selected.publisher.creditScore }} ·
              {{ (selected.publisherProfile && selected.publisherProfile.college) || "学院未填写" }}
            </dd>
          </div>
        </dl>

        <div class="actions">
          <button class="btn btn-primary" type="button" @click="openConfirm('PASS')">通过审核</button>
          <button class="btn btn-danger" type="button" @click="openConfirm('REJECT')">驳回</button>
        </div>
      </section>
    </div>

    <ModalDialog
      v-if="confirmAction"
      :title="confirmAction === 'PASS' ? '确认通过审核' : '确认驳回活动'"
      @close="confirmAction = ''"
    >
      <div class="modal-form">
        <p v-if="selected" class="muted small">{{ selected.title }}</p>
        <p v-if="confirmAction === 'PASS'" class="muted">
          通过后活动立刻进入报名状态，会出现在列表与推荐中。请确认时间、地点与人数没有明显问题。
        </p>
        <template v-else>
          <p class="muted">驳回会通知发起人，活动不会对外展示。</p>
          <label class="field">
            <span class="field-label">驳回理由（至少 5 个字）</span>
            <textarea
              v-model="rejectReason"
              class="textarea"
              maxlength="200"
              placeholder="例如：地点描述不清晰，请补充具体集合位置"
            />
          </label>
        </template>
        <p v-if="actionError" class="field-error">{{ actionError }}</p>
      </div>
      <template #footer>
        <button class="btn btn-ghost" type="button" @click="confirmAction = ''">取消</button>
        <button
          class="btn"
          :class="confirmAction === 'PASS' ? 'btn-primary' : 'btn-danger'"
          type="button"
          :disabled="busy"
          @click="submitAudit"
        >
          {{ busy ? "提交中" : confirmAction === "PASS" ? "确认通过" : "确认驳回" }}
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
  max-width: 640px;
}

.small {
  font-size: 12px;
}

.layout {
  display: grid;
  grid-template-columns: 320px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.list {
  padding: 8px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.list-item {
  display: flex;
  flex-direction: column;
  gap: 3px;
  text-align: left;
  border: 1px solid transparent;
  background: transparent;
  border-radius: var(--radius-sm);
  padding: 10px 12px;
  cursor: pointer;
  color: var(--ink-soft);
}

.list-item:hover {
  background: #f7f8f9;
}

.list-item.is-active {
  background: #fff;
  border-color: var(--line);
  color: var(--ink);
  box-shadow: var(--shadow);
}

.batch-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 6px 8px 10px;
  border-bottom: 1px solid var(--line);
  margin-bottom: 4px;
}

.item-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.pick {
  width: 15px;
  height: 15px;
  margin: 0;
  accent-color: var(--accent);
  flex-shrink: 0;
}

.item-title {
  font-size: 14px;
  font-weight: 500;
  color: var(--ink);
}

.item-meta,
.item-time {
  font-size: 12px;
}

.list-foot {
  padding: 8px 4px 4px;
}

.detail-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.detail-head h2 {
  font-size: 20px;
  font-weight: 600;
}

.description {
  margin-top: 14px;
  font-size: 14px;
  line-height: 1.8;
  color: var(--muted);
  white-space: pre-wrap;
}

.facts {
  margin: 20px 0 0;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px 20px;
  padding-top: 16px;
  border-top: 1px solid var(--line);
}

.facts dt {
  font-size: 12px;
  color: var(--ink-soft);
}

.facts dd {
  margin: 3px 0 0;
  font-size: 14px;
}

.actions {
  margin-top: 24px;
  display: flex;
  gap: 12px;
  padding-top: 16px;
  border-top: 1px solid var(--line);
}

.modal-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

@media (max-width: 1023px) {
  .layout {
    grid-template-columns: 1fr;
  }

  .facts {
    grid-template-columns: 1fr;
  }
}
</style>
