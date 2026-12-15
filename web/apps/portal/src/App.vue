<script setup>
import { computed, onMounted, onUnmounted } from "vue";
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

function onUnauthorized() {
  auth.logout();
  toast.error("登录已过期，请重新登录");
  const redirect = route.fullPath;
  if (route.path !== "/login") router.push({ path: "/login", query: { redirect } });
}

onMounted(async () => {
  window.addEventListener("cb:unauthorized", onUnauthorized);
  if (auth.isLoggedIn && !auth.me) {
    try {
      await auth.fetchMe();
    } catch (e) {
      /* 令牌失效由 401 事件统一处理 */
    }
  }
});

onUnmounted(() => window.removeEventListener("cb:unauthorized", onUnauthorized));
</script>

<template>
  <div class="app-shell">
    <template v-if="!bare">
      <AppHeader />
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
</style>
