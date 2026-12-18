<script setup>
import { reactive, ref, watch } from "vue";
import { useRoute, useRouter } from "vue-router";
import ActivityCard from "@shared/components/ActivityCard.vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import EmptyState from "@shared/components/EmptyState.vue";
import Pager from "@shared/components/Pager.vue";
import { activityApi } from "@shared/api/endpoints.js";
import { trackClick, trackImpressions } from "@shared/api/recoTrack.js";
import DateTimeField from "@shared/components/DateTimeField.vue";
import { CAMPUS_LABEL, TYPE_LABEL, parseTime, toApiTime } from "@shared/utils/format.js";

const route = useRoute();
const router = useRouter();

const TYPES = Object.keys(TYPE_LABEL);
const TIME_OPTIONS = [
  { value: "", label: "全部时间" },
  { value: "tonight", label: "今晚" },
  { value: "tomorrow", label: "明天" },
  { value: "week", label: "本周内" },
  { value: "custom", label: "自定义" }
];
const SORT_OPTIONS = [
  { value: "time", label: "时间优先" },
  { value: "hot", label: "热度优先" },
  { value: "credit", label: "发起人信用优先" },
  { value: "distance", label: "本校区优先" }
];
const CREDIT_OPTIONS = [
  { value: "", label: "不限信用" },
  { value: "60", label: "信用 60 分以上" },
  { value: "80", label: "信用 80 分以上" },
  { value: "90", label: "信用 90 分以上" }
];

const state = reactive({
  type: "",
  campus: "",
  timeRange: "",
  sort: "time",
  keyword: "",
  pageNum: 1,
  pageSize: 12,
  startFrom: "",
  startTo: "",
  minCredit: "",
  onlyOpen: ""
});

const keywordInput = ref("");
const customFrom = ref("");
const customTo = ref("");
const list = ref([]);
const total = ref(0);
const loading = ref(true);
const error = ref("");

function syncFromQuery() {
  const q = route.query;
  state.type = q.type || "";
  state.campus = q.campus || "";
  state.timeRange = q.timeRange || "";
  state.sort = q.sort || "time";
  state.keyword = q.keyword || "";
  state.pageNum = Number(q.pageNum) || 1;
  state.startFrom = q.startFrom || "";
  state.startTo = q.startTo || "";
  state.minCredit = q.minCredit || "";
  state.onlyOpen = q.onlyOpen || "";
  keywordInput.value = state.keyword;
  customFrom.value = state.startFrom ? state.startFrom.replace(" ", "T").slice(0, 16) : "";
  customTo.value = state.startTo ? state.startTo.replace(" ", "T").slice(0, 16) : "";
}

function pushQuery(patch, keepPage) {
  const next = { ...route.query, ...patch };
  if (!keepPage) delete next.pageNum;
  Object.keys(next).forEach((key) => {
    if (next[key] === "" || next[key] === undefined || next[key] === null) delete next[key];
  });
  router.push({ path: "/activities", query: next });
}

async function load() {
  loading.value = true;
  error.value = "";
  const query = {
    pageNum: state.pageNum,
    pageSize: state.pageSize,
    sort: state.sort
  };
  if (state.type) query.type = state.type;
  if (state.campus) query.campus = state.campus;
  if (state.minCredit) query.minCredit = state.minCredit;
  if (state.onlyOpen === "true") query.onlyOpen = "true";
  if (state.keyword) query.keyword = state.keyword;
  if (state.timeRange) query.timeRange = state.timeRange;
  if (state.timeRange === "custom") {
    if (state.startFrom) query.startFrom = state.startFrom;
    if (state.startTo) query.startTo = state.startTo;
  }
  try {
    const data = await activityApi.list(query);
    list.value = data.list || [];
    total.value = data.total || 0;
    trackImpressions(list.value, "search");
  } catch (e) {
    error.value = e.message || "活动列表加载失败";
    list.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

watch(
  () => route.query,
  () => {
    syncFromQuery();
    load();
  },
  { immediate: true }
);

function search() {
  pushQuery({ keyword: keywordInput.value.trim() });
}

function applyCustomTime() {
  pushQuery({
    timeRange: "custom",
    startFrom: customFrom.value ? toApiTime(parseTime(customFrom.value)) : "",
    startTo: customTo.value ? toApiTime(parseTime(customTo.value)) : ""
  });
}

function clearAll() {
  router.push({ path: "/activities" });
}

const hasFilter = () =>
  !!(state.type || state.campus || state.timeRange || state.keyword || state.sort !== "time" || state.minCredit || state.onlyOpen);
</script>

<template>
  <div class="container page">
    <header class="list-head">
      <div>
        <span class="eyebrow">活动列表</span>
        <h1>找个搭子，现在出发</h1>
        <p class="desc">审核通过的活动才会出现在这里，名额与截止时间以接口返回为准。</p>
      </div>
      <button v-if="hasFilter()" class="btn btn-quiet btn-sm" type="button" @click="clearAll">
        清除筛选
      </button>
    </header>

    <section class="filters card card-pad">
      <div class="filter-row">
        <span class="filter-label">类型</span>
        <div class="chip-row">
          <button class="chip" :class="{ 'is-active': !state.type }" type="button" @click="pushQuery({ type: '' })">
            全部
          </button>
          <button
            v-for="type in TYPES"
            :key="type"
            class="chip"
            :class="{ 'is-active': state.type === type }"
            type="button"
            @click="pushQuery({ type })"
          >
            {{ TYPE_LABEL[type] }}
          </button>
        </div>
      </div>

      <div class="filter-grid">
        <label class="field">
          <span class="field-label">校区</span>
          <select class="select" :value="state.campus" @change="pushQuery({ campus: $event.target.value })">
            <option value="">我的校区</option>
            <option value="ALL">全部校区</option>
            <option v-for="(label, key) in CAMPUS_LABEL" :key="key" :value="key">{{ label }}</option>
          </select>
        </label>

        <label class="field">
          <span class="field-label">时间范围</span>
          <select class="select" :value="state.timeRange" @change="pushQuery({ timeRange: $event.target.value })">
            <option v-for="item in TIME_OPTIONS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>

        <label class="field">
          <span class="field-label">排序</span>
          <select class="select" :value="state.sort" @change="pushQuery({ sort: $event.target.value })">
            <option v-for="item in SORT_OPTIONS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>

        <label class="field">
          <span class="field-label">发起人信用</span>
          <select class="select" :value="state.minCredit" @change="pushQuery({ minCredit: $event.target.value })">
            <option v-for="item in CREDIT_OPTIONS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>

        <label class="field">
          <span class="field-label">名额</span>
          <select class="select" :value="state.onlyOpen" @change="pushQuery({ onlyOpen: $event.target.value })">
            <option value="">不限名额</option>
            <option value="true">只看还有名额</option>
          </select>
        </label>

        <div class="field">
          <span class="field-label">关键词</span>
          <div class="search-row">
            <input
              v-model="keywordInput"
              class="input"
              type="search"
              maxlength="40"
              placeholder="标题、地点或标签"
              @keyup.enter="search"
            />
            <button class="btn btn-primary" type="button" @click="search">搜索</button>
          </div>
        </div>
      </div>

      <div v-if="state.timeRange === 'custom'" class="custom-row">
        <label class="field">
          <span class="field-label">开始时间不早于</span>
          <DateTimeField v-model="customFrom" placeholder="不限" />
        </label>
        <label class="field">
          <span class="field-label">开始时间不晚于</span>
          <DateTimeField v-model="customTo" placeholder="不限" />
        </label>
        <button class="btn btn-ghost" type="button" @click="applyCustomTime">应用时间</button>
      </div>
    </section>

    <section class="section results">
      <div class="result-head">
        <span class="muted">共 {{ total }} 个活动</span>
        <span v-if="state.keyword" class="muted">关键词：{{ state.keyword }}</span>
      </div>

      <LoadingBlock v-if="loading" :rows="6" />
      <ErrorBlock v-else-if="error" :message="error" @retry="load" />
      <EmptyState
        v-else-if="!list.length"
        title="没有符合条件的活动"
        desc="试着放宽时间范围或换一个校区，也可以自己发起一个。"
        action-text="清除筛选"
        @action="clearAll"
      />
      <template v-else>
        <div class="grid-cards">
          <ActivityCard
            v-for="(item, index) in list"
            :key="item.id"
            :activity="item"
            @open="trackClick(item, index, 'search')"
          />
        </div>
        <Pager
          :total="total"
          :page-num="state.pageNum"
          :page-size="state.pageSize"
          @change="(page) => pushQuery({ pageNum: page }, true)"
        />
      </template>
    </section>
  </div>
</template>

<style scoped>
.list-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.list-head h1 {
  margin-top: 8px;
  font-size: 36px;
  font-weight: 600;
  letter-spacing: -0.02em;
}

.desc {
  margin-top: 6px;
  font-size: 14px;
  color: var(--ink-soft);
}

.filters {
  margin-top: 28px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.filter-row {
  display: flex;
  gap: 16px;
  align-items: flex-start;
}

.filter-label {
  flex-shrink: 0;
  padding-top: 7px;
  font-size: 13px;
  color: var(--ink-soft);
}

.filter-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.search-row {
  display: flex;
  gap: 8px;
}

.search-row .input {
  flex: 1;
}

.search-row .btn {
  height: 44px;
  flex-shrink: 0;
}

.custom-row {
  display: flex;
  align-items: flex-end;
  gap: 16px;
  flex-wrap: wrap;
  padding-top: 16px;
  border-top: 1px dashed var(--line);
}

.custom-row .field {
  min-width: 220px;
}

.result-head {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  margin-bottom: 16px;
}

@media (max-width: 1023px) {
  .filter-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 767px) {
  .list-head h1 {
    font-size: 28px;
  }

  .filter-grid {
    grid-template-columns: 1fr;
  }

  .filter-row {
    flex-direction: column;
    gap: 8px;
  }
}
</style>
