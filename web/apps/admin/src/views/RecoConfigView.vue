<script setup>
import { computed, onMounted, reactive, ref } from "vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import { adminApi } from "@shared/api/endpoints.js";
import { codeText } from "@shared/utils/format.js";
import { useToastStore } from "@shared/stores/toast.js";

const toast = useToastStore();

const FIELDS = [
  { key: "tag", label: "兴趣标签", hint: "用户标签与活动标签的重合度" },
  { key: "time", label: "时间匹配", hint: "活动开始时间与用户空闲时段的接近程度" },
  { key: "geo", label: "校区距离", hint: "活动校区与用户常用校区" },
  { key: "credit", label: "信用质量", hint: "发起人信用档位" },
  { key: "hot", label: "热度", hint: "已报名人数与报名速度" },
  { key: "cf", label: "协同过滤", hint: "相似用户的历史报名" }
];

const loading = ref(true);
const error = ref("");
const saving = ref(false);
const saveError = ref("");

const form = reactive({
  weights: { tag: 0.3, time: 0.2, geo: 0.15, credit: 0.1, hot: 0.15, cf: 0.1 },
  recallSize: 200,
  cacheTtlSec: 300
});

const sum = computed(() =>
  FIELDS.reduce((acc, field) => acc + Number(form.weights[field.key] || 0), 0)
);
const sumText = computed(() => sum.value.toFixed(2));
const valid = computed(() => Math.abs(sum.value - 1) <= 0.005);

async function load() {
  loading.value = true;
  error.value = "";
  try {
    const data = await adminApi.getRecoConfig();
    Object.assign(form.weights, data.weights || {});
    form.recallSize = data.recallSize || 200;
    form.cacheTtlSec = data.cacheTtlSec || 300;
  } catch (e) {
    error.value = e.message || "推荐参数加载失败";
  } finally {
    loading.value = false;
  }
}

function onWeightChange(key, value) {
  form.weights[key] = Math.max(0, Math.min(1, Number(value) || 0));
}

function reset() {
  form.weights.tag = 0.3;
  form.weights.time = 0.2;
  form.weights.geo = 0.15;
  form.weights.credit = 0.1;
  form.weights.hot = 0.15;
  form.weights.cf = 0.1;
  saveError.value = "";
}

async function save() {
  saveError.value = "";
  if (!valid.value) {
    saveError.value = `权重之和必须为 1.00，当前为 ${sumText.value}`;
    return;
  }
  saving.value = true;
  try {
    await adminApi.saveRecoConfig({
      weights: {
        tag: Number(form.weights.tag),
        time: Number(form.weights.time),
        geo: Number(form.weights.geo),
        credit: Number(form.weights.credit),
        hot: Number(form.weights.hot),
        cf: Number(form.weights.cf)
      },
      recallSize: Number(form.recallSize),
      cacheTtlSec: Number(form.cacheTtlSec)
    });
    toast.success("推荐参数已保存");
  } catch (e) {
    saveError.value = e.message || codeText(e.code);
  } finally {
    saving.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div>
    <header class="page-head">
      <div>
        <span class="eyebrow">推荐参数</span>
        <h1>推荐权重</h1>
        <p class="desc">六项权重之和必须为 1.00，服务端会再次校验。降级开关由推荐服务侧控制，后台只调整权重。</p>
      </div>
      <span class="sum-badge" :class="{ invalid: !valid }">合计 {{ sumText }}</span>
    </header>

    <LoadingBlock v-if="loading" variant="list" :rows="4" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load" />

    <section v-else class="card card-pad">
      <div class="weights">
        <div v-for="field in FIELDS" :key="field.key" class="weight-row">
          <div class="weight-label">
            <strong>{{ field.label }}</strong>
            <span>{{ field.hint }}</span>
          </div>
          <input
            class="range"
            type="range"
            min="0"
            max="1"
            step="0.01"
            :value="form.weights[field.key]"
            @input="onWeightChange(field.key, $event.target.value)"
          />
          <input
            class="input number-input"
            v-model.number="form.weights[field.key]"
            type="number"
            min="0"
            max="1"
            step="0.05"
          />
        </div>
      </div>

      <div class="extra">
        <label class="field">
          <span class="field-label">召回数量 recallSize</span>
          <input v-model.number="form.recallSize" class="input" type="number" min="50" max="1000" step="50" />
        </label>
        <label class="field">
          <span class="field-label">缓存时间 cacheTtlSec</span>
          <input v-model.number="form.cacheTtlSec" class="input" type="number" min="30" max="3600" step="30" />
        </label>
      </div>

      <p v-if="!valid" class="warn">权重合计为 {{ sumText }}，需要调成 1.00 才能提交。</p>
      <p v-if="saveError" class="field-error">{{ saveError }}</p>

      <div class="foot">
        <button class="btn btn-ghost" type="button" @click="reset">恢复默认</button>
        <button class="btn btn-primary" type="button" :disabled="!valid || saving" @click="save">
          {{ saving ? "保存中" : "保存参数" }}
        </button>
      </div>
    </section>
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

.sum-badge {
  font-size: 14px;
  font-weight: 600;
  padding: 6px 14px;
  border-radius: 100px;
  background: rgba(31, 138, 91, 0.1);
  color: var(--ok);
  font-variant-numeric: tabular-nums;
}

.sum-badge.invalid {
  background: rgba(196, 50, 43, 0.1);
  color: var(--danger);
}

.weights {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.weight-row {
  display: grid;
  grid-template-columns: 220px minmax(0, 1fr) 96px;
  gap: 20px;
  align-items: center;
}

.weight-label strong {
  display: block;
  font-size: 14px;
  font-weight: 500;
}

.weight-label span {
  font-size: 12px;
  color: var(--ink-soft);
  line-height: 1.5;
}

.range {
  width: 100%;
  accent-color: var(--accent);
}

.number-input {
  height: 38px;
  font-size: 14px;
}

.extra {
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px solid var(--line);
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.warn {
  margin-top: 16px;
  font-size: 13px;
  color: var(--warn);
}

.foot {
  margin-top: 24px;
  display: flex;
  justify-content: flex-end;
  gap: 12px;
}

@media (max-width: 1023px) {
  .weight-row {
    grid-template-columns: 1fr 96px;
  }

  .weight-label {
    grid-column: 1 / -1;
  }

  .extra {
    grid-template-columns: 1fr;
  }
}
</style>
