<script setup>
import { computed, onMounted, onUnmounted, reactive, ref, watch } from "vue";
import { RouterLink, useRoute, useRouter } from "vue-router";
import ModalDialog from "@shared/components/ModalDialog.vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import EmptyState from "@shared/components/EmptyState.vue";
import { activityApi, enrollApi, favoriteApi, reportApi, reviewApi } from "@shared/api/endpoints.js";
import {
  REASON_TYPE,
  campusLabel,
  codeText,
  countdown,
  enrollStatusMeta,
  formatDateTime,
  formatRange,
  isTight,
  relativeTime,
  statusMeta,
  typeGradient,
  typeLabel
} from "@shared/utils/format.js";
import { useAuthStore } from "@shared/stores/auth.js";
import { useToastStore } from "@shared/stores/toast.js";

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const toast = useToastStore();

const detail = ref(null);
const loading = ref(true);
const error = ref("");

const reviews = ref([]);
const reviewsLoading = ref(true);
const reviewsError = ref("");

const favorited = ref(false);
const favoriteBusy = ref(false);

const enrollOpen = ref(false);
const enrollMsg = ref("");
const enrollBusy = ref(false);
const enrollError = ref("");

const cancelOpen = ref(false);
const cancelBusy = ref(false);

const reportOpen = ref(false);
const reportBusy = ref(false);
const reportError = ref("");
const reportForm = reactive({ reasonType: "FAKE", content: "" });

const tick = ref(0);
let timer = null;

const activityId = computed(() => Number(route.params.id));
const loggedIn = computed(() => auth.isLoggedIn);

const isPublisher = computed(() => {
  const item = detail.value;
  return !!(item && auth.me && item.publisher.id === auth.me.id);
});

const deadline = computed(() => {
  tick.value;
  return countdown(detail.value ? detail.value.enrollDeadline : "");
});

const progress = computed(() => {
  const item = detail.value;
  if (!item || !item.maxNum) return 0;
  return Math.min(100, Math.round((item.enrollNum / item.maxNum) * 100));
});

const myStatus = computed(() => {
  const value = detail.value && detail.value.myEnrollmentStatus;
  return value ? enrollStatusMeta(value) : null;
});

const action = computed(() => {
  const item = detail.value;
  if (!item) return { text: "加载中", disabled: true };
  if (!loggedIn.value) return { text: "登录后报名", disabled: false, toLogin: true };
  const accountStatus = auth.me && auth.me.status;
  if (accountStatus === "BANNED_ENROLL" || accountStatus === "BANNED_ALL") {
    return { text: "账号已被限制报名", disabled: true };
  }
  if (isPublisher.value) return { text: "你发起的活动", disabled: true };
  const status = item.myEnrollmentStatus;
  if (status === "APPLYING") return { text: "已提交，等待发起人确认", disabled: true };
  if (status === "APPROVED") return { text: "你已报名，可取消", disabled: true };
  if (status === "WAITLIST") return { text: "候补中，可取消", disabled: true };
  if (!["SIGNUP", "GROUPED"].includes(item.status)) return { text: "当前不可报名", disabled: true };
  if (deadline.value.expired) return { text: "报名已截止", disabled: true };
  if (item.remainCount <= 0 && item.allowWaitlist) return { text: "加入候补", disabled: false };
  if (item.remainCount <= 0) return { text: "名额已满", disabled: true };
  return { text: "立即报名", disabled: false };
});

const canCancel = computed(
  () => !isPublisher.value && ["APPLYING", "APPROVED", "WAITLIST"].includes(detail.value && detail.value.myEnrollmentStatus)
);

async function load() {
  loading.value = true;
  error.value = "";
  try {
    detail.value = await activityApi.detail(activityId.value);
  } catch (e) {
    error.value = e.message || "活动详情加载失败";
    detail.value = null;
  } finally {
    loading.value = false;
  }
}

async function loadReviews() {
  reviewsLoading.value = true;
  reviewsError.value = "";
  try {
    const data = await reviewApi.list(activityId.value, { pageNum: 1, pageSize: 10 });
    reviews.value = data.list || [];
  } catch (e) {
    reviewsError.value = e.message || "评价加载失败";
  } finally {
    reviewsLoading.value = false;
  }
}

async function loadFavorite() {
  if (!loggedIn.value) return;
  try {
    const data = await favoriteApi.list({ pageNum: 1, pageSize: 50 });
    favorited.value = (data.list || []).some((item) => item.id === activityId.value);
  } catch (e) {
    favorited.value = false;
  }
}

async function toggleFavorite() {
  if (!loggedIn.value) {
    router.push({ path: "/login", query: { redirect: route.fullPath } });
    return;
  }
  favoriteBusy.value = true;
  try {
    const data = await favoriteApi.toggle(activityId.value);
    favorited.value = !!data.favorited;
    toast.push(data.favorited ? "已加入收藏" : "已取消收藏");
  } catch (e) {
    toast.error(e.message || codeText(e.code));
  } finally {
    favoriteBusy.value = false;
  }
}

function openEnroll() {
  if (action.value.toLogin) {
    router.push({ path: "/login", query: { redirect: route.fullPath } });
    return;
  }
  enrollError.value = "";
  enrollMsg.value = "";
  enrollOpen.value = true;
}

async function submitEnroll() {
  if (enrollMsg.value.length > 200) {
    enrollError.value = "报名留言最多 200 字";
    return;
  }
  enrollBusy.value = true;
  enrollError.value = "";
  try {
    const data = await enrollApi.enroll(activityId.value, enrollMsg.value.trim() || null);
    enrollOpen.value = false;
    toast.success(data.status === "APPLYING" ? "报名已提交，等待发起人确认" : "报名成功");
    await load();
  } catch (e) {
    enrollError.value = e.message || codeText(e.code);
    toast.error(enrollError.value);
  } finally {
    enrollBusy.value = false;
  }
}

async function confirmCancel() {
  cancelBusy.value = true;
  try {
    await enrollApi.cancel(activityId.value);
    cancelOpen.value = false;
    toast.success("已取消报名");
    await load();
  } catch (e) {
    toast.error(e.message || codeText(e.code));
  } finally {
    cancelBusy.value = false;
  }
}

function openReport() {
  if (!loggedIn.value) {
    router.push({ path: "/login", query: { redirect: route.fullPath } });
    return;
  }
  reportError.value = "";
  reportForm.reasonType = "FAKE";
  reportForm.content = "";
  reportOpen.value = true;
}

async function submitReport() {
  if (reportForm.content.trim().length < 5) {
    reportError.value = "请补充至少 5 个字的说明";
    return;
  }
  reportBusy.value = true;
  reportError.value = "";
  try {
    const record = await reportApi.create({
      targetType: "ACTIVITY",
      targetId: activityId.value,
      reasonType: reportForm.reasonType,
      content: reportForm.content.trim(),
      evidenceUrls: []
    });
    reportOpen.value = false;
    toast.success("举报已提交，可在举报进度中查看");
    router.push(`/reports/${record.id}`);
  } catch (e) {
    reportError.value = e.message || codeText(e.code);
  } finally {
    reportBusy.value = false;
  }
}

async function reloadAll() {
  await load();
  await Promise.all([loadReviews(), loadFavorite()]);
}

onMounted(() => {
  reloadAll();
  timer = window.setInterval(() => {
    tick.value += 1;
  }, 30000);
});

onUnmounted(() => {
  if (timer) window.clearInterval(timer);
});

watch(
  () => route.params.id,
  () => {
    if (route.name === "activity-detail") reloadAll();
  }
);
</script>

<template>
  <div class="container page">
    <LoadingBlock v-if="loading" :rows="3" />
    <ErrorBlock v-else-if="error" :message="error" @retry="reloadAll" />

    <template v-else-if="detail">
      <button class="back" type="button" @click="router.back()">返回</button>

      <section class="cover" :style="{ background: typeGradient(detail.type) }">
        <div class="cover-top">
          <span class="type-pill">{{ typeLabel(detail.type) }}</span>
          <span class="badge" :class="statusMeta(detail.status).tone">{{ statusMeta(detail.status).label }}</span>
          <button class="fav" type="button" :disabled="favoriteBusy" @click="toggleFavorite">
            {{ favorited ? "已收藏" : "收藏" }}
          </button>
        </div>
        <h1>{{ detail.title }}</h1>
        <div class="cover-tags">
          <span v-for="tag in detail.tags" :key="tag" class="tag">#{{ tag }}</span>
        </div>
      </section>

      <div class="layout">
        <div class="main-col">
          <section class="card card-pad block">
            <h2>活动说明</h2>
            <p class="desc">{{ detail.description || "发起人还没有补充说明。" }}</p>
            <dl class="facts">
              <div>
                <dt>时间</dt>
                <dd>{{ formatRange(detail.startTime, detail.endTime) }}</dd>
              </div>
              <div>
                <dt>地点</dt>
                <dd>{{ campusLabel(detail.campus) }} · {{ detail.place }}</dd>
              </div>
              <div v-if="detail.placeNote">
                <dt>集合说明</dt>
                <dd>{{ detail.placeNote }}</dd>
              </div>
              <div>
                <dt>报名截止</dt>
                <dd>{{ formatDateTime(detail.enrollDeadline) }}</dd>
              </div>
              <div>
                <dt>人数</dt>
                <dd class="mono-nums">{{ detail.enrollNum }} / {{ detail.maxNum }}（含发起人，最低 {{ detail.minNum }} 人成团）</dd>
              </div>
            </dl>
          </section>

          <section class="card card-pad block">
            <div class="block-head">
              <h2>活动评价</h2>
              <span class="muted">来自已到场成员</span>
            </div>
            <LoadingBlock v-if="reviewsLoading" variant="list" :rows="2" />
            <ErrorBlock v-else-if="reviewsError" :message="reviewsError" @retry="loadReviews" />
            <EmptyState v-else-if="!reviews.length" title="还没有评价" desc="活动结束后，到场成员可以留下评价。" />
            <ul v-else class="review-list">
              <li v-for="review in reviews" :key="review.id">
                <div class="review-head">
                  <span class="review-user">{{ review.fromUser.nickname }}</span>
                  <span class="score mono-nums">{{ "★".repeat(review.score) }}{{ "☆".repeat(5 - review.score) }}</span>
                  <span class="muted small">{{ relativeTime(review.createTime) }}</span>
                </div>
                <p class="review-text">{{ review.content }}</p>
              </li>
            </ul>
          </section>

          <section class="disclaimer">
            <p>
              报名与名额以服务端返回为准，页面倒计时只是提示。请在活动开始前确认时间与地点，无故缺席会影响信用分。
            </p>
            <button class="btn btn-quiet btn-sm" type="button" @click="openReport">举报这个活动</button>
          </section>
        </div>

        <aside class="side-col">
          <section class="card card-pad action-card">
            <div class="remain-line">
              <span class="remain-label">剩余名额</span>
              <span class="remain-num mono-nums" :class="{ tight: isTight(detail) }">
                {{ detail.remainCount }}
              </span>
            </div>
            <div class="bar">
              <i :style="{ width: `${progress}%` }" />
            </div>
            <p class="bar-note mono-nums">{{ detail.enrollNum }} 人已报名（含发起人），上限 {{ detail.maxNum }} 人</p>

            <p class="deadline" :class="{ expired: deadline.expired }">
              {{ deadline.text }}<span class="tiny">（倒计时仅供参考，以接口为准）</span>
            </p>

            <p v-if="myStatus && !isPublisher" class="my-status">
              你的报名状态：<span class="badge" :class="myStatus.tone">{{ myStatus.label }}</span>
            </p>
            <p v-if="detail.needConfirm" class="hint">该活动需要发起人确认，确认通过后才占用名额。</p>

            <button class="btn btn-accent btn-block" type="button" :disabled="action.disabled" @click="openEnroll">
              {{ action.text }}
            </button>
            <RouterLink v-if="isPublisher" to="/me/published" class="btn btn-ghost btn-block cancel-btn">
              去「我的发布」管理名单
            </RouterLink>
            <button
              v-if="canCancel"
              class="btn btn-ghost btn-block cancel-btn"
              type="button"
              @click="cancelOpen = true"
            >
              取消报名
            </button>

            <p v-if="detail.remainCount <= 0 && detail.allowWaitlist && ['SIGNUP', 'GROUPED'].includes(detail.status)" class="hint">
              名额已满。报名会进入候补，有人退出后按顺序补上。
            </p>
            <p v-else-if="detail.remainCount <= 0 && ['SIGNUP', 'GROUPED'].includes(detail.status)" class="hint">
              当前已满员，这个活动没有开放候补。
            </p>
          </section>

          <section class="card card-pad publisher-card">
            <span class="eyebrow">发起人</span>
            <div class="publisher">
              <RouterLink :to="`/users/${detail.publisher.id}`" class="avatar">
                {{ (detail.publisher.nickname || "同").slice(0, 1) }}
              </RouterLink>
              <div>
                <RouterLink :to="`/users/${detail.publisher.id}`" class="publisher-name">
                  {{ detail.publisher.nickname }}
                </RouterLink>
                <p class="muted small">{{ (detail.publisherProfile && detail.publisherProfile.college) || "学院未填写" }}</p>
              </div>
            </div>
            <div class="credit-row">
              <span class="badge" :class="detail.publisher.creditLevel === 'EXCELLENT' ? 'badge-ok' : 'badge'">
                信用 {{ detail.publisher.creditScore }}
              </span>
              <span class="muted small">不展示学号与联系方式</span>
            </div>
          </section>
        </aside>
      </div>
    </template>

    <ModalDialog v-if="enrollOpen" title="报名这个活动" @close="enrollOpen = false">
      <div class="modal-form">
        <p class="muted small" v-if="detail">
          {{ formatRange(detail.startTime, detail.endTime) }} · {{ detail.place }}
        </p>
        <label class="field">
          <span class="field-label">给发起人留一句话（选填，最多 200 字）</span>
          <textarea
            v-model="enrollMsg"
            class="textarea"
            maxlength="200"
            placeholder="例如：会准时到，水平一般"
          />
        </label>
        <p v-if="enrollError" class="field-error">{{ enrollError }}</p>
      </div>
      <template #footer>
        <button class="btn btn-ghost" type="button" @click="enrollOpen = false">再想想</button>
        <button class="btn btn-primary" type="button" :disabled="enrollBusy" @click="submitEnroll">
          {{ enrollBusy ? "提交中" : "确认报名" }}
        </button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="cancelOpen" title="取消报名" @close="cancelOpen = false">
      <p class="muted">
        取消后名额会立即释放。活动开始前 2 小时内取消会扣信用分，具体以服务端记录为准。
      </p>
      <template #footer>
        <button class="btn btn-ghost" type="button" @click="cancelOpen = false">保留报名</button>
        <button class="btn btn-danger" type="button" :disabled="cancelBusy" @click="confirmCancel">
          {{ cancelBusy ? "取消中" : "确认取消" }}
        </button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="reportOpen" title="举报活动" @close="reportOpen = false">
      <div class="modal-form">
        <label class="field">
          <span class="field-label">举报原因</span>
          <select v-model="reportForm.reasonType" class="select">
            <option v-for="(label, key) in REASON_TYPE" :key="key" :value="key">{{ label }}</option>
          </select>
        </label>
        <label class="field">
          <span class="field-label">补充说明（至少 5 个字）</span>
          <textarea v-model="reportForm.content" class="textarea" maxlength="300" placeholder="描述具体问题，便于运营核实" />
        </label>
        <p v-if="reportError" class="field-error">{{ reportError }}</p>
      </div>
      <template #footer>
        <button class="btn btn-ghost" type="button" @click="reportOpen = false">取消</button>
        <button class="btn btn-primary" type="button" :disabled="reportBusy" @click="submitReport">
          {{ reportBusy ? "提交中" : "提交举报" }}
        </button>
      </template>
    </ModalDialog>
  </div>
</template>

<style scoped>
.back {
  border: none;
  background: transparent;
  color: var(--ink-soft);
  font-size: 13px;
  padding: 0;
  margin-bottom: 16px;
  cursor: pointer;
}

.back:hover {
  color: var(--ink);
}

.cover {
  position: relative;
  border-radius: var(--radius-lg);
  padding: 32px;
  min-height: 180px;
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  gap: 12px;
}

.cover-top {
  position: absolute;
  top: 20px;
  left: 24px;
  right: 24px;
  display: flex;
  align-items: center;
  gap: 8px;
}

.type-pill {
  display: inline-flex;
  align-items: center;
  height: 26px;
  padding: 0 12px;
  border-radius: 100px;
  background: rgba(255, 255, 255, 0.8);
  font-size: 12px;
  font-weight: 600;
  color: #3a3c40;
}

.fav {
  margin-left: auto;
  height: 30px;
  padding: 0 14px;
  border-radius: 100px;
  border: 1px solid rgba(255, 255, 255, 0.7);
  background: rgba(255, 255, 255, 0.6);
  font-size: 12px;
  cursor: pointer;
  color: #3a3c40;
}

.cover h1 {
  font-size: 34px;
  font-weight: 600;
  letter-spacing: -0.02em;
  line-height: 1.3;
  max-width: 760px;
}

.cover-tags {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

.tag {
  font-size: 12px;
  background: rgba(255, 255, 255, 0.65);
  border-radius: 100px;
  padding: 2px 10px;
  color: #3a3c40;
}

.layout {
  display: grid;
  grid-template-columns: minmax(0, 1.8fr) minmax(280px, 0.9fr);
  gap: 24px;
  margin-top: 24px;
  align-items: start;
}

.main-col,
.side-col {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.block h2 {
  font-size: 19px;
  font-weight: 600;
}

.block-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.desc {
  margin-top: 12px;
  font-size: 15px;
  line-height: 1.8;
  color: var(--muted);
  white-space: pre-wrap;
}

.facts {
  margin: 20px 0 0;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px 24px;
  padding-top: 16px;
  border-top: 1px solid var(--line);
}

.facts dt {
  font-size: 12px;
  color: var(--ink-soft);
}

.facts dd {
  margin: 2px 0 0;
  font-size: 14px;
}

.review-list {
  list-style: none;
  margin: 12px 0 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}

.review-list li {
  padding: 14px 0;
  border-bottom: 1px solid var(--line);
}

.review-list li:last-child {
  border-bottom: none;
}

.review-head {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
}

.review-user {
  font-weight: 500;
}

.score {
  color: #c4125f;
  font-size: 12px;
  letter-spacing: 1px;
}

.review-text {
  margin-top: 6px;
  font-size: 14px;
  color: var(--muted);
  line-height: 1.7;
}

.small {
  font-size: 12px;
}

.disclaimer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  font-size: 12px;
  color: var(--ink-soft);
  padding: 4px 4px 0;
  flex-wrap: wrap;
}

.action-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.remain-line {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
}

.remain-label {
  font-size: 13px;
  color: var(--ink-soft);
}

.remain-num {
  font-size: 30px;
  font-weight: 600;
  letter-spacing: -0.02em;
}

.remain-num.tight {
  color: var(--accent);
}

.bar {
  height: 6px;
  border-radius: 100px;
  background: rgba(19, 21, 23, 0.08);
  overflow: hidden;
}

.bar i {
  display: block;
  height: 100%;
  background: var(--ink);
  border-radius: 100px;
}

.bar-note {
  font-size: 12px;
  color: var(--ink-soft);
}

.deadline {
  font-size: 13px;
  color: var(--ink);
}

.deadline.expired {
  color: var(--danger);
}

.tiny {
  font-size: 11px;
  color: var(--ink-soft);
  margin-left: 4px;
}

.my-status {
  font-size: 13px;
  display: flex;
  align-items: center;
  gap: 8px;
}

.hint {
  font-size: 12px;
  color: var(--ink-soft);
  line-height: 1.6;
}

.cancel-btn {
  margin-top: -4px;
}

.publisher-card {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.publisher {
  display: flex;
  align-items: center;
  gap: 12px;
}

.avatar {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: #f1f2f4;
  color: var(--ink);
  font-weight: 600;
  text-decoration: none;
}

.publisher-name {
  font-weight: 600;
  text-decoration: none;
  color: var(--ink);
}

.publisher-name:hover {
  text-decoration: underline;
}

.credit-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.modal-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

@media (max-width: 1023px) {
  .layout {
    grid-template-columns: 1fr;
  }

  .side-col {
    order: -1;
  }

  .cover h1 {
    font-size: 26px;
  }

  .facts {
    grid-template-columns: 1fr;
  }
}
</style>
