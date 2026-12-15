import { defineStore } from "pinia";
import { authApi, userApi } from "../api/endpoints.js";
import { clearTokens, getToken, setTokens, isMockMode } from "../api/client.js";

const ROLE_KEY = "cb_role";

function readRole() {
  try {
    return localStorage.getItem(ROLE_KEY) || "";
  } catch (e) {
    return "";
  }
}

/** 角色来自令牌或用户信息。真实环境由 JWT 的 role 声明决定，前端只用于路由守卫。 */
function detectRole(token, user) {
  if (user && user.role) return user.role === "ADMIN" ? "ADMIN" : "USER";
  if (token && token.startsWith("mock-admin")) return "ADMIN";
  if (token && token.startsWith("mock-user")) return "USER";
  try {
    const payload = token.split(".")[1];
    if (!payload) return "USER";
    const json = atob(payload.replace(/-/g, "+").replace(/_/g, "/"));
    const claims = JSON.parse(json);
    return claims.role === "ADMIN" ? "ADMIN" : "USER";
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
    isAdmin: (state) => state.role === "ADMIN",
    nickname: (state) => (state.me ? state.me.nickname : "同学")
  },
  actions: {
    async login(payload) {
      const data = await authApi.login(payload);
      setTokens(data.accessToken, data.refreshToken);
      const role = detectRole(data.accessToken, data.user);
      try {
        localStorage.setItem(ROLE_KEY, role);
      } catch (e) {
        /* ignore */
      }
      this.role = role;
      this.session = true;
      this.me = data.user;
      return data.user;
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
      try {
        localStorage.removeItem(ROLE_KEY);
      } catch (e) {
        /* ignore */
      }
      this.me = null;
      this.role = "";
      this.session = false;
    },
    /** 演示环境下的管理员身份标记，真实后端由令牌内的角色决定 */
    markAdmin(flag) {
      this.role = flag ? "ADMIN" : "USER";
      try {
        localStorage.setItem(ROLE_KEY, this.role);
      } catch (e) {
        /* ignore */
      }
    },
    mockMode: () => isMockMode
  }
});
