<script setup>
import { computed, onMounted, ref } from "vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import { userApi } from "@shared/api/endpoints.js";
import { TAG_LIBRARY } from "@shared/utils/tags.js";
import { useToastStore } from "@shared/stores/toast.js";

const toast = useToastStore();

const loading = ref(true);
const error = ref("");
const saving = ref(false);
const selected = ref([]);

const groups = computed(() => {
  const map = new Map();
  TAG_LIBRARY.forEach((tag) => {
    if (!map.has(tag.category)) map.set(tag.category, []);
    map.get(tag.category).push(tag);
  });
  return Array.from(map.entries()).map(([name, tags]) => ({ name, tags }));
});

const valid = computed(() => selected.value.length >= 3 && selected.value.length <= 10);

async function load() {
  loading.value = true;
  error.value = "";
  try {
    const data = await userApi.interests();
    selected.value = data.tagIds || [];
  } catch (e) {
    error.value = e.message || "兴趣标签加载失败";
  } finally {
    loading.value = false;
  }
}

function toggle(id) {
  const index = selected.value.indexOf(id);
  if (index >= 0) {
    selected.value.splice(index, 1);
    return;
  }
  if (selected.value.length >= 10) {
    toast.error("最多选择 10 个标签");
    return;
  }
  selected.value.push(id);
}

async function save() {
  if (!valid.value) {
    toast.error("请选择 3–10 个标签");
    return;
  }
  saving.value = true;
  try {
    await userApi.updateInterests(selected.value);
    toast.success("兴趣标签已更新");
  } catch (e) {
    toast.error(e.message || "保存失败");
  } finally {
    saving.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div class="card card-pad">
    <div class="head">
      <h2>兴趣标签</h2>
      <span class="muted small">已选 {{ selected.length }} / 10，至少 3 个</span>
    </div>
    <p class="desc">标签会影响推荐理由的展示，不改变报名与成团规则。</p>

    <LoadingBlock v-if="loading" variant="list" :rows="3" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load" />

    <template v-else>
      <section v-for="group in groups" :key="group.name" class="group">
        <h3>{{ group.name }}</h3>
        <div class="chip-row">
          <button
            v-for="tag in group.tags"
            :key="tag.id"
            class="chip"
            :class="{ 'is-active': selected.includes(tag.id) }"
            type="button"
            @click="toggle(tag.id)"
          >
            {{ tag.name }}
          </button>
        </div>
      </section>

      <div class="foot">
        <span v-if="!valid" class="field-error">还需选择 {{ Math.max(0, 3 - selected.length) }} 个</span>
        <span v-else class="muted small">可以随时修改，保存后立即生效</span>
        <button class="btn btn-primary" type="button" :disabled="saving" @click="save">
          {{ saving ? "保存中" : "保存标签" }}
        </button>
      </div>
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

.group {
  margin-top: 24px;
}

.group h3 {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: 10px;
}

.foot {
  margin-top: 28px;
  padding-top: 16px;
  border-top: 1px solid var(--line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
</style>
