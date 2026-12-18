<script setup>
import { computed } from "vue";
import { creditMeta } from "../utils/format.js";

const props = defineProps({
  level: { type: String, default: "NORMAL" },
  score: { type: Number, default: null }
});

const meta = computed(() => creditMeta(props.level));
</script>

<template>
  <span class="credit-badge" :class="meta.tone">
    信用 {{ score === null ? meta.label : score }}
    <em v-if="score !== null">{{ meta.label }}</em>
  </span>
</template>

<style scoped>
.credit-badge {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
  height: 24px;
  padding: 0 10px;
  border-radius: 100px;
  font-size: 12px;
  font-weight: 500;
  font-variant-numeric: tabular-nums;
  background: #f1f2f4;
  color: var(--muted);
}

.credit-badge em {
  font-style: normal;
  opacity: 0.75;
}

.badge-ok {
  background: rgba(31, 138, 91, 0.1);
  color: var(--ok);
}

.badge-warn {
  background: rgba(178, 107, 0, 0.1);
  color: var(--warn);
}

.badge-danger {
  background: rgba(196, 50, 43, 0.1);
  color: var(--danger);
}
</style>
