// 内存 mock：按 method + path 分发，状态在会话内可变。
// 只用于后端未就绪时跑通页面；切真实后端把 VITE_USE_MOCK 设为 false 即可。

import { ApiError } from "./client.js";
import { buildMockDb, DEMO_ADMIN, DEMO_STUDENTS, demoUser, OTP_FIXED, ALLOWED_EMAIL_DOMAINS, SENSITIVE_WORDS } from "./mock-data.js";
import { parseTime, toApiTime } from "../utils/format.js";

const db = buildMockDb();
const initialMe = { ...db.me };

/** 切换演示学生身份：同一个学号对应固定的 user id，登出后回到初始账号也不残留上一个人的资料。 */
function switchToStudent(campusId) {
  const entry = DEMO_STUDENTS.find((item) => item.campusId === campusId);
  const profile = !entry || entry.userId === initialMe.id
    ? initialMe
    : { ...initialMe, ...demoUser(entry.userId), id: entry.userId };
  Object.assign(db.me, profile);
  return db.me;
}

let sequence = 90000;
const nextId = () => ++sequence;

const base = Number(import.meta.env.VITE_MOCK_DELAY || 160);
const delay = () => new Promise((resolve) => setTimeout(resolve, base + Math.random() * 120));

function hasToken() {
  try {
    return !!localStorage.getItem("cb_token");
  } catch (e) {
    return false;
  }
}

function isAdminToken() {
  try {
    return (localStorage.getItem("cb_token") || "").startsWith("mock-admin");
  } catch (e) {
    return false;
  }
}

function requireAuth() {
  if (!hasToken()) throw new ApiError(40100, "登录已过期，请重新登录");
}

function requireAdmin() {
  requireAuth();
  if (!isAdminToken()) throw new ApiError(40300, "仅管理员可以访问该接口");
}

function paged(list, query) {
  const pageNum = Math.max(1, Number(query.pageNum) || 1);
  const pageSize = Math.max(1, Math.min(50, Number(query.pageSize) || 10));
  const start = (pageNum - 1) * pageSize;
  return { total: list.length, list: list.slice(start, start + pageSize) };
}

function toCard(item) {
  return {
    id: item.id,
    title: item.title,
    type: item.type,
    tags: item.tags,
    campus: item.campus,
    place: item.place,
    startTime: item.startTime,
    endTime: item.endTime,
    enrollDeadline: item.enrollDeadline,
    minNum: item.minNum,
    maxNum: item.maxNum,
    enrollNum: item.enrollNum,
    remainCount: item.remainCount,
    status: item.status,
    cover: item.cover,
    publisher: item.publisher,
    reason: item.reason === undefined ? null : item.reason
  };
}

function myEnrollment(activityId) {
  const record = db.enrollments
    .filter((e) => e.activityId === activityId && e.user.id === db.me.id)
    .filter((e) => !["CANCELED", "REJECTED"].includes(e.status))
    .pop();
  return record ? record.status : null;
}

function toDetail(item) {
  return {
    ...toCard(item),
    description: item.description,
    images: item.images,
    publisherProfile: item.publisherProfile,
    myEnrollmentStatus: myEnrollment(item.id),
    waitNum: item.waitNum,
    needConfirm: item.needConfirm
  };
}

function findActivity(id) {
  const item = db.activities.find((a) => a.id === Number(id));
  if (!item) throw new ApiError(40400, "活动不存在或已下架");
  return item;
}

function publicActivities() {
  return db.activities.filter((a) => ["SIGNUP", "GROUPED"].includes(a.status));
}

function hasSensitive(text) {
  const value = String(text || "");
  return SENSITIVE_WORDS.find((word) => value.includes(word));
}

function appendLog(module, action, target) {
  db.logs.unshift({
    adminId: 90001,
    module,
    action,
    target,
    ip: "10.20.3.14",
    createTime: toApiTime(new Date())
  });
}

function creditLevelOf(score) {
  if (score >= 90) return "EXCELLENT";
  if (score >= 75) return "GOOD";
  if (score >= 60) return "NORMAL";
  return "RESTRICTED";
}

function checkPublish(body) {
  if (!body || !body.title || !String(body.title).trim()) throw new ApiError(40001, "请填写活动标题");
  const word = hasSensitive(`${body.title} ${body.description || ""}`);
  if (word) throw new ApiError(40001, `内容包含敏感词「${word}」，请修改后再提交`);

  const start = parseTime(body.startTime);
  const end = parseTime(body.endTime);
  const deadline = parseTime(body.enrollDeadline);
  if (!start || !end || !deadline) throw new ApiError(40001, "时间格式不正确");
  if (start.getTime() < Date.now() + 30 * 60000) throw new ApiError(40001, "开始时间需晚于当前时间 30 分钟");
  if (end.getTime() <= start.getTime()) throw new ApiError(40001, "结束时间需晚于开始时间");
  if (deadline.getTime() > start.getTime()) throw new ApiError(40001, "报名截止不能晚于活动开始");

  const maxNum = Number(body.maxNum);
  const minNum = Number(body.minNum);
  if (!(maxNum >= 2 && maxNum <= 20)) throw new ApiError(40001, "人数上限需在 2–20 之间");
  if (minNum < 2 || minNum > maxNum) throw new ApiError(40001, "人数下限需不小于 2 且不大于上限");

  const tagIds = body.tagIds || [];
  if (tagIds.length < 1 || tagIds.length > 5) throw new ApiError(40001, "标签数量需为 1–5 个");
}

const TAG_NAMES = {
  1: "跑步",
  2: "羽毛球",
  3: "篮球",
  4: "健身",
  5: "食堂",
  6: "奶茶",
  7: "火锅",
  8: "自习",
  9: "考研",
  10: "编程",
  11: "数学建模",
  12: "英语角",
  13: "骑行",
  14: "看展",
  15: "桌游",
  16: "电影",
  17: "摄影",
  18: "唱歌"
};

function recoScore(item) {
  const interest = db.interests.tagIds.some((id) => item.tags.includes(TAG_NAMES[id]));
  const score = (interest ? 0.45 : 0.2) + item.enrollNum / Math.max(1, item.maxNum) * 0.3;
  return Number(score.toFixed(2));
}

function recoReason(item) {
  const hit = db.interests.tagIds.map((id) => TAG_NAMES[id]).find((name) => item.tags.includes(name));
  if (hit) return `你关注了「${hit}」，这类活动你报名过 ${2 + (item.id % 3)} 次`;
  return `同校区有 ${item.enrollNum} 人已报名，热度靠前`;
}

function overlaps(a, b) {
  const a1 = parseTime(a.startTime).getTime();
  const a2 = parseTime(a.endTime).getTime();
  const b1 = parseTime(b.startTime).getTime();
  const b2 = parseTime(b.endTime).getTime();
  return a1 < b2 && b1 < a2;
}

function myActiveActivities() {
  const ids = db.enrollments
    .filter((e) => e.user.id === db.me.id && !["CANCELED", "REJECTED"].includes(e.status))
    .map((e) => e.activityId);
  return db.activities.filter((a) => ids.includes(a.id));
}

function timeInRange(item, query) {
  const start = parseTime(item.startTime);
  const now = new Date();
  const dayStart = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  if (query.timeRange === "tonight") {
    const from = new Date(dayStart.getTime() + 18 * 3600000);
    const to = new Date(dayStart.getTime() + 24 * 3600000);
    return start >= from && start < to;
  }
  if (query.timeRange === "tomorrow") {
    const from = new Date(dayStart.getTime() + 24 * 3600000);
    const to = new Date(dayStart.getTime() + 48 * 3600000);
    return start >= from && start < to;
  }
  if (query.timeRange === "week") {
    return start >= now && start < new Date(dayStart.getTime() + 7 * 86400000);
  }
  if (query.timeRange === "custom") {
    const from = parseTime(query.startFrom);
    const to = parseTime(query.startTo);
    if (from && start < from) return false;
    if (to && start > to) return false;
    return true;
  }
  return true;
}

function sortActivities(list, sort) {
  const copy = [...list];
  if (sort === "hot") return copy.sort((a, b) => b.enrollNum - a.enrollNum);
  if (sort === "credit") return copy.sort((a, b) => b.publisher.creditScore - a.publisher.creditScore);
  return copy.sort((a, b) => parseTime(a.startTime) - parseTime(b.startTime));
}

const routes = [];
function route(method, pattern, handler) {
  routes.push({ method, pattern, handler });
}

/* ---------------------------------- 认证 ---------------------------------- */

route("POST", /^\/auth\/otp\/send$/, (ctx) => {
  const body = ctx.body || {};
  if (body.channel === "SMS") throw new ApiError(40001, "本期仅支持学校邮箱验证码");
  if (!/^[A-Za-z0-9]{5,20}$/.test(body.campusId || "")) throw new ApiError(40001, "学号格式不正确");
  const email = String(body.email || "");
  const domain = email.split("@")[1] || "";
  if (!ALLOWED_EMAIL_DOMAINS.includes(domain)) {
    throw new ApiError(40001, `仅支持学校邮箱（${ALLOWED_EMAIL_DOMAINS.join("、")}）接收验证码`);
  }
  if (Date.now() - lastOtpAt < 60000) throw new ApiError(42900, "验证码 60 秒内只能发送一次");
  lastOtpAt = Date.now();
  return { ttlSec: 300 };
});

let lastOtpAt = 0;

route("POST", /^\/auth\/login$/, (ctx) => {
  const body = ctx.body || {};
  if (body.mode === "CAMPUS_PASSWORD") {
    if (body.campusId === DEMO_ADMIN.campusId && body.password === DEMO_ADMIN.password) {
      return {
        accessToken: "mock-admin-token",
        refreshToken: "mock-admin-refresh",
        expiresIn: 7200,
        user: { ...db.me, nickname: "运营管理员", college: "学生工作部", creditScore: 100, creditLevel: "EXCELLENT" }
      };
    }
    const student = DEMO_STUDENTS.find(
      (item) => item.campusId === body.campusId && item.password === body.password
    );
    if (student) {
      return {
        accessToken: "mock-user-token",
        refreshToken: "mock-user-refresh",
        expiresIn: 7200,
        user: switchToStudent(student.campusId)
      };
    }
    throw new ApiError(40001, "学号或密码不正确");
  }
  if (body.mode === "CAMPUS_OTP") {
    if (!/^\d{6}$/.test(body.otp || "")) throw new ApiError(40001, "请输入 6 位验证码");
    if (body.otp !== OTP_FIXED) throw new ApiError(40001, "验证码不正确或已过期");
    const domain = String(body.email || "").split("@")[1] || "";
    if (!ALLOWED_EMAIL_DOMAINS.includes(domain)) throw new ApiError(40001, "仅支持学校邮箱登录");
    return {
      accessToken: "mock-user-token",
      refreshToken: "mock-user-refresh",
      expiresIn: 7200,
      user: switchToStudent(body.campusId)
    };
  }
  throw new ApiError(40001, "Web 端暂不支持该登录方式");
});

route("POST", /^\/auth\/refresh$/, (ctx) => {
  if (!ctx.body || !ctx.body.refreshToken) throw new ApiError(40100, "刷新令牌无效");
  const admin = String(ctx.body.refreshToken).includes("admin");
  return {
    accessToken: admin ? "mock-admin-token" : "mock-user-token",
    refreshToken: ctx.body.refreshToken,
    expiresIn: 7200,
    user: db.me
  };
});

/* ---------------------------------- 用户 ---------------------------------- */

route("GET", /^\/users\/me$/, () => {
  requireAuth();
  return db.me;
});

route("PUT", /^\/users\/me$/, (ctx) => {
  requireAuth();
  const body = ctx.body || {};
  if (!body.nickname || !String(body.nickname).trim()) throw new ApiError(40001, "昵称不能为空");
  if (String(body.nickname).length > 20) throw new ApiError(40001, "昵称最多 20 个字");
  if (hasSensitive(`${body.nickname} ${body.bio || ""}`)) throw new ApiError(40001, "昵称或简介包含敏感词");
  Object.assign(db.me, {
    nickname: body.nickname,
    avatar: body.avatar || null,
    college: body.college || null,
    grade: body.grade || null,
    major: body.major || null,
    campus: body.campus || db.me.campus,
    bio: body.bio || null
  });
  return db.me;
});

route("GET", /^\/users\/me\/interests$/, () => {
  requireAuth();
  return db.interests;
});

route("PUT", /^\/users\/me\/interests$/, (ctx) => {
  requireAuth();
  const tagIds = (ctx.body && ctx.body.tagIds) || [];
  if (tagIds.length < 3 || tagIds.length > 10) throw new ApiError(40001, "兴趣标签需选择 3–10 个");
  db.interests = {
    tagIds,
    tags: tagIds.map((id) => ({ id, name: TAG_NAMES[id] || "其他", category: "兴趣" }))
  };
  return db.interests;
});

route("GET", /^\/users\/(\d+)\/profile$/, (ctx) => {
  const id = Number(ctx.params[0]);
  const brief = id === db.me.id ? db.me : db.adminUsers.find((u) => u.id === id);
  if (!brief) throw new ApiError(40400, "用户不存在");
  return {
    ...brief,
    historyCount: 4 + (id % 5),
    reviewSummary: { score: 4.8, count: 12 + (id % 7) }
  };
});

route("GET", /^\/users\/me\/activities$/, (ctx) => {
  requireAuth();
  const role = ctx.query.role || "enrolled";
  const list =
    role === "published"
      ? db.activities.filter((a) => a.publisher.id === db.me.id)
      : db.activities.filter((a) => {
          const record = db.enrollments.find(
            (e) => e.activityId === a.id && e.user.id === db.me.id && !["CANCELED", "REJECTED"].includes(e.status)
          );
          return !!record && a.publisher.id !== db.me.id;
        });
  return paged(sortActivities(list, "time").map(toCard), ctx.query);
});

/* ---------------------------------- 活动 ---------------------------------- */

route("GET", /^\/activities$/, (ctx) => {
  const query = ctx.query;
  let list = publicActivities();
  if (query.type) list = list.filter((a) => a.type === query.type);
  if (query.campus) list = list.filter((a) => a.campus === query.campus);
  if (query.tag) list = list.filter((a) => a.tags.includes(query.tag));
  if (query.keyword) {
    const key = String(query.keyword).toLowerCase();
    list = list.filter((a) => `${a.title}${a.place}${a.tags.join("")}`.toLowerCase().includes(key));
  }
  if (query.minCredit) list = list.filter((a) => a.publisher.creditScore >= Number(query.minCredit));
  if (query.timeRange) list = list.filter((a) => timeInRange(a, query));
  return paged(sortActivities(list, query.sort).map(toCard), query);
});

route("GET", /^\/activities\/hot$/, (ctx) => {
  const size = Math.min(10, Number(ctx.query.pageSize) || 6);
  return { list: sortActivities(publicActivities(), "hot").slice(0, size).map(toCard) };
});

route("GET", /^\/activities\/(\d+)$/, (ctx) => toDetail(findActivity(ctx.params[0])));

route("POST", /^\/activities$/, (ctx) => {
  requireAuth();
  const body = ctx.body || {};
  checkPublish(body);
  const id = nextId();
  const now = new Date();
  const item = {
    id,
    title: String(body.title).trim(),
    type: body.type,
    tags: (body.tagIds || []).map((tagId) => TAG_NAMES[tagId]).filter(Boolean),
    campus: body.campus,
    place: body.place || "",
    placeNote: body.placeNote || "",
    startTime: body.startTime,
    endTime: body.endTime,
    enrollDeadline: body.enrollDeadline,
    minNum: Number(body.minNum),
    maxNum: Number(body.maxNum),
    enrollNum: 1,
    remainCount: Number(body.maxNum) - 1,
    status: body.status === "DRAFT" ? "DRAFT" : "PENDING",
    cover: null,
    publisher: { ...db.me },
    publisherProfile: { ...db.me },
    reason: null,
    description: body.description || "",
    images: body.imageUrls || [],
    myEnrollmentStatus: null,
    waitNum: 0,
    needConfirm: !!body.needConfirm,
    createTime: toApiTime(now)
  };
  db.activities.unshift(item);
  // 发起人视为第一个参与者：发布成功即写入 APPROVED 报名，占 1 个名额。
  db.enrollments.push({
    id: nextId(),
    activityId: item.id,
    user: { ...db.me },
    status: "APPROVED",
    applyMsg: null,
    signupTime: toApiTime(now)
  });
  return { id: item.id, status: item.status };
});

route("PUT", /^\/activities\/(\d+)$/, (ctx) => {
  requireAuth();
  const item = findActivity(ctx.params[0]);
  if (item.publisher.id !== db.me.id) throw new ApiError(40300, "只能修改自己发布的活动");
  if (!["DRAFT", "PENDING"].includes(item.status)) throw new ApiError(40901, "当前状态只能补充说明与地点");
  checkPublish(ctx.body);
  const body = ctx.body;
  Object.assign(item, {
    title: String(body.title).trim(),
    type: body.type,
    tags: (body.tagIds || []).map((tagId) => TAG_NAMES[tagId]).filter(Boolean),
    campus: body.campus,
    place: body.place || "",
    startTime: body.startTime,
    endTime: body.endTime,
    enrollDeadline: body.enrollDeadline,
    minNum: Number(body.minNum),
    maxNum: Number(body.maxNum),
    remainCount: Math.max(0, Number(body.maxNum) - item.enrollNum),
    description: body.description || "",
    imageUrls: body.imageUrls || [],
    needConfirm: !!body.needConfirm,
    status: "PENDING"
  });
  return toDetail(item);
});

route("PATCH", /^\/activities\/(\d+)\/offline$/, (ctx) => {
  requireAuth();
  const item = findActivity(ctx.params[0]);
  if (item.publisher.id !== db.me.id && !isAdminToken()) throw new ApiError(40300, "只能下架自己发布的活动");
  item.status = "OFFLINE";
  return { id: item.id, status: "OFFLINE" };
});

route("POST", /^\/files\/image$/, () => {
  requireAuth();
  return { url: "" };
});

/* ---------------------------------- 报名 ---------------------------------- */

route("POST", /^\/activities\/(\d+)\/enroll$/, (ctx) => {
  requireAuth();
  const item = findActivity(ctx.params[0]);
  if (item.publisher.id === db.me.id) throw new ApiError(40902, "你已发起该活动，无需报名");
  if (!["SIGNUP", "GROUPED"].includes(item.status)) throw new ApiError(40901, "该活动当前不可报名");
  if (parseTime(item.enrollDeadline).getTime() <= Date.now()) throw new ApiError(40901, "报名已截止");
  if (myEnrollment(item.id)) throw new ApiError(40902, "你已经报名过这个活动");
  if (item.remainCount <= 0) throw new ApiError(40903, "名额已满");
  const conflict = myActiveActivities().find((other) => other.id !== item.id && overlaps(item, other));
  if (conflict) {
    throw new ApiError(40904, `与已报名活动「${conflict.title}」时间冲突，请先取消再报名`);
  }
  const applyMsg = (ctx.body && ctx.body.applyMsg) || null;
  if (applyMsg && String(applyMsg).length > 200) throw new ApiError(40001, "报名留言最多 200 字");

  const status = item.needConfirm ? "APPLYING" : "APPROVED";
  const record = {
    id: nextId(),
    activityId: item.id,
    user: { ...db.me },
    status,
    applyMsg,
    signupTime: toApiTime(new Date())
  };
  db.enrollments.push(record);
  if (status === "APPROVED") {
    item.enrollNum += 1;
    item.remainCount = Math.max(0, item.maxNum - item.enrollNum);
  }
  return { enrollmentId: record.id, status, remainCount: item.remainCount };
});

route("DELETE", /^\/activities\/(\d+)\/enroll$/, (ctx) => {
  requireAuth();
  const item = findActivity(ctx.params[0]);
  const record = db.enrollments
    .filter((e) => e.activityId === item.id && e.user.id === db.me.id)
    .filter((e) => !["CANCELED", "REJECTED"].includes(e.status))
    .pop();
  if (!record) throw new ApiError(40400, "没有可取消的报名");
  if (item.publisher.id === db.me.id) throw new ApiError(40300, "发起人不能取消报名，如需取消请下架活动");
  const previous = record.status;
  record.status = "CANCELED";
  if (previous === "APPROVED" || previous === "WAITLIST") {
    item.enrollNum = Math.max(0, item.enrollNum - 1);
    item.remainCount = item.maxNum - item.enrollNum;
  }
  return { remainCount: item.remainCount };
});

route("GET", /^\/activities\/(\d+)\/enrollments$/, (ctx) => {
  requireAuth();
  const item = findActivity(ctx.params[0]);
  if (item.publisher.id !== db.me.id && !isAdminToken()) throw new ApiError(40300, "只有发起人可以查看名单");
  const list = db.enrollments.filter((e) => e.activityId === item.id);
  return paged([...list].reverse(), ctx.query);
});

route("POST", /^\/enrollments\/(\d+)\/audit$/, (ctx) => {
  requireAuth();
  const record = db.enrollments.find((e) => e.id === Number(ctx.params[0]));
  if (!record) throw new ApiError(40400, "报名记录不存在");
  const item = findActivity(record.activityId);
  if (item.publisher.id !== db.me.id && !isAdminToken()) throw new ApiError(40300, "只有发起人可以审核报名");
  if (record.user.id === item.publisher.id) throw new ApiError(40300, "发起人记录不能审核或移出");
  const action = ctx.body && ctx.body.action;
  if (action === "APPROVE") {
    if (item.remainCount <= 0) throw new ApiError(40903, "名额已满，无法再通过");
    record.status = "APPROVED";
    item.enrollNum += 1;
    item.remainCount = Math.max(0, item.maxNum - item.enrollNum);
  } else if (action === "REJECT") {
    record.status = "REJECTED";
  } else if (action === "REMOVE") {
    if (record.status === "APPROVED") {
      item.enrollNum = Math.max(0, item.enrollNum - 1);
      item.remainCount = item.maxNum - item.enrollNum;
    }
    record.status = "CANCELED";
  } else {
    throw new ApiError(40001, "action 只支持 APPROVE / REJECT / REMOVE");
  }
  return { ...record };
});

route("POST", /^\/activities\/(\d+)\/sign$/, (ctx) => {
  requireAuth();
  const item = findActivity(ctx.params[0]);
  const token = String((ctx.body && ctx.body.token) || "");
  if (token !== String(item.id).slice(-4)) throw new ApiError(40001, "签到码不正确");
  return { signed: true };
});

route("POST", /^\/activities\/(\d+)\/finish$/, (ctx) => {
  requireAuth();
  const item = findActivity(ctx.params[0]);
  if (item.publisher.id !== db.me.id) throw new ApiError(40300, "只有发起人可以结算");
  const records = (ctx.body && ctx.body.records) || [];
  let marked = 0;
  records.forEach((row) => {
    const record = db.enrollments.find((e) => e.activityId === item.id && e.user.id === row.userId);
    if (!record) return;
    if (row.present) {
      record.status = "DONE";
      marked += 1;
    } else {
      record.status = "NOSHOW";
    }
  });
  item.status = "FINISHED";
  const unsettled = db.enrollments.filter(
    (e) => e.activityId === item.id && ["APPLYING", "WAITLIST", "APPROVED"].includes(e.status)
  ).length;
  return { marked, unsettled };
});

/* ---------------------------------- 推荐 ---------------------------------- */

route("GET", /^\/reco\/for-you$/, (ctx) => {
  const degraded = String(import.meta.env.VITE_MOCK_DEGRADED) === "true";
  let list = publicActivities();
  if (hasToken()) list = list.filter((a) => a.publisher.id !== db.me.id);
  if (ctx.query.campus) list = list.filter((a) => a.campus === ctx.query.campus);
  list = sortActivities(list, "time").map((item) => ({
    ...toCard(item),
    reason: degraded ? null : recoReason(item)
  }));
  if (!degraded) {
    list.sort((a, b) => recoScore(db.activities.find((x) => x.id === b.id)) - recoScore(db.activities.find((x) => x.id === a.id)));
  }
  return { batchId: `batch-${Date.now()}`, degraded, list: paged(list, ctx.query).list };
});

route("GET", /^\/reco\/reasons\/(\d+)$/, (ctx) => {
  const item = findActivity(ctx.params[0]);
  return {
    reason: recoReason(item),
    factors: { tag: 0.42, time: 0.18, geo: 0.12, credit: 0.08, hot: 0.16, cf: 0.04 }
  };
});

route("GET", /^\/reco\/similar\/(\d+)$/, (ctx) => {
  const item = findActivity(ctx.params[0]);
  const list = publicActivities()
    .filter((a) => a.id !== item.id && (a.type === item.type || a.tags.some((t) => item.tags.includes(t))))
    .slice(0, Number(ctx.query.pageSize) || 4)
    .map((a) => ({ ...toCard(a), reason: null }));
  return { list };
});

route("POST", /^\/reco\/event$/, () => ({ ok: true }));
route("POST", /^\/reco\/refresh$/, () => ({ ok: true }));

/* -------------------------------- 信用与消息 -------------------------------- */

route("GET", /^\/users\/me\/credit\/logs$/, (ctx) => {
  requireAuth();
  return paged(db.creditLogs, ctx.query);
});

route("GET", /^\/credit\/rule$/, () => ({
  init: 100,
  complete: 2,
  lateCancel: -5,
  noshow: -10,
  banPublishBelow: 60,
  banEnrollBelow: 40
}));

route("GET", /^\/notifications$/, (ctx) => {
  requireAuth();
  const page = paged(db.notifications, ctx.query);
  return {
    ...page,
    unreadCount: db.notifications.filter((n) => !n.readFlag).length
  };
});

route("PATCH", /^\/notifications\/(\d+)\/read$/, (ctx) => {
  requireAuth();
  const item = db.notifications.find((n) => n.id === Number(ctx.params[0]));
  if (!item) throw new ApiError(40400, "消息不存在");
  item.readFlag = true;
  return { readFlag: true };
});

route("POST", /^\/notifications\/subscribe$/, () => ({ ok: true }));

/* -------------------------------- 收藏与评价 -------------------------------- */

route("POST", /^\/favorites\/(\d+)$/, (ctx) => {
  requireAuth();
  const id = Number(ctx.params[0]);
  findActivity(id);
  const index = db.favorites.indexOf(id);
  if (index >= 0) {
    db.favorites.splice(index, 1);
    return { favorited: false };
  }
  db.favorites.push(id);
  return { favorited: true };
});

route("GET", /^\/favorites$/, (ctx) => {
  requireAuth();
  const list = db.activities.filter((a) => db.favorites.includes(a.id));
  return paged(list.map(toCard), ctx.query);
});

route("GET", /^\/activities\/(\d+)\/reviews$/, (ctx) => {
  const id = Number(ctx.params[0]);
  const list = db.reviews.filter((r) => r.activityId === id);
  return paged(list, ctx.query);
});

route("POST", /^\/reviews$/, (ctx) => {
  requireAuth();
  const body = ctx.body || {};
  const score = Number(body.score);
  if (!(score >= 1 && score <= 5)) throw new ApiError(40001, "评分需为 1–5");
  if (!body.content || !String(body.content).trim()) throw new ApiError(40001, "请填写评价内容");
  const record = {
    id: nextId(),
    activityId: Number(body.activityId),
    fromUser: { ...db.me },
    score,
    content: String(body.content).trim(),
    createTime: toApiTime(new Date())
  };
  db.reviews.unshift(record);
  return record;
});

/* ---------------------------------- 举报 ---------------------------------- */

route("POST", /^\/reports$/, (ctx) => {
  requireAuth();
  const body = ctx.body || {};
  if (!["ACTIVITY", "USER"].includes(body.targetType)) throw new ApiError(40001, "举报对象类型不正确");
  if (!body.reasonType) throw new ApiError(40001, "请选择举报原因");
  if (!body.content || String(body.content).length < 5) throw new ApiError(40001, "请补充至少 5 个字的说明");
  const record = {
    id: nextId(),
    targetType: body.targetType,
    targetId: Number(body.targetId),
    reasonType: body.reasonType,
    status: "PENDING",
    result: null,
    createTime: toApiTime(new Date()),
    content: String(body.content)
  };
  db.reports.unshift(record);
  return record;
});

route("GET", /^\/reports\/(\d+)$/, (ctx) => {
  requireAuth();
  const item = db.reports.find((r) => r.id === Number(ctx.params[0]));
  if (!item) throw new ApiError(40400, "工单不存在或不属于你");
  return item;
});

/* ---------------------------------- 后台 ---------------------------------- */

route("GET", /^\/admin\/activities\/pending$/, (ctx) => {
  requireAdmin();
  const list = db.activities.filter((a) => a.status === "PENDING");
  return paged(list.map(toDetail), ctx.query);
});

route("POST", /^\/admin\/activities\/(\d+)\/audit$/, (ctx) => {
  requireAdmin();
  const item = findActivity(ctx.params[0]);
  if (item.status !== "PENDING") throw new ApiError(40901, "只有待审核的活动可以审核");
  const action = ctx.body && ctx.body.action;
  const reason = ctx.body && ctx.body.reason;
  if (action === "PASS") {
    item.status = "SIGNUP";
    appendLog("审核", "PASS", `活动 ${item.id}`);
  } else if (action === "REJECT") {
    if (!reason || String(reason).trim().length < 5) throw new ApiError(40001, "驳回必须填写不少于 5 个字的理由");
    item.status = "REJECTED";
    item.rejectReason = String(reason);
    appendLog("审核", "REJECT", `活动 ${item.id}`);
  } else {
    throw new ApiError(40001, "action 只支持 PASS / REJECT");
  }
  return toDetail(item);
});

route("GET", /^\/admin\/users$/, (ctx) => {
  requireAdmin();
  const query = ctx.query;
  let list = db.adminUsers;
  if (query.nickname) list = list.filter((u) => u.nickname.includes(query.nickname));
  if (query.college) list = list.filter((u) => (u.college || "").includes(query.college));
  if (query.creditMin) list = list.filter((u) => u.creditScore >= Number(query.creditMin));
  if (query.creditMax) list = list.filter((u) => u.creditScore <= Number(query.creditMax));
  return paged(list, query);
});

route("PATCH", /^\/admin\/users\/(\d+)\/status$/, (ctx) => {
  requireAdmin();
  const user = db.adminUsers.find((u) => u.id === Number(ctx.params[0]));
  if (!user) throw new ApiError(40400, "用户不存在");
  const status = ctx.body && ctx.body.status;
  if (!["NORMAL", "BANNED_PUBLISH", "BANNED_ENROLL", "BANNED_ALL"].includes(status)) {
    throw new ApiError(40001, "状态取值不正确");
  }
  user.status = status;
  appendLog("用户", `状态改为 ${status}`, `用户 ${user.id}`);
  return { ok: true };
});

route("PATCH", /^\/admin\/users\/(\d+)\/credit$/, (ctx) => {
  requireAdmin();
  const user = db.adminUsers.find((u) => u.id === Number(ctx.params[0]));
  if (!user) throw new ApiError(40400, "用户不存在");
  const delta = Number(ctx.body && ctx.body.delta);
  const reason = ctx.body && ctx.body.reason;
  if (!Number.isInteger(delta) || delta === 0) throw new ApiError(40001, "调分必须是非零整数");
  if (!reason || String(reason).trim().length < 2) throw new ApiError(40001, "请填写调分理由");
  const before = user.creditScore;
  const after = Math.max(0, Math.min(100, before + delta));
  user.creditScore = after;
  user.creditLevel = creditLevelOf(after);
  if (user.id === db.me.id) db.me.creditScore = after;
  db.creditLogs.unshift({
    id: nextId(),
    changeScore: after - before,
    beforeScore: before,
    afterScore: after,
    reason: String(reason),
    bizType: "ADMIN_ADJUST",
    createTime: toApiTime(new Date())
  });
  appendLog("用户", `调分 ${delta > 0 ? "+" : ""}${delta}`, `用户 ${user.id}`);
  return { ok: true };
});

route("GET", /^\/admin\/reports$/, (ctx) => {
  requireAdmin();
  return paged(db.reports, ctx.query);
});

route("PATCH", /^\/admin\/reports\/(\d+)$/, (ctx) => {
  requireAdmin();
  const item = db.reports.find((r) => r.id === Number(ctx.params[0]));
  if (!item) throw new ApiError(40400, "工单不存在");
  const action = ctx.body && ctx.body.action;
  const result = ctx.body && ctx.body.result;
  if (!["CONFIRM", "DENY"].includes(action)) throw new ApiError(40001, "action 只支持 CONFIRM / DENY");
  if (!result || String(result).trim().length < 2) throw new ApiError(40001, "请填写处理结果");
  item.status = action === "CONFIRM" ? "CONFIRMED" : "DENIED";
  item.result = String(result);
  appendLog("举报", action, `工单 ${item.id}`);
  return { ok: true };
});

route("GET", /^\/admin\/reco\/config$/, () => {
  requireAdmin();
  return db.recoConfig;
});

route("PUT", /^\/admin\/reco\/config$/, (ctx) => {
  requireAdmin();
  const body = ctx.body || {};
  const weights = body.weights || {};
  const keys = ["tag", "time", "geo", "credit", "hot", "cf"];
  const sum = keys.reduce((acc, key) => acc + Number(weights[key] || 0), 0);
  if (Math.abs(sum - 1) > 0.005) throw new ApiError(40001, `权重之和必须为 1.00，当前为 ${sum.toFixed(2)}`);
  db.recoConfig = {
    weights: keys.reduce((acc, key) => ({ ...acc, [key]: Number(weights[key]) }), {}),
    recallSize: Number(body.recallSize) || db.recoConfig.recallSize,
    cacheTtlSec: Number(body.cacheTtlSec) || db.recoConfig.cacheTtlSec
  };
  appendLog("推荐", "PUT 权重", "reco-config");
  return db.recoConfig;
});

route("GET", /^\/admin\/stats\/overview$/, () => {
  requireAdmin();
  return db.stats.overview;
});

route("GET", /^\/admin\/stats\/activity-type$/, () => {
  requireAdmin();
  return db.stats.activityType;
});

route("GET", /^\/admin\/stats\/credit-distribution$/, () => {
  requireAdmin();
  return db.stats.creditDistribution;
});

route("GET", /^\/admin\/logs$/, (ctx) => {
  requireAdmin();
  return paged(db.logs, ctx.query);
});

/* ---------------------------------- 分发 ---------------------------------- */

export async function mockRequest(method, url, body, options = {}) {
  await delay();
  const [path, search] = url.split("?");
  const query = {};
  new URLSearchParams(search || "").forEach((value, key) => {
    query[key] = value;
  });

  for (const item of routes) {
    if (item.method !== method) continue;
    const matched = path.match(item.pattern);
    if (!matched) continue;
    const ctx = { params: matched.slice(1), query, body, idempotencyKey: options.idempotencyKey };
    const data = item.handler(ctx);
    return data === undefined ? null : JSON.parse(JSON.stringify(data));
  }
  throw new ApiError(40400, `mock 未实现的接口：${method} ${path}`);
}
