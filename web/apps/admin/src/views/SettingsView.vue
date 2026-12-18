<script setup>
import { onMounted, reactive, ref } from "vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import { adminApi } from "@shared/api/endpoints.js";
import { useToastStore } from "@shared/stores/toast.js";

const toast = useToastStore();
const loading = ref(true);
const error = ref("");
const saving = ref(false);

const FIELDS = [
  { key: "dailyPublishLimit", label: "每日发布上限", hint: "普通用户每天最多发布的场数", min: 1, max: 20 },
  { key: "clubDailyPublishLimit", label: "社团每日上限", hint: "社团账号单独计算，不影响普通用户", min: 1, max: 50 },
  { key: "banPublishBelow", label: "发布信用门槛", hint: "低于此分不能发布", min: 0, max: 100 },
  { key: "banEnrollBelow", label: "报名信用门槛", hint: "低于此分不能报名", min: 0, max: 100 },
  { key: "remindMinutes", label: "开始前提醒", hint: "站内信提前分钟数，不发送微信", min: 5, max: 180 }
];

const form = reactive({
  dailyPublishLimit: 3,
  clubDailyPublishLimit: 10,
  banPublishBelow: 60,
  banEnrollBelow: 40,
  remindMinutes: 30
});

async function load() {
  loading.value = true;
  error.value = "";
  try {
    Object.assign(form, await adminApi.settings());
  } catch (err) {
    error.value = err.message || "加载失败";
  } finally {
    loading.value = false;
  }
}

async function save() {
  saving.value = true;
  try {
    Object.assign(form, await adminApi.saveSettings({ ...form }));
    toast.success("已保存，下一次发布、报名和提醒会使用新数值");
  } catch (err) {
    toast.error(err.message || "保存失败");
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
        <span class="eyebrow">运行参数</span>
        <h1>发布与提醒</h1>
        <p class="desc">只调整这五项。没保存过时仍是每天 3 条、社团 10 条、发布 60 分、报名 40 分、提前 30 分钟。</p>
      </div>
    </header>

    <LoadingBlock v-if="loading" variant="list" :rows="4" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load" />
    <section v-else class="card card-pad">
      <div class="grid">
        <label v-for="field in FIELDS" :key="field.key" class="field">
          <span class="field-label">{{ field.label }}</span>
          <input v-model.number="form[field.key]" class="input" type="number" :min="field.min" :max="field.max" />
          <span class="hint">{{ field.hint }} · {{ field.min }} 到 {{ field.max }}</span>
        </label>
      </div>
      <div class="foot">
        <button class="btn btn-primary" type="button" :disabled="saving" @click="save">
          {{ saving ? "保存中" : "保存参数" }}
        </button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.page-head {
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

.grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px 20px;
}

.hint {
  display: block;
  margin-top: 6px;
  font-size: 12px;
  color: var(--ink-soft);
}

.foot {
  margin-top: 24px;
  display: flex;
  justify-content: flex-end;
}

@media (max-width: 767px) {
  .grid {
    grid-template-columns: 1fr;
  }
}
</style>
