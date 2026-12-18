<script setup>
import { computed } from "vue";
import { RouterLink } from "vue-router";
import { typeLabel, typeGradient, campusLabel, formatRange, isTight, hasStarted } from "../utils/format.js";
import StatusChip from "./StatusChip.vue";

const props = defineProps({
  activity: { type: Object, required: true },
  showReason: { type: Boolean, default: false }
});

const emit = defineEmits(["open"]);

const remainText = computed(() => {
  if (props.activity.remainCount > 0) return `剩 ${props.activity.remainCount} 个名额`;
  return "名额已满";
});

const joinable = computed(
  () =>
    ["SIGNUP", "GROUPED"].includes(props.activity.status) &&
    props.activity.remainCount > 0 &&
    !hasStarted(props.activity)
);
</script>

<template>
  <RouterLink :to="`/activities/${activity.id}`" class="activity-card card card-hover" @click="emit('open')">
    <div class="cover" :style="{ background: typeGradient(activity.type) }">
      <span class="cover-type">{{ typeLabel(activity.type) }}</span>
      <StatusChip v-if="activity.status !== 'SIGNUP'" :status="activity.status" />
    </div>

    <div class="body">
      <h3 class="title">{{ activity.title }}</h3>

      <p v-if="showReason && activity.reason" class="reason">{{ activity.reason }}</p>

      <div class="meta">
        <span>{{ formatRange(activity.startTime, activity.endTime) }}</span>
        <span>{{ campusLabel(activity.campus) }} · {{ activity.place }}</span>
      </div>

      <div class="tags">
        <span v-for="tag in activity.tags" :key="tag" class="tag">#{{ tag }}</span>
      </div>

      <div class="progress">
        <div class="bar">
          <i :style="{ width: `${Math.min(100, (activity.enrollNum / activity.maxNum) * 100)}%` }" />
        </div>
        <span class="count mono-nums">{{ activity.enrollNum }}/{{ activity.maxNum }}</span>
      </div>

      <div class="foot">
        <span class="publisher">{{ activity.publisher.nickname }}</span>
        <span class="remain mono-nums" :class="{ tight: isTight(activity), full: !activity.remainCount }">
          {{ remainText }}
        </span>
      </div>
    </div>
  </RouterLink>
</template>

<style scoped>
.activity-card {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  text-decoration: none;
  color: inherit;
}

.cover {
  position: relative;
  height: 104px;
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 12px;
}

.cover-type {
  display: inline-flex;
  align-items: center;
  height: 26px;
  padding: 0 12px;
  border-radius: 100px;
  background: rgba(255, 255, 255, 0.78);
  font-size: 12px;
  font-weight: 600;
  color: #3a3c40;
}

.body {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px 18px 18px;
}

.title {
  font-size: 17px;
  font-weight: 600;
  line-height: 1.45;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.reason {
  font-size: 12px;
  color: #c4125f;
  background: var(--accent-soft);
  border-radius: 8px;
  padding: 6px 10px;
  line-height: 1.5;
}

.meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 13px;
  color: var(--ink-soft);
}

.tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.tag {
  font-size: 12px;
  color: var(--muted);
  background: #f5f6f7;
  border-radius: 100px;
  padding: 2px 8px;
}

.progress {
  display: flex;
  align-items: center;
  gap: 10px;
}

.bar {
  flex: 1;
  height: 4px;
  border-radius: 100px;
  background: rgba(19, 21, 23, 0.08);
  overflow: hidden;
}

.bar i {
  display: block;
  height: 100%;
  background: var(--ink);
  border-radius: 100px;
}

.count {
  font-size: 12px;
  color: var(--ink-soft);
}

.foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 12px;
  border-top: 1px solid var(--line);
  font-size: 13px;
}

.publisher {
  color: var(--muted);
}

.remain {
  color: var(--ink-soft);
}

.remain.tight {
  color: var(--accent);
  font-weight: 600;
}

.remain.full {
  color: var(--ink-soft);
}
</style>
