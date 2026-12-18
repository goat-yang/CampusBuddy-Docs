import { createRouter, createWebHistory } from "vue-router";
import { getStoredRole, getToken } from "@shared/api/client.js";

function isAdmin() {
  return ["ADMIN", "SUPER", "REVIEWER"].includes(getStoredRole());
}

const routes = [
  {
    path: "/login",
    name: "login",
    component: () => import("./views/LoginView.vue"),
    meta: { bare: true, title: "管理员登录" }
  },
  { path: "/", redirect: "/review" },
  {
    path: "/review",
    name: "review",
    component: () => import("./views/ReviewView.vue"),
    meta: { requiresAdmin: true, title: "审核工作台" }
  },
  {
    path: "/words",
    name: "words",
    component: () => import("./views/WordsView.vue"),
    meta: { requiresAdmin: true, title: "敏感词" }
  },
  {
    path: "/users",
    name: "users",
    component: () => import("./views/UsersView.vue"),
    meta: { requiresAdmin: true, title: "用户管理" }
  },
  {
    path: "/appeals",
    name: "appeals",
    component: () => import("./views/AppealsView.vue"),
    meta: { requiresAdmin: true, title: "扣分申诉" }
  },
  {
    path: "/settings",
    name: "settings",
    component: () => import("./views/SettingsView.vue"),
    meta: { requiresAdmin: true, title: "运行参数" }
  },
  {
    path: "/reports",
    name: "reports",
    component: () => import("./views/ReportsView.vue"),
    meta: { requiresAdmin: true, title: "举报工单" }
  },
  {
    path: "/reco-config",
    name: "reco-config",
    component: () => import("./views/RecoConfigView.vue"),
    meta: { requiresAdmin: true, title: "推荐参数" }
  },
  {
    path: "/dashboard",
    name: "dashboard",
    component: () => import("./views/DashboardView.vue"),
    meta: { requiresAdmin: true, title: "数据看板" }
  },
  {
    path: "/logs",
    name: "logs",
    component: () => import("./views/LogsView.vue"),
    meta: { requiresAdmin: true, title: "操作日志" }
  },
  {
    path: "/:pathMatch(.*)*",
    redirect: "/review"
  }
];

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
  scrollBehavior: () => ({ top: 0 })
});

router.beforeEach((to) => {
  if (to.meta.requiresAdmin) {
    if (!getToken()) return { path: "/login", query: { redirect: to.fullPath } };
    if (!isAdmin()) return { path: "/login", query: { forbidden: "1" } };
  }
  return true;
});

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · CampusBuddy 运营后台` : "CampusBuddy 运营后台";
});

export default router;
