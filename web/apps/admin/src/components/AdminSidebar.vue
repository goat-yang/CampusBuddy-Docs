<script setup>
import { computed } from "vue";
import { RouterLink, useRouter } from "vue-router";
import { useAuthStore } from "@shared/stores/auth.js";
import { useToastStore } from "@shared/stores/toast.js";

const auth = useAuthStore();
const toast = useToastStore();
const router = useRouter();

const allNavs = [
  { to: "/review", label: "审核工作台", hint: "活动待审核" },
  { to: "/words", label: "敏感词", hint: "词库增删" },
  { to: "/reports", label: "举报工单", hint: "24 小时时限" },
  { to: "/appeals", label: "扣分申诉", hint: "冲正不删原记录" },
  { to: "/users", label: "用户管理", hint: "状态、角色与信用" },
  { to: "/settings", label: "运行参数", hint: "上限与门槛" },
  { to: "/reco-config", label: "推荐参数", hint: "权重与缓存" },
  { to: "/dashboard", label: "数据看板", hint: "指标与分布" },
  { to: "/logs", label: "操作日志", hint: "后台留痕" }
];

const navs = computed(() =>
  auth.role === "REVIEWER" ? allNavs.filter((item) => ["/review", "/words", "/reports"].includes(item.to)) : allNavs
);

const nickname = computed(() => (auth.me && auth.me.nickname) || "运营管理员");

function logout() {
  auth.logout();
  toast.push("已退出后台");
  router.push("/login");
}
</script>

<template>
  <aside class="sidebar">
    <div class="brand">
      <span class="dot" />
      <div>
        <strong>CampusBuddy</strong>
        <span>运营后台</span>
      </div>
    </div>

    <nav aria-label="后台导航">
      <RouterLink v-for="item in navs" :key="item.to" :to="item.to" class="nav-item" active-class="is-active">
        <span class="label">{{ item.label }}</span>
        <span class="hint">{{ item.hint }}</span>
      </RouterLink>
    </nav>

    <div class="foot">
      <div class="who">
        <span class="avatar">{{ nickname.slice(0, 1) }}</span>
        <span class="name">{{ nickname }}</span>
      </div>
      <button class="btn btn-ghost btn-sm btn-block" type="button" @click="logout">退出登录</button>
      <p class="decline">演示数据，非真实校园运营结果。</p>
    </div>
  </aside>
</template>

<style scoped>
.sidebar {
  width: 240px;
  flex-shrink: 0;
  position: sticky;
  top: 0;
  height: 100vh;
  background: #fff;
  border-right: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  padding: 20px 12px;
  gap: 20px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 8px 16px;
  border-bottom: 1px solid var(--line);
}

.dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: var(--accent);
  flex-shrink: 0;
}

.brand strong {
  display: block;
  font-size: 14px;
  letter-spacing: -0.01em;
}

.brand span {
  font-size: 11px;
  color: var(--ink-soft);
}

nav {
  display: flex;
  flex-direction: column;
  gap: 2px;
  flex: 1;
}

.nav-item {
  display: flex;
  flex-direction: column;
  gap: 1px;
  padding: 9px 12px;
  border-radius: var(--radius-sm);
  text-decoration: none;
  color: var(--ink-soft);
}

.nav-item:hover {
  background: #f7f8f9;
  color: var(--ink);
}

.nav-item.is-active {
  background: var(--ink);
  color: #fff;
}

.label {
  font-size: 14px;
}

.hint {
  font-size: 11px;
  opacity: 0.7;
}

.foot {
  border-top: 1px solid var(--line);
  padding-top: 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.who {
  display: flex;
  align-items: center;
  gap: 8px;
}

.avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--ink);
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
}

.name {
  font-size: 13px;
}

.decline {
  font-size: 11px;
  color: var(--ink-soft);
  line-height: 1.6;
}

@media (max-width: 1023px) {
  .sidebar {
    width: 72px;
    padding: 16px 8px;
  }

  .brand div,
  .hint,
  .name,
  .decline {
    display: none;
  }

  .nav-item {
    align-items: center;
    padding: 10px 4px;
  }

  .label {
    font-size: 12px;
    text-align: center;
  }

  .foot .btn {
    font-size: 12px;
    padding: 0 4px;
  }
}
</style>
