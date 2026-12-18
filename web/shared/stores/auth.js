import { defineStore } from "pinia";
import { authApi, userApi } from "../api/endpoints.js";
import { clearTokens, getStoredRole, getToken, setStoredRole, setTokens, isMockMode } from "../api/client.js";

function readRole() {
  return getStoredRole();
}

/** 角色来自令牌或用户信息。真实环境由 JWT 的 role 声明决定，前端只用于路由守卫。 */
const KNOWN_ROLES = ["USER", "ADMIN", "CLUB", "REVIEWER", "SUPER"];

function knownRole(role) {
  return KNOWN_ROLES.includes(role) ? role : "USER";
}

function detectRole(token, user) {
  if (user && user.role) return knownRole(user.role);
  if (token && token.startsWith("mock-admin")) return "ADMIN";
  if (token && token.startsWith("mock-user")) return "USER";
  try {
    const payload = token.split(".")[1];
    if (!payload) return "USER";
    const json = atob(payload.replace(/-/g, "+").replace(/_/g, "/"));
    const claims = JSON.parse(json);
    return knownRole(claims.role);
  } catch (e) {
    return "USER";
  }
}

export const useAuthStore = defineStore("auth", {
  state: () => ({
    me: null,
    role: readRole(),
    loadingMe: false,
    session: !!getToken()
  }),
  getters: {
    isLoggedIn: (state) => state.session,
    isAdmin: (state) => ["ADMIN", "SUPER", "REVIEWER"].includes(state.role),
    nickname: (state) => (state.me ? state.me.nickname : "同学")
  },
  actions: {
    async login(payload) {
      const data = await authApi.login(payload);
      setTokens(data.accessToken, data.refreshToken);
      const role = detectRole(data.accessToken, data.user);
      setStoredRole(role);
      this.role = role;
      this.session = true;
      this.me = data.user;
      try {
        await this.fetchMe(true);
      } catch (e) {
        /* 封禁由 cb:banned 处理 */
      }
      return this.me;
    },
    async fetchMe(force) {
      if (!getToken()) {
        this.me = null;
        return null;
      }
      if (this.me && !force) return this.me;
      this.loadingMe = true;
      try {
        this.me = await userApi.me();
        return this.me;
      } finally {
        this.loadingMe = false;
      }
    },
    logout() {
      clearTokens();
      this.me = null;
      this.role = "";
      this.session = false;
    },
    /** 演示环境下的管理员身份标记，真实后端由令牌内的角色决定 */
    markAdmin(flag) {
      this.role = flag ? "ADMIN" : "USER";
      setStoredRole(this.role);
    },
    mockMode: () => isMockMode
  }
});
