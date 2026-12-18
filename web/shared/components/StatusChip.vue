<script setup>
import { computed } from "vue";
import { statusMeta, enrollStatusMeta } from "../utils/format.js";

const props = defineProps({
  status: { type: String, default: "" },
  kind: { type: String, default: "activity" }
});

const meta = computed(() => (props.kind === "enroll" ? enrollStatusMeta(props.status) : statusMeta(props.status)));
</script>

<template>
  <span class="badge" :class="meta.tone">{{ meta.label }}</span>
</template>
