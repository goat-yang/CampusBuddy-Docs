import { createRouter, createWebHistory } from "vue-router";
import { getToken } from "@shared/api/client.js";

function isAdmin() {
  try {
    return localStorage.getItem("cb_role") === "ADMIN";
  } catch (e) {
    return false;
  }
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
    path: "/users",
    name: "users",
    component: () => import("./views/UsersView.vue"),
    meta: { requiresAdmin: true, title: "用户管理" }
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
  history: createWebHistory(),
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
