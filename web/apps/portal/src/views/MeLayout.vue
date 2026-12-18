<script setup>
import { computed, onMounted } from "vue";
import { RouterLink } from "vue-router";
import CreditBadge from "@shared/components/CreditBadge.vue";
import { useAuthStore } from "@shared/stores/auth.js";

const auth = useAuthStore();

const navs = [
  { to: "/me/profile", label: "我的资料" },
  { to: "/me/interests", label: "兴趣标签" },
  { to: "/me/credit", label: "信用流水" },
  { to: "/me/enrollments", label: "我的报名" },
  { to: "/me/published", label: "我的发布" },
  { to: "/me/favorites", label: "我的收藏" },
  { to: "/me/footprints", label: "浏览足迹" },
  { to: "/me/notifications", label: "消息中心" }
];

const me = computed(() => auth.me);

onMounted(() => {
  if (!auth.me) {
    auth.fetchMe().catch(() => {});
  }
});
</script>

<template>
  <div class="container page">
    <section class="profile-head card card-pad">
      <div class="avatar">{{ (me && me.nickname ? me.nickname : "同").slice(0, 1) }}</div>
      <div class="who">
        <h1>{{ (me && me.nickname) || "同学" }}</h1>
        <p class="muted small">
          {{ (me && me.college) || "学院未填写" }} · {{ (me && me.grade) || "年级未填写" }}
        </p>
      </div>
      <CreditBadge v-if="me" :level="me.creditLevel" :score="me.creditScore" />
    </section>

    <div class="layout">
      <aside class="side card">
        <nav aria-label="个人中心导航">
          <RouterLink v-for="item in navs" :key="item.to" :to="item.to" class="nav-item" active-class="is-active">
            {{ item.label }}
          </RouterLink>
        </nav>
        <div class="side-note">
          <p>隐私说明</p>
          <span>学号与邮箱在页面中一律脱敏展示，公开主页不显示联系方式。</span>
        </div>
      </aside>

      <section class="content">
        <RouterView />
      </section>
    </div>
  </div>
</template>

<style scoped>
.profile-head {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
}

.avatar {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  background: var(--ink);
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  font-weight: 600;
}

.who h1 {
  font-size: 22px;
  font-weight: 600;
}

.layout {
  margin-top: 24px;
  display: grid;
  grid-template-columns: 220px minmax(0, 1fr);
  gap: 24px;
  align-items: start;
}

.side {
  padding: 8px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

nav {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.nav-item {
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  font-size: 14px;
  color: var(--ink-soft);
  text-decoration: none;
}

.nav-item:hover {
  background: #f7f8f9;
  color: var(--ink);
}

.nav-item.is-active {
  background: var(--ink);
  color: #fff;
}

.side-note {
  margin-top: 12px;
  padding: 12px;
  border-top: 1px solid var(--line);
  font-size: 12px;
  color: var(--ink-soft);
  line-height: 1.7;
}

.side-note p {
  font-weight: 600;
  color: var(--ink);
  margin-bottom: 2px;
}

@media (max-width: 1023px) {
  .layout {
    grid-template-columns: 1fr;
  }

  nav {
    flex-direction: row;
    overflow-x: auto;
  }

  .nav-item {
    white-space: nowrap;
  }

  .side-note {
    display: none;
  }
}
</style>
