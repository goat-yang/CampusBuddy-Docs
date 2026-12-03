<script setup>
import { computed } from "vue";
import { RouterLink, useRoute, useRouter } from "vue-router";
import { useAuthStore } from "@shared/stores/auth.js";
import { useToastStore } from "@shared/stores/toast.js";

const auth = useAuthStore();
const toast = useToastStore();
const route = useRoute();
const router = useRouter();

const loggedIn = computed(() => auth.isLoggedIn);
const initial = computed(() => (auth.nickname || "同学").slice(0, 1));

function logout() {
  auth.logout();
  toast.push("已退出登录");
  router.push("/login");
}
</script>

<template>
  <header class="site-head">
    <div class="container head-inner">
      <RouterLink to="/" class="brand" aria-label="CampusBuddy 首页">
        <span class="brand-dot" />
        <span class="brand-name">CampusBuddy</span>
        <span class="brand-sub">校园搭子</span>
      </RouterLink>

      <nav class="nav" aria-label="主导航">
        <RouterLink to="/activities" class="nav-link" active-class="is-active">发现活动</RouterLink>
        <RouterLink to="/publish" class="nav-link" active-class="is-active">发布活动</RouterLink>
        <RouterLink to="/me" class="nav-link" active-class="is-active">我的</RouterLink>
      </nav>

      <div class="head-right">
        <template v-if="loggedIn">
          <RouterLink to="/me/notifications" class="icon-link">消息</RouterLink>
          <RouterLink to="/me" class="avatar" :title="auth.nickname">{{ initial }}</RouterLink>
          <button class="btn btn-quiet btn-sm" type="button" @click="logout">退出</button>
        </template>
        <template v-else>
          <span class="hint">演示环境</span>
          <RouterLink :to="{ path: '/login', query: { redirect: route.fullPath } }" class="btn btn-primary btn-sm">
            登录
          </RouterLink>
        </template>
      </div>
    </div>
  </header>
</template>

<style scoped>
.site-head {
  position: sticky;
  top: 0;
  z-index: 40;
  background: rgba(247, 248, 249, 0.86);
  backdrop-filter: blur(12px);
  border-bottom: 1px solid var(--line);
}

.head-inner {
  display: flex;
  align-items: center;
  gap: 24px;
  height: 68px;
}

.brand {
  display: inline-flex;
  align-items: baseline;
  gap: 8px;
  text-decoration: none;
  color: var(--ink);
  flex-shrink: 0;
}

.brand-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: var(--accent);
  align-self: center;
}

.brand-name {
  font-size: 17px;
  font-weight: 700;
  letter-spacing: -0.01em;
}

.brand-sub {
  font-size: 12px;
  color: var(--ink-soft);
}

.nav {
  display: flex;
  align-items: center;
  gap: 4px;
  flex: 1;
}

.nav-link {
  padding: 6px 12px;
  border-radius: 100px;
  font-size: 14px;
  color: var(--ink-soft);
  text-decoration: none;
  transition: background-color 0.22s var(--ease), color 0.22s var(--ease);
}

.nav-link:hover {
  color: var(--ink);
}

.nav-link.is-active {
  color: var(--ink);
  background: #fff;
  border: 1px solid var(--line);
}

.head-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.icon-link {
  font-size: 14px;
  color: var(--ink-soft);
  text-decoration: none;
}

.icon-link:hover {
  color: var(--ink);
}

.avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--ink);
  color: #fff;
  font-size: 13px;
  text-decoration: none;
}

.hint {
  font-size: 12px;
  color: var(--ink-soft);
}

@media (max-width: 767px) {
  .brand-sub,
  .hint {
    display: none;
  }

  .head-inner {
    gap: 8px;
    height: 60px;
  }

  .nav-link {
    padding: 6px 8px;
    font-size: 13px;
  }
}
</style>
