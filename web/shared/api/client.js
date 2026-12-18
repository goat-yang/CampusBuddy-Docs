// 统一请求层：封套解析、鉴权头、幂等键、错误码文案、401 事件。
// 成功只认 HTTP 200 且 code === 0，其余一律按失败处理。

import { codeText } from "../utils/format.js";

const USE_MOCK = import.meta.env.VITE_USE_MOCK === "true";
const API_BASE = (import.meta.env.VITE_API_BASE || "/api/v1").replace(/\/+$/, "");

// 前台和运营后台是同一个域名下的两个页面。登录信息按应用分开存放，避免一边登录把另一边带过去。
const SCOPE = String(import.meta.env.BASE_URL || "/").includes("/ops") ? "ops" : "portal";
const TOKEN_KEY = `cb_${SCOPE}_token`;
const REFRESH_KEY = `cb_${SCOPE}_refresh`;
const ROLE_KEY = `cb_${SCOPE}_role`;

function migrateSharedSession() {
  if (SCOPE !== "portal") return;
  try {
    if (!localStorage.getItem(TOKEN_KEY) && localStorage.getItem("cb_token")) {
      localStorage.setItem(TOKEN_KEY, localStorage.getItem("cb_token"));
      const refresh = localStorage.getItem("cb_refresh_token");
      const role = localStorage.getItem("cb_role");
      if (refresh) localStorage.setItem(REFRESH_KEY, refresh);
      if (role) localStorage.setItem(ROLE_KEY, role);
    }
    localStorage.removeItem("cb_token");
    localStorage.removeItem("cb_refresh_token");
    localStorage.removeItem("cb_role");
  } catch (e) {
    /* 隐私模式下忽略 */
  }
}

migrateSharedSession();

export const isMockMode = USE_MOCK;

export class ApiError extends Error {
  constructor(code, message, httpStatus) {
    super(message || codeText(code));
    this.name = "ApiError";
    this.code = code;
    this.httpStatus = httpStatus || 200;
  }
}

export function getToken() {
  try {
    return localStorage.getItem(TOKEN_KEY) || "";
  } catch (e) {
    return "";
  }
}

export function getRefreshToken() {
  try {
    return localStorage.getItem(REFRESH_KEY) || "";
  } catch (e) {
    return "";
  }
}

export function setTokens(accessToken, refreshToken) {
  try {
    if (accessToken) localStorage.setItem(TOKEN_KEY, accessToken);
    if (refreshToken) localStorage.setItem(REFRESH_KEY, refreshToken);
  } catch (e) {
    /* 隐私模式下忽略 */
  }
}

export function getStoredRole() {
  try {
    return localStorage.getItem(ROLE_KEY) || "";
  } catch (e) {
    return "";
  }
}

export function setStoredRole(role) {
  try {
    if (role) localStorage.setItem(ROLE_KEY, role);
    else localStorage.removeItem(ROLE_KEY);
  } catch (e) {
    /* 隐私模式下忽略 */
  }
}

export function clearTokens() {
  try {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(REFRESH_KEY);
    localStorage.removeItem(ROLE_KEY);
  } catch (e) {
    /* ignore */
  }
}

function uuid() {
  if (typeof crypto !== "undefined" && crypto.randomUUID) return crypto.randomUUID();
  return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    const v = c === "x" ? r : (r & 0x3) | 0x8;
    return v.toString(16);
  });
}

/** 写操作幂等键。同一操作重试时复用同一个键。 */
export function newIdempotencyKey() {
  return uuid();
}

function buildQuery(query) {
  if (!query) return "";
  const parts = [];
  Object.keys(query).forEach((key) => {
    const value = query[key];
    if (value === undefined || value === null || value === "") return;
    parts.push(`${encodeURIComponent(key)}=${encodeURIComponent(value)}`);
  });
  return parts.length ? `?${parts.join("&")}` : "";
}

function notifyUnauthorized() {
  clearTokens();
  if (typeof window !== "undefined") {
    window.dispatchEvent(new CustomEvent("cb:unauthorized"));
  }
}

/**
 * @param {"GET"|"POST"|"PUT"|"PATCH"|"DELETE"} method
 * @param {string} path 以 / 开头的相对路径，如 /activities/1
 * @param {{query?:object, body?:object|FormData, idempotencyKey?:string, silent401?:boolean}} options
 */
export async function request(method, path, options = {}) {
  const { query, body, idempotencyKey, silent401 } = options;
  const url = `${path}${buildQuery(query)}`;

  if (USE_MOCK) {
    const { mockRequest } = await import("./mock.js");
    return mockRequest(method, url, body, { idempotencyKey });
  }

  const headers = { Accept: "application/json" };
  const token = getToken();
  if (token) headers.Authorization = `Bearer ${token}`;
  if (idempotencyKey) headers["Idempotency-Key"] = idempotencyKey;

  let payload;
  if (body instanceof FormData) {
    payload = body;
  } else if (body !== undefined) {
    headers["Content-Type"] = "application/json";
    payload = JSON.stringify(body);
  }

  let response;
  try {
    response = await fetch(`${API_BASE}${url}`, {
      method,
      headers,
      body: payload
    });
  } catch (e) {
    throw new ApiError(50000, "网络不可用，请检查连接后重试", 0);
  }

  let envelope = null;
  try {
    envelope = await response.json();
  } catch (e) {
    envelope = null;
  }

  const code = envelope && typeof envelope.code === "number" ? envelope.code : null;

  if (response.status === 401 || code === 40100) {
    if (!silent401) notifyUnauthorized();
    throw new ApiError(40100, (envelope && envelope.message) || codeText(40100), response.status);
  }

  const banned =
    code === 40300 &&
    envelope &&
    (envelope.message === "账号已封禁" || (envelope.data && envelope.data.field === "account"));
  if (banned) {
    clearTokens();
    if (typeof window !== "undefined") window.dispatchEvent(new CustomEvent("cb:banned"));
  }

  if (response.status !== 200 || code !== 0) {
    throw new ApiError(
      code === null ? 50000 : code,
      (envelope && envelope.message) || codeText(code, `请求失败（HTTP ${response.status}）`),
      response.status
    );
  }

  return envelope.data;
}

export const http = {
  get: (path, options) => request("GET", path, options),
  post: (path, body, options) => request("POST", path, { ...options, body }),
  put: (path, body, options) => request("PUT", path, { ...options, body }),
  patch: (path, body, options) => request("PATCH", path, { ...options, body }),
  del: (path, options) => request("DELETE", path, options)
};
