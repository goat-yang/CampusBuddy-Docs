<script setup>
defineProps({
  message: { type: String, default: "加载失败，请稍后重试" },
  retryText: { type: String, default: "重新加载" }
});
defineEmits(["retry"]);
</script>

<template>
  <div class="error-block">
    <p class="msg">{{ message }}</p>
    <button class="btn btn-ghost btn-sm" type="button" @click="$emit('retry')">{{ retryText }}</button>
  </div>
</template>

<style scoped>
.error-block {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 14px;
  padding: 48px 24px;
  background: #fff;
  border: 1px solid rgba(196, 50, 43, 0.22);
  border-radius: var(--radius-md);
}

.msg {
  font-size: 14px;
  color: var(--danger);
  text-align: center;
}
</style>
