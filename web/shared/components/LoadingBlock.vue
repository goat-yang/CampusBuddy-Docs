<script setup>
defineProps({
  rows: { type: Number, default: 3 },
  variant: { type: String, default: "card" }
});
</script>

<template>
  <div v-if="variant === 'card'" class="grid-cards">
    <div v-for="n in rows" :key="n" class="skeleton-card card">
      <div class="skeleton cover" />
      <div class="skeleton line" style="width: 70%" />
      <div class="skeleton line" style="width: 90%" />
      <div class="skeleton line" style="width: 40%" />
    </div>
  </div>
  <div v-else class="list">
    <div v-for="n in rows" :key="n" class="skeleton row-item" />
  </div>
</template>

<style scoped>
.skeleton-card {
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.cover {
  height: 96px;
  border-radius: 10px;
}

.line {
  height: 12px;
}

.list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.row-item {
  height: 56px;
  border-radius: var(--radius-sm);
}
</style>
