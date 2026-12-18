<script setup>
import { computed, onMounted, reactive, ref } from "vue";
import { RouterLink } from "vue-router";
import ModalDialog from "@shared/components/ModalDialog.vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import EmptyState from "@shared/components/EmptyState.vue";
import Pager from "@shared/components/Pager.vue";
import StatusChip from "@shared/components/StatusChip.vue";
import { activityApi, enrollApi, userApi } from "@shared/api/endpoints.js";
import { codeText, enrollStatusMeta, formatDateTime, formatRange } from "@shared/utils/format.js";
import { useAuthStore } from "@shared/stores/auth.js";
import { useToastStore } from "@shared/stores/toast.js";

const auth = useAuthStore();
const toast = useToastStore();

const list = ref([]);
const total = ref(0);
const pageNum = ref(1);
const pageSize = 6;
const loading = ref(true);
const error = ref("");

const expandedId = ref(null);
const records = reactive({});
const busyRecordId = ref(null);
const present = reactive({});

const rejectTarget = ref(null);
const rejectReason = ref("");
const rejectBusy = ref(false);

const finishBusyId = ref(null);

const expandedActivity = computed(() => list.value.find((item) => item.id === expandedId.value) || null);

function currentRecords(id) {
  return records[id] || { loading: false, error: "", list: [] };
}

function grouped(id) {
  const rows = currentRecords(id).list;
  return {
    pending: rows.filter((row) => row.status === "APPLYING"),
    approved: rows.filter((row) => row.status === "APPROVED"),
    closed: rows.filter((row) => !["APPLYING", "APPROVED"].includes(row.status))
  };
}

async function downloadRoster(item) {
  try {
    const data = await activityApi.roster(item.id);
    const blob = new Blob([data.csv || ""], { type: "text/csv;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = `roster-${item.id}.csv`;
    link.click();
    URL.revokeObjectURL(url);
  } catch (err) {
    toast.error(err.message || "导出失败");
  }
}

async function requestPin(item) {
  try {
    await activityApi.pin(item.id);
    toast.success("已提交置顶申请，推荐排序不会因此自动改变");
  } catch (err) {
    toast.error(err.message || "申请失败");
  }
}

async function removeDraft(item) {
  if (!window.confirm(`删除「${item.title}」？删除后不能恢复。`)) return;
  try {
    await activityApi.remove(item.id);
    toast.success("已删除");
    await load(pageNum.value);
  } catch (err) {
    toast.error(err.message || "删除失败");
  }
}

async function load(page = pageNum.value) {
  loading.value = true;
  error.value = "";
  try {
    const data = await userApi.myActivities("published", { pageNum: page, pageSize });
    list.value = data.list || [];
    total.value = data.total || 0;
    pageNum.value = page;
  } catch (e) {
    error.value = e.message || "发布记录加载失败";
  } finally {
    loading.value = false;
  }
}

async function loadRecords(id) {
  records[id] = { loading: true, error: "", list: [] };
  try {
    const data = await enrollApi.list(id, { pageNum: 1, pageSize: 50 });
    records[id] = { loading: false, error: "", list: data.list || [] };
  } catch (e) {
    records[id] = { loading: false, error: e.message || "名单加载失败", list: [] };
  }
}

async function toggleExpand(activity) {
  if (expandedId.value === activity.id) {
    expandedId.value = null;
    return;
  }
  expandedId.value = activity.id;
  await loadRecords(activity.id);
}

async function audit(record, action, reason) {
  busyRecordId.value = record.id;
  try {
    await enrollApi.audit(record.id, action, reason);
    if (action === "APPROVE") toast.success("已通过报名");
    else if (action === "REJECT") toast.success("已拒绝报名");
    else toast.success("已移出名单");
    await Promise.all([loadRecords(record.activityId), load()]);
  } catch (e) {
    toast.error(e.message || codeText(e.code));
  } finally {
    busyRecordId.value = null;
  }
}

function openReject(record) {
  rejectTarget.value = record;
  rejectReason.value = "";
}

async function confirmReject() {
  if (!rejectTarget.value) return;
  if (rejectReason.value.length > 200) {
    toast.error("理由最多 200 字");
    return;
  }
  rejectBusy.value = true;
  await audit(rejectTarget.value, "REJECT", rejectReason.value.trim() || null);
  rejectBusy.value = false;
  rejectTarget.value = null;
}

function togglePresent(record) {
  present[record.id] = !present[record.id];
}

function checkedCount(id) {
  const rows = currentRecords(id).list.filter((row) => row.status === "APPROVED");
  return rows.filter((row) => present[row.id]).length;
}

async function submitFinish(activity) {
  const rows = currentRecords(activity.id).list.filter((row) => row.status === "APPROVED" && present[row.id]);
  if (!rows.length) {
    toast.error("请至少标记一位到场的同学");
    return;
  }
  finishBusyId.value = activity.id;
  try {
    await enrollApi.finish(
      activity.id,
      rows.map((row) => ({ userId: row.user.id, present: true }))
    );
    toast.success("已提交，未标记的人保持待结算");
    await Promise.all([loadRecords(activity.id), load()]);
  } catch (e) {
    toast.error(e.message || codeText(e.code));
  } finally {
    finishBusyId.value = null;
  }
}

onMounted(() => load(1));
</script>

<template>
  <div class="card card-pad">
    <div class="head">
      <h2>我的发布</h2>
      <span class="muted small">共 {{ total }} 个活动</span>
    </div>
    <p class="desc">展开可以审核待确认报名、查看签到码，并在活动结束后标记到场。未标记的人保持待结算。</p>

    <LoadingBlock v-if="loading" variant="list" :rows="3" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load(pageNum)" />
    <EmptyState
      v-else-if="!list.length"
      title="还没有发布过活动"
      desc="发起一次活动，审核通过后就能招募搭子。"
      action-text="发布活动"
      @action="$router.push('/publish')"
    />
    <template v-else>
      <ul class="pub-list">
        <li v-for="item in list" :key="item.id" class="pub-item">
          <div class="pub-head">
            <div class="pub-main">
              <RouterLink :to="`/activities/${item.id}`" class="pub-title">{{ item.title }}</RouterLink>
              <div class="pub-meta">
                <StatusChip :status="item.status" />
                <span class="muted small">{{ formatRange(item.startTime, item.endTime) }}</span>
                <span class="muted small mono-nums">{{ item.enrollNum }}/{{ item.maxNum }} 人（含你）</span>
              </div>
            </div>
            <div class="pub-actions">
              <button class="btn btn-ghost btn-sm" type="button" @click="downloadRoster(item)">导出名单</button>
              <button
                v-if="auth.role === 'CLUB'"
                class="btn btn-ghost btn-sm"
                type="button"
                @click="requestPin(item)"
              >
                申请置顶
              </button>
              <button
                v-if="item.status === 'DRAFT' || item.status === 'REJECTED'"
                class="btn btn-ghost btn-sm"
                type="button"
                @click="removeDraft(item)"
              >
                删除
              </button>
              <button class="btn btn-ghost btn-sm" type="button" @click="toggleExpand(item)">
                {{ expandedId === item.id ? "收起名单" : "管理名单" }}
              </button>
            </div>
          </div>

          <div v-if="expandedId === item.id" class="drawer">
            <div class="drawer-top">
              <span class="muted small">
                签到码 <strong class="mono-nums">{{ String(item.id).slice(-4) }}</strong>，到场同学报给发起人即可。人数含你自己，下面的已通过是另外报名的同学。
              </span>
              <span class="muted small">报名截止 {{ formatDateTime(item.enrollDeadline) }}</span>
            </div>

            <LoadingBlock v-if="currentRecords(item.id).loading" variant="list" :rows="2" />
            <ErrorBlock
              v-else-if="currentRecords(item.id).error"
              :message="currentRecords(item.id).error"
              @retry="loadRecords(item.id)"
            />
            <template v-else>
              <section class="group">
                <h3>待确认 <span class="mono-nums">{{ grouped(item.id).pending.length }}</span></h3>
                <p v-if="!grouped(item.id).pending.length" class="muted small">没有待确认的报名。</p>
                <ul v-else class="rows">
                  <li v-for="record in grouped(item.id).pending" :key="record.id" class="row">
                    <div class="who">
                      <span class="name">{{ record.user.nickname }}</span>
                      <span class="muted small">{{ record.user.college || "学院未填写" }} · 信用 {{ record.user.creditScore }}</span>
                      <p v-if="record.applyMsg" class="msg">“{{ record.applyMsg }}”</p>
                    </div>
                    <div class="row-actions">
                      <button
                        class="btn btn-primary btn-sm"
                        type="button"
                        :disabled="busyRecordId === record.id"
                        @click="audit(record, 'APPROVE')"
                      >
                        通过
                      </button>
                      <button class="btn btn-ghost btn-sm" type="button" @click="openReject(record)">拒绝</button>
                    </div>
                  </li>
                </ul>
              </section>

              <section class="group">
                <h3>已通过 <span class="mono-nums">{{ grouped(item.id).approved.length }}</span></h3>
                <p v-if="!grouped(item.id).approved.length" class="muted small">还没有通过的报名。</p>
                <ul v-else class="rows">
                  <li v-for="record in grouped(item.id).approved" :key="record.id" class="row">
                    <label class="who check">
                      <input
                        type="checkbox"
                        :checked="!!present[record.id]"
                        @change="togglePresent(record)"
                      />
                      <span>
                        <span class="name">{{ record.user.nickname }}</span>
                        <span class="muted small">{{ record.user.college || "学院未填写" }}</span>
                        <span v-if="record.user.id === item.publisher.id" class="badge">发起人</span>
                      </span>
                    </label>
                    <button
                      v-if="record.user.id !== item.publisher.id"
                      class="btn btn-quiet btn-sm"
                      type="button"
                      :disabled="busyRecordId === record.id"
                      @click="audit(record, 'REMOVE')"
                    >
                      移出
                    </button>
                  </li>
                </ul>
              </section>

              <section v-if="grouped(item.id).closed.length" class="group">
                <h3>其他记录</h3>
                <ul class="rows">
                  <li v-for="record in grouped(item.id).closed" :key="record.id" class="row">
                    <div class="who">
                      <span class="name">{{ record.user.nickname }}</span>
                      <span class="badge" :class="enrollStatusMeta(record.status).tone">
                        {{ enrollStatusMeta(record.status).label }}
                      </span>
                    </div>
                  </li>
                </ul>
              </section>

              <div class="finish">
                <div>
                  <p class="finish-title">活动结束结算</p>
                  <p class="muted small">
                    勾选实际到场的同学后提交。没有勾选的人不会被标记为到场，保持待结算。
                  </p>
                </div>
                <button
                  class="btn btn-primary btn-sm"
                  type="button"
                  :disabled="finishBusyId === item.id || !checkedCount(item.id)"
                  @click="submitFinish(item)"
                >
                  {{ finishBusyId === item.id ? "提交中" : `提交到场（${checkedCount(item.id)}）` }}
                </button>
              </div>
            </template>
          </div>
        </li>
      </ul>
      <Pager :total="total" :page-num="pageNum" :page-size="pageSize" @change="load" />
    </template>

    <ModalDialog v-if="rejectTarget" title="拒绝这条报名" @close="rejectTarget = null">
      <div class="modal-form">
        <p class="muted small">
          {{ rejectTarget.user.nickname }} 的报名。理由会随通知发送，可以不填但建议说明原因。
        </p>
        <label class="field">
          <span class="field-label">拒绝理由（选填，最多 200 字）</span>
          <textarea v-model="rejectReason" class="textarea" maxlength="200" placeholder="例如：人数已满，下次再约" />
        </label>
      </div>
      <template #footer>
        <button class="btn btn-ghost" type="button" @click="rejectTarget = null">取消</button>
        <button class="btn btn-danger" type="button" :disabled="rejectBusy" @click="confirmReject">
          {{ rejectBusy ? "提交中" : "确认拒绝" }}
        </button>
      </template>
    </ModalDialog>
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

.pub-list {
  list-style: none;
  margin: 20px 0 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.pub-item {
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  overflow: hidden;
}

.pub-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 16px;
  flex-wrap: wrap;
}

.pub-main {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.pub-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
  margin-left: auto;
}

.pub-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ink);
  text-decoration: none;
}

.pub-title:hover {
  text-decoration: underline;
}

.pub-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.drawer {
  border-top: 1px solid var(--line);
  background: #fbfbfc;
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.drawer-top {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.group h3 {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
}

.rows {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-sm);
  padding: 10px 12px;
  flex-wrap: wrap;
}

.who {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 13px;
}

.who.check {
  flex-direction: row;
  align-items: center;
  gap: 10px;
  cursor: pointer;
}

.who.check input {
  width: 16px;
  height: 16px;
  accent-color: var(--accent);
}

.name {
  font-weight: 500;
}

.msg {
  margin-top: 4px;
  font-size: 12px;
  color: var(--ink-soft);
  line-height: 1.6;
}

.row-actions {
  display: flex;
  gap: 8px;
}

.finish {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding-top: 16px;
  border-top: 1px dashed var(--line);
  flex-wrap: wrap;
}

.finish-title {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: 4px;
}

.modal-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
</style>
