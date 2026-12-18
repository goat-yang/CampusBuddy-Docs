<script setup>
import { computed } from "vue";

const props = defineProps({
  total: { type: Number, default: 0 },
  pageNum: { type: Number, default: 1 },
  pageSize: { type: Number, default: 10 }
});
const emit = defineEmits(["change"]);

const pages = computed(() => Math.max(1, Math.ceil(props.total / props.pageSize)));

function go(page) {
  if (page < 1 || page > pages.value || page === props.pageNum) return;
  emit("change", page);
}
</script>

<template>
  <div v-if="total > pageSize" class="pager">
    <button class="btn btn-ghost btn-sm" type="button" :disabled="pageNum <= 1" @click="go(pageNum - 1)">
      上一页
    </button>
    <span class="info mono-nums">{{ pageNum }} / {{ pages }} 页 · 共 {{ total }} 条</span>
    <button class="btn btn-ghost btn-sm" type="button" :disabled="pageNum >= pages" @click="go(pageNum + 1)">
      下一页
    </button>
  </div>
</template>

<style scoped>
.pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16px;
  margin-top: 32px;
}

.info {
  font-size: 13px;
  color: var(--ink-soft);
}
</style>
