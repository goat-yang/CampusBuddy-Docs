<script setup>
import { computed, onMounted, onUnmounted } from "vue";
import { useRoute, useRouter } from "vue-router";
import AdminSidebar from "./components/AdminSidebar.vue";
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
  if (route.path !== "/login") router.push({ path: "/login", query: { redirect: route.fullPath } });
}

onMounted(async () => {
  window.addEventListener("cb:unauthorized", onUnauthorized);
  if (auth.isLoggedIn && !auth.me) {
    try {
      await auth.fetchMe();
    } catch (e) {
      /* 401 由事件统一处理 */
    }
  }
});

onUnmounted(() => window.removeEventListener("cb:unauthorized", onUnauthorized));
</script>

<template>
  <div v-if="bare" class="bare">
    <RouterView />
  </div>
  <div v-else class="shell">
    <AdminSidebar />
    <main class="content">
      <RouterView />
    </main>
  </div>
  <ToastHost />
</template>

<style scoped>
.shell {
  min-height: 100vh;
  display: flex;
  background: var(--bg);
}

.content {
  flex: 1;
  min-width: 0;
  padding: 32px 32px 64px;
  max-width: 1280px;
}

.bare {
  min-height: 100vh;
}

@media (max-width: 1023px) {
  .content {
    padding: 24px 20px 48px;
  }
}
</style>
