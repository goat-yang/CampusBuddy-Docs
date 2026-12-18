import { createRouter, createWebHistory } from "vue-router";
import { getToken } from "@shared/api/client.js";
import HomeView from "./views/HomeView.vue";

const routes = [
  {
    path: "/login",
    name: "login",
    component: () => import("./views/LoginView.vue"),
    meta: { bare: true, title: "登录" }
  },
  { path: "/", name: "home", component: HomeView, meta: { title: "发现搭子" } },
  {
    path: "/activities",
    name: "activities",
    component: () => import("./views/ActivityListView.vue"),
    meta: { title: "活动列表" }
  },
  {
    path: "/activities/:id",
    name: "activity-detail",
    component: () => import("./views/ActivityDetailView.vue"),
    meta: { title: "活动详情" }
  },
  {
    path: "/publish",
    name: "publish",
    component: () => import("./views/PublishView.vue"),
    meta: { title: "发布活动", requiresAuth: true }
  },
  {
    path: "/me",
    component: () => import("./views/MeLayout.vue"),
    meta: { requiresAuth: true },
    children: [
      { path: "", redirect: { name: "me-profile" } },
      {
        path: "profile",
        name: "me-profile",
        component: () => import("./views/me/ProfileView.vue"),
        meta: { title: "我的资料" }
      },
      {
        path: "interests",
        name: "me-interests",
        component: () => import("./views/me/InterestsView.vue"),
        meta: { title: "兴趣标签" }
      },
      {
        path: "credit",
        name: "me-credit",
        component: () => import("./views/me/CreditView.vue"),
        meta: { title: "信用流水" }
      },
      {
        path: "favorites",
        name: "me-favorites",
        component: () => import("./views/me/FavoritesView.vue"),
        meta: { title: "我的收藏" }
      },
      {
        path: "footprints",
        name: "me-footprints",
        component: () => import("./views/me/FootprintsView.vue"),
        meta: { title: "浏览足迹" }
      },
      {
        path: "notifications",
        name: "me-notifications",
        component: () => import("./views/me/NotificationsView.vue"),
        meta: { title: "消息中心" }
      },
      {
        path: "enrollments",
        name: "me-enrollments",
        component: () => import("./views/me/EnrollmentsView.vue"),
        meta: { title: "我的报名" }
      },
      {
        path: "published",
        name: "me-published",
        component: () => import("./views/me/PublishedView.vue"),
        meta: { title: "我的发布" }
      }
    ]
  },
  {
    path: "/users/:id",
    name: "user-profile",
    component: () => import("./views/UserProfileView.vue"),
    meta: { title: "用户主页" }
  },
  {
    path: "/reports/:id",
    name: "report-status",
    component: () => import("./views/ReportStatusView.vue"),
    meta: { title: "举报进度", requiresAuth: true }
  },
  {
    path: "/:pathMatch(.*)*",
    component: () => import("./views/NotFoundView.vue"),
    meta: { title: "页面不存在" }
  }
];

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
});

router.beforeEach((to) => {
  if (to.meta.requiresAuth && !getToken()) {
    return { path: "/login", query: { redirect: to.fullPath } };
  }
  return true;
});

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · CampusBuddy` : "CampusBuddy 校园搭子";
});

export default router;
