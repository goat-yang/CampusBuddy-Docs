<script setup>
defineProps({
  title: { type: String, default: "这里暂时没有内容" },
  desc: { type: String, default: "" },
  actionText: { type: String, default: "" }
});
defineEmits(["action"]);
</script>

<template>
  <div class="empty-state">
    <div class="dot" />
    <h4>{{ title }}</h4>
    <p v-if="desc">{{ desc }}</p>
    <button v-if="actionText" class="btn btn-ghost btn-sm" type="button" @click="$emit('action')">
      {{ actionText }}
    </button>
  </div>
</template>

<style scoped>
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 64px 24px;
  text-align: center;
  background: #fff;
  border: 1px dashed var(--line-strong);
  border-radius: var(--radius-md);
}

.dot {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  background: radial-gradient(circle at 30% 30%, #fff, #e7e9ec 60%, #d6d9de);
}

h4 {
  font-size: 15px;
  font-weight: 600;
}

p {
  font-size: 13px;
  color: var(--ink-soft);
  max-width: 420px;
  line-height: 1.7;
}
</style>
