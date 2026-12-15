// 按契约分组的接口函数。路径与字段以 contracts/openapi.yaml 为准。

import { http, newIdempotencyKey } from "./client.js";

export const authApi = {
  sendOtp: (payload) => http.post("/auth/otp/send", payload, { idempotencyKey: newIdempotencyKey() }),
  login: (payload) => http.post("/auth/login", payload),
  refresh: (refreshToken) => http.post("/auth/refresh", { refreshToken }),
  me: () => http.get("/users/me")
};

export const userApi = {
  me: () => http.get("/users/me"),
  updateMe: (payload) => http.put("/users/me", payload, { idempotencyKey: newIdempotencyKey() }),
  interests: () => http.get("/users/me/interests"),
  updateInterests: (tagIds) =>
    http.put("/users/me/interests", { tagIds }, { idempotencyKey: newIdempotencyKey() }),
  profile: (id) => http.get(`/users/${id}/profile`),
  myActivities: (role, query) => http.get("/users/me/activities", { query: { role, ...query } })
};

export const activityApi = {
  list: (query) => http.get("/activities", { query }),
  hot: (pageSize) => http.get("/activities/hot", { query: { pageSize } }),
  detail: (id) => http.get(`/activities/${id}`),
  create: (payload) => http.post("/activities", payload, { idempotencyKey: newIdempotencyKey() }),
  update: (id, payload) =>
    http.put(`/activities/${id}`, payload, { idempotencyKey: newIdempotencyKey() }),
  offline: (id, reason) =>
    http.patch(`/activities/${id}/offline`, { reason }, { idempotencyKey: newIdempotencyKey() }),
  uploadImage: (file) => {
    const form = new FormData();
    form.append("file", file);
    return http.post("/files/image", form, { idempotencyKey: newIdempotencyKey() });
  }
};

export const enrollApi = {
  enroll: (id, applyMsg) =>
    http.post(`/activities/${id}/enroll`, { applyMsg }, { idempotencyKey: newIdempotencyKey() }),
  cancel: (id) =>
    http.del(`/activities/${id}/enroll`, { idempotencyKey: newIdempotencyKey() }),
  list: (id, query) => http.get(`/activities/${id}/enrollments`, { query }),
  audit: (enrollmentId, action, reason) =>
    http.post(`/enrollments/${enrollmentId}/audit`, { action, reason }, { idempotencyKey: newIdempotencyKey() }),
  sign: (id, token) =>
    http.post(`/activities/${id}/sign`, { token }, { idempotencyKey: newIdempotencyKey() }),
  finish: (id, records) =>
    http.post(`/activities/${id}/finish`, { records }, { idempotencyKey: newIdempotencyKey() })
};

export const recoApi = {
  forYou: (query) => http.get("/reco/for-you", { query }),
  reasons: (activityId) => http.get(`/reco/reasons/${activityId}`),
  similar: (activityId, pageSize) => http.get(`/reco/similar/${activityId}`, { query: { pageSize } }),
  event: (payload) => http.post("/reco/event", payload),
  refresh: () => http.post("/reco/refresh")
};

export const creditApi = {
  logs: (query) => http.get("/users/me/credit/logs", { query }),
  rule: () => http.get("/credit/rule")
};

export const notifyApi = {
  list: (query) => http.get("/notifications", { query }),
  read: (id) =>
    http.patch(`/notifications/${id}/read`, { readFlag: true }, { idempotencyKey: newIdempotencyKey() }),
  subscribe: (templateIds) => http.post("/notifications/subscribe", { templateIds })
};

export const favoriteApi = {
  toggle: (id) => http.post(`/favorites/${id}`, undefined, { idempotencyKey: newIdempotencyKey() }),
  list: (query) => http.get("/favorites", { query })
};

export const reviewApi = {
  list: (activityId, query) => http.get(`/activities/${activityId}/reviews`, { query }),
  create: (payload) => http.post("/reviews", payload, { idempotencyKey: newIdempotencyKey() })
};

export const reportApi = {
  create: (payload) => http.post("/reports", payload, { idempotencyKey: newIdempotencyKey() }),
  detail: (id) => http.get(`/reports/${id}`)
};

export const adminApi = {
  pending: (query) => http.get("/admin/activities/pending", { query }),
  audit: (id, action, reason) =>
    http.post(`/admin/activities/${id}/audit`, { action, reason }, { idempotencyKey: newIdempotencyKey() }),
  users: (query) => http.get("/admin/users", { query }),
  setUserStatus: (id, status) =>
    http.patch(`/admin/users/${id}/status`, { status }, { idempotencyKey: newIdempotencyKey() }),
  adjustCredit: (id, delta, reason) =>
    http.patch(`/admin/users/${id}/credit`, { delta, reason }, { idempotencyKey: newIdempotencyKey() }),
  reports: (query) => http.get("/admin/reports", { query }),
  handleReport: (id, action, result) =>
    http.patch(`/admin/reports/${id}`, { action, result }, { idempotencyKey: newIdempotencyKey() }),
  getRecoConfig: () => http.get("/admin/reco/config"),
  saveRecoConfig: (payload) =>
    http.put("/admin/reco/config", payload, { idempotencyKey: newIdempotencyKey() }),
  overview: () => http.get("/admin/stats/overview"),
  typeStats: () => http.get("/admin/stats/activity-type"),
  creditDistribution: () => http.get("/admin/stats/credit-distribution"),
  logs: (query) => http.get("/admin/logs", { query })
};
