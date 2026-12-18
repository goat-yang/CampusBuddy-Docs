<script setup>
defineProps({
  size: { type: Number, default: 320 },
  tone: { type: String, default: "accent" }
});
</script>

<template>
  <div class="orb-wrap" :style="{ width: `${size}px`, height: `${size}px` }" aria-hidden="true">
    <div class="orb orb-a" :class="tone" />
    <div class="orb orb-b" />
    <div class="orb orb-c" />
  </div>
</template>

<style scoped>
.orb-wrap {
  position: relative;
  filter: blur(0.5px);
}

.orb {
  position: absolute;
  border-radius: 50%;
  mix-blend-mode: multiply;
}

.orb-a {
  width: 62%;
  height: 62%;
  left: 8%;
  top: 6%;
  background: radial-gradient(circle at 32% 30%, #ff9ec8 0%, #f31a7c 48%, #c4125f 100%);
  animation: float-a 9s var(--ease) infinite alternate;
}

.orb-a.neutral {
  background: radial-gradient(circle at 32% 30%, #d9dde2 0%, #9aa1ab 55%, #6f767f 100%);
}

.orb-b {
  width: 48%;
  height: 48%;
  right: 4%;
  top: 22%;
  background: radial-gradient(circle at 35% 30%, #ffffff 0%, #e6e9ed 55%, #ccd1d8 100%);
  animation: float-b 11s var(--ease) infinite alternate;
}

.orb-c {
  width: 40%;
  height: 40%;
  left: 26%;
  bottom: 4%;
  background: radial-gradient(circle at 40% 35%, #f6f7f9 0%, #dfe3e8 60%, #c3c9d1 100%);
  animation: float-c 13s var(--ease) infinite alternate;
}

@keyframes float-a {
  from {
    transform: translate3d(0, 0, 0) scale(1);
  }
  to {
    transform: translate3d(4%, -5%, 0) scale(1.06);
  }
}

@keyframes float-b {
  from {
    transform: translate3d(0, 0, 0);
  }
  to {
    transform: translate3d(-6%, 4%, 0);
  }
}

@keyframes float-c {
  from {
    transform: translate3d(0, 0, 0) scale(1);
  }
  to {
    transform: translate3d(3%, -3%, 0) scale(1.04);
  }
}

@media (prefers-reduced-motion: reduce) {
  .orb {
    animation: none;
  }
}
</style>
