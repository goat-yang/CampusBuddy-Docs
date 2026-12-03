<script setup>
import { onMounted, onUnmounted } from "vue";

const props = defineProps({
  title: { type: String, default: "" },
  wide: { type: Boolean, default: false },
  closable: { type: Boolean, default: true }
});
const emit = defineEmits(["close"]);

function onKey(event) {
  if (event.key === "Escape" && props.closable) emit("close");
}

onMounted(() => document.addEventListener("keydown", onKey));
onUnmounted(() => document.removeEventListener("keydown", onKey));
</script>

<template>
  <div class="modal-mask" @click.self="closable && emit('close')">
    <div class="modal" :class="{ 'modal-lg': wide }" role="dialog" aria-modal="true">
      <div class="modal-head">
        <span>{{ title }}</span>
        <button v-if="closable" class="btn btn-quiet btn-sm" type="button" aria-label="关闭" @click="emit('close')">
          关闭
        </button>
      </div>
      <div class="modal-body">
        <slot />
      </div>
      <div v-if="$slots.footer" class="modal-foot">
        <slot name="footer" />
      </div>
    </div>
  </div>
</template>
