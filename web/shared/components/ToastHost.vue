<script setup>
import { useToastStore } from "../stores/toast.js";

const toast = useToastStore();
</script>

<template>
  <div class="toast-host" aria-live="polite">
    <div
      v-for="item in toast.items"
      :key="item.id"
      class="toast"
      :class="{ 'is-error': item.type === 'error', 'is-success': item.type === 'success' }"
      @click="toast.remove(item.id)"
    >
      {{ item.text }}
    </div>
  </div>
</template>
