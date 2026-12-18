<script setup>
import { computed, onMounted, onUnmounted, watch } from "vue";
import { useRoute, useRouter } from "vue-router";
import AppHeader from "./components/AppHeader.vue";
import AppFooter from "./components/AppFooter.vue";
import ToastHost from "@shared/components/ToastHost.vue";
import { useAuthStore } from "@shared/stores/auth.js";
import { useToastStore } from "@shared/stores/toast.js";

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const toast = useToastStore();

const bare = computed(() => !!route.meta.bare);
const restriction = computed(() => {
  const status = auth.me && auth.me.status;
  if (status === "BANNED_ENROLL") return "这个账号已被限制报名，暂时不能报名新的活动。";
  if (status === "BANNED_PUBLISH") return "这个账号已被限制发布活动。";
  return "";
});

let kicked = false;

function onUnauthorized() {
  auth.logout();
  toast.error("登录已过期，请重新登录");
  const redirect = route.fullPath;
  if (route.path !== "/login") router.push({ path: "/login", query: { redirect } });
}

function onBanned() {
  if (kicked) return;
  kicked = true;
  auth.logout();
  toast.error("账号已封禁");
  if (route.path !== "/login") router.push("/login");
}

let statusTimer = null;

function refreshMe() {
  if (!auth.isLoggedIn || document.visibilityState === "hidden") return;
  auth.fetchMe(true).catch(() => {});
}

onMounted(async () => {
  window.addEventListener("cb:unauthorized", onUnauthorized);
  window.addEventListener("cb:banned", onBanned);
  document.addEventListener("visibilitychange", refreshMe);
  statusTimer = window.setInterval(refreshMe, 10000);
  if (auth.isLoggedIn) {
    try {
      await auth.fetchMe(true);
    } catch (e) {
      /* 令牌失效由 401 事件统一处理，封禁由 cb:banned 处理 */
    }
  }
});

watch(
  () => route.fullPath,
  () => refreshMe()
);

onUnmounted(() => {
  window.removeEventListener("cb:unauthorized", onUnauthorized);
  window.removeEventListener("cb:banned", onBanned);
  document.removeEventListener("visibilitychange", refreshMe);
  if (statusTimer) window.clearInterval(statusTimer);
});
</script>

<template>
  <div class="app-shell">
    <template v-if="!bare">
      <AppHeader />
      <p v-if="restriction" class="restrict-banner">{{ restriction }}</p>
      <main class="app-main">
        <RouterView />
      </main>
      <AppFooter />
    </template>
    <RouterView v-else />
    <ToastHost />
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

.app-main {
  flex: 1;
}

.restrict-banner {
  margin: 0;
  padding: 10px 16px;
  background: #fff4e5;
  color: #8a4b08;
  text-align: center;
}
</style>
