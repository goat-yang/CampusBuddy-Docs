<script setup>
import { computed, nextTick, onUnmounted, ref, watch } from "vue";
import { parseTime } from "@shared/utils/format.js";

const props = defineProps({
  modelValue: { type: String, default: "" },
  placeholder: { type: String, default: "请选择时间" },
  invalid: { type: Boolean, default: false }
});

const emit = defineEmits(["update:modelValue"]);

const WEEKDAYS = ["日", "一", "二", "三", "四", "五", "六"];
const HOURS = Array.from({ length: 24 }, (_, hour) => hour);
const MINUTE_STEP = [0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55];

const open = ref(false);
const sheetRef = ref(null);
const viewYear = ref(2026);
const viewMonth = ref(0);
const picked = ref(null);

const pad = (value) => String(value).padStart(2, "0");

function formatLabel(value) {
  const date = parseTime(value);
  if (!date) return "";
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

const label = computed(() => formatLabel(props.modelValue) || props.placeholder);
const filled = computed(() => Boolean(formatLabel(props.modelValue)));

function roundToStep(date) {
  const next = new Date(date);
  const rounded = Math.round(next.getMinutes() / 5) * 5;
  next.setSeconds(0, 0);
  if (rounded >= 60) {
    next.setHours(next.getHours() + 1, 0, 0, 0);
  } else {
    next.setMinutes(rounded, 0, 0);
  }
  return next;
}

const minuteOptions = computed(() => {
  const current = picked.value ? picked.value.getMinutes() : 0;
  return [...new Set([...MINUTE_STEP, current])].sort((a, b) => a - b);
});

const monthLabel = computed(() => `${viewYear.value}年${viewMonth.value + 1}月`);

const cells = computed(() => {
  const leading = new Date(viewYear.value, viewMonth.value, 1).getDay();
  const count = new Date(viewYear.value, viewMonth.value + 1, 0).getDate();
  return [...Array(leading).fill(null), ...Array.from({ length: count }, (_, index) => index + 1)];
});

const preview = computed(() => {
  if (!picked.value) return "";
  const date = picked.value;
  return `${date.getMonth() + 1}月${date.getDate()}日 ${pad(date.getHours())}:${pad(date.getMinutes())}`;
});

function shiftMonth(delta) {
  const next = new Date(viewYear.value, viewMonth.value + delta, 1);
  viewYear.value = next.getFullYear();
  viewMonth.value = next.getMonth();
}

function selectDay(day) {
  if (!day || !picked.value) return;
  const next = new Date(picked.value);
  next.setFullYear(viewYear.value, viewMonth.value, day);
  picked.value = next;
}

function selectHour(hour) {
  const next = new Date(picked.value);
  next.setHours(hour);
  picked.value = next;
}

function selectMinute(minute) {
  const next = new Date(picked.value);
  next.setMinutes(minute, 0, 0);
  picked.value = next;
}

function sameDay(day) {
  if (!day || !picked.value) return false;
  return (
    picked.value.getFullYear() === viewYear.value &&
    picked.value.getMonth() === viewMonth.value &&
    picked.value.getDate() === day
  );
}

function isToday(day) {
  if (!day) return false;
  const now = new Date();
  return now.getFullYear() === viewYear.value && now.getMonth() === viewMonth.value && now.getDate() === day;
}

function onKey(event) {
  if (event.key === "Escape") close();
}

function lockPage(locked) {
  document.body.style.overflow = locked ? "hidden" : "";
  if (locked) document.addEventListener("keydown", onKey);
  else document.removeEventListener("keydown", onKey);
}

watch(open, (value) => lockPage(value));
onUnmounted(() => lockPage(false));

async function openPicker() {
  const current = parseTime(props.modelValue);
  picked.value = current ? new Date(current) : roundToStep(new Date(Date.now() + 60 * 60 * 1000));
  viewYear.value = picked.value.getFullYear();
  viewMonth.value = picked.value.getMonth();
  open.value = true;
  await nextTick();
  sheetRef.value?.querySelectorAll(".dt-col .is-on").forEach((node) => {
    node.scrollIntoView({ block: "center" });
  });
}

function close() {
  open.value = false;
}

function confirm() {
  const date = picked.value;
  if (!date) return;
  emit(
    "update:modelValue",
    `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
  );
  close();
}
</script>

<template>
  <button
    class="input dt-trigger"
    :class="{ 'is-error': invalid, 'is-empty': !filled }"
    type="button"
    @click="openPicker"
  >
    {{ label }}
  </button>

  <Teleport to="body">
    <div v-if="open" class="dt-mask" @click.self="close">
      <div ref="sheetRef" class="dt-sheet" role="dialog" aria-modal="true" aria-label="选择时间">
        <div class="dt-month">
          <button class="dt-nav" type="button" aria-label="上个月" @click="shiftMonth(-1)">‹</button>
          <strong>{{ monthLabel }}</strong>
          <button class="dt-nav" type="button" aria-label="下个月" @click="shiftMonth(1)">›</button>
        </div>

        <div class="dt-week">
          <span v-for="day in WEEKDAYS" :key="day">{{ day }}</span>
        </div>
        <div class="dt-days">
          <button
            v-for="(day, index) in cells"
            :key="index"
            class="dt-day"
            :class="{ 'is-on': sameDay(day), 'is-today': isToday(day), 'is-pad': !day }"
            type="button"
            :disabled="!day"
            @click="selectDay(day)"
          >
            {{ day || "" }}
          </button>
        </div>

        <div class="dt-time-head">
          <span>时</span>
          <span>分</span>
        </div>
        <div class="dt-cols">
          <div class="dt-col">
            <button
              v-for="hour in HOURS"
              :key="hour"
              type="button"
              :class="{ 'is-on': picked && picked.getHours() === hour }"
              @click="selectHour(hour)"
            >
              {{ pad(hour) }}
            </button>
          </div>
          <div class="dt-col">
            <button
              v-for="minute in minuteOptions"
              :key="minute"
              type="button"
              :class="{ 'is-on': picked && picked.getMinutes() === minute }"
              @click="selectMinute(minute)"
            >
              {{ pad(minute) }}
            </button>
          </div>
        </div>

        <p class="dt-preview">已选 {{ preview }}</p>
        <div class="dt-actions">
          <button class="btn btn-ghost" type="button" @click="close">取消</button>
          <button class="btn btn-primary" type="button" @click="confirm">确定</button>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<style scoped>
.dt-trigger {
  text-align: left;
  cursor: pointer;
}

.dt-trigger.is-empty {
  color: var(--ink-soft);
}

.dt-mask {
  position: fixed;
  inset: 0;
  z-index: 160;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  padding: 12px 12px calc(12px + env(safe-area-inset-bottom));
  background: rgba(19, 21, 23, 0.42);
}

.dt-sheet {
  width: min(420px, 100%);
  max-height: min(92dvh, 680px);
  overflow: auto;
  overscroll-behavior: contain;
  padding: 16px 16px 14px;
  border-radius: 16px;
  background: #fff;
  box-shadow: 0 24px 64px rgba(19, 21, 23, 0.18);
}

.dt-month {
  display: grid;
  grid-template-columns: 44px 1fr 44px;
  align-items: center;
  margin-bottom: 8px;
}

.dt-month strong {
  text-align: center;
  font-size: 16px;
  font-weight: 600;
}

.dt-nav,
.dt-day,
.dt-col button {
  border: 0;
  background: transparent;
  color: var(--ink);
  font-family: inherit;
  cursor: pointer;
}

.dt-nav {
  height: 36px;
  border-radius: 8px;
  font-size: 22px;
  line-height: 1;
}

.dt-nav:hover,
.dt-day:hover:not(:disabled),
.dt-col button:hover {
  background: #f3f4f5;
}

.dt-week,
.dt-days {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
}

.dt-week span {
  height: 28px;
  text-align: center;
  font-size: 12px;
  color: var(--ink-soft);
}

.dt-day {
  height: 36px;
  border-radius: 8px;
  font-size: 14px;
}

.dt-day.is-today:not(.is-on) {
  box-shadow: inset 0 0 0 1px var(--line-strong);
}

.dt-day.is-on,
.dt-col button.is-on {
  background: var(--ink);
  color: #fff;
}

.dt-day.is-on:hover,
.dt-col button.is-on:hover {
  background: #000;
}

.dt-day.is-pad {
  visibility: hidden;
}

.dt-time-head,
.dt-cols {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.dt-time-head {
  margin-top: 12px;
}

.dt-time-head span {
  text-align: center;
  font-size: 12px;
  color: var(--ink-soft);
}

.dt-col {
  height: 160px;
  overflow: auto;
  overscroll-behavior: contain;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: #f7f8f9;
}

.dt-col button {
  display: block;
  width: 100%;
  height: 40px;
  font-size: 15px;
  font-variant-numeric: tabular-nums;
}

.dt-preview {
  margin: 12px 0 0;
  text-align: center;
  font-size: 13px;
  color: var(--ink-soft);
}

.dt-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 12px;
}

@media (min-width: 720px) {
  .dt-mask {
    align-items: center;
  }
}
</style>
