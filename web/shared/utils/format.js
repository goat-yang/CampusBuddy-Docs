// 展示层映射与时间处理。只做文案与格式转换，不承载任何业务判定。

export const TYPE_LABEL = {
  MEAL: "拼饭",
  SPORT: "运动",
  STUDY: "自习",
  TRIP: "出行",
  CONTEST: "竞赛",
  FUN: "娱乐",
  LECTURE: "讲座",
  CLUB: "社团",
  GAME: "游戏",
  MUSIC: "音乐",
  VOLUNTEER: "志愿",
  OTHER: "其他"
};

// 封面用纯 CSS 渐变，不引入外部图片
export const TYPE_GRADIENT = {
  MEAL: "linear-gradient(135deg, #ffe9d6 0%, #ffd0e0 100%)",
  SPORT: "linear-gradient(135deg, #d8f0ff 0%, #cfe3ff 100%)",
  STUDY: "linear-gradient(135deg, #e6f5ea 0%, #d6ece2 100%)",
  TRIP: "linear-gradient(135deg, #fff2cc 0%, #ffe0c2 100%)",
  CONTEST: "linear-gradient(135deg, #e8e3ff 0%, #dbd5ff 100%)",
  FUN: "linear-gradient(135deg, #ffe1ef 0%, #ffd4e5 100%)",
  LECTURE: "linear-gradient(135deg, #e7f0ff 0%, #d9e4ff 100%)",
  CLUB: "linear-gradient(135deg, #e5f6ef 0%, #d4efe4 100%)",
  GAME: "linear-gradient(135deg, #ece7ff 0%, #ddd6ff 100%)",
  MUSIC: "linear-gradient(135deg, #fff0e0 0%, #ffe0cc 100%)",
  VOLUNTEER: "linear-gradient(135deg, #e7f7d8 0%, #d5efc4 100%)",
  OTHER: "linear-gradient(135deg, #eef0f2 0%, #e2e5e8 100%)"
};

export const CAMPUS_LABEL = { BAOSHAN: "宝山", YANCHANG: "延长", JIADING: "嘉定" };

export const ACTIVITY_STATUS = {
  DRAFT: { label: "草稿", tone: "badge" },
  PENDING: { label: "待审核", tone: "badge-warn" },
  REJECTED: { label: "已驳回", tone: "badge-danger" },
  SIGNUP: { label: "报名中", tone: "badge-ok" },
  GROUPED: { label: "已成团", tone: "badge-ok" },
  ONGOING: { label: "进行中", tone: "badge-ink" },
  FINISHED: { label: "已结束", tone: "badge" },
  OFFLINE: { label: "已下架", tone: "badge-danger" }
};

export const ENROLL_STATUS = {
  APPLYING: { label: "待确认", tone: "badge-warn" },
  APPROVED: { label: "已通过", tone: "badge-ok" },
  WAITLIST: { label: "候补中", tone: "badge-warn" },
  REJECTED: { label: "已拒绝", tone: "badge-danger" },
  CANCELED: { label: "已取消", tone: "badge" },
  NOSHOW: { label: "未到场", tone: "badge-danger" },
  DONE: { label: "已完成", tone: "badge-ok" },
  UNSETTLED: { label: "待结算", tone: "badge" }
};

export const CREDIT_LEVEL = {
  EXCELLENT: { label: "优秀", tone: "badge-ok" },
  GOOD: { label: "良好", tone: "badge" },
  NORMAL: { label: "一般", tone: "badge-warn" },
  RESTRICTED: { label: "受限", tone: "badge-danger" }
};

export const REASON_TYPE = {
  AD: "广告营销",
  HARASS: "骚扰攻击",
  FAKE: "虚假活动",
  DISCRIMINATION: "歧视言论",
  OTHER: "其他问题"
};

export const REPORT_STATUS = {
  PENDING: "待处理",
  PROCESSING: "处理中",
  CONFIRMED: "已认定",
  DENIED: "未认定"
};

export const USER_STATUS_LABEL = {
  NORMAL: "正常",
  BANNED_PUBLISH: "禁止发布",
  BANNED_ENROLL: "禁止报名",
  BANNED_ALL: "全部限制"
};

export const NOTIFY_TYPE = {
  AUDIT: "审核结果",
  ENROLL: "报名进度",
  ACTIVITY: "活动提醒",
  CREDIT: "信用变动",
  REPORT: "举报进度",
  SYSTEM: "系统消息"
};

export const ERROR_TEXT = {
  40001: "提交内容不合规，请检查后重试",
  40100: "登录已过期，请重新登录",
  40300: "先绑定学号才能继续",
  40301: "信用分不足，暂时不能发布或报名",
  40400: "内容不存在或已删除",
  40901: "活动当前状态不允许该操作",
  40902: "你已经报名过这个活动",
  40903: "名额已满",
  40904: "与已报名活动时间冲突",
  40905: "重复提交的内容与首次不一致",
  42900: "操作太频繁，请稍后再试",
  50000: "服务暂时不可用，请稍后重试"
};

export function codeText(code, fallback) {
  return ERROR_TEXT[code] || fallback || "请求失败，请稍后重试";
}

export function typeLabel(type) {
  return TYPE_LABEL[type] || "其他";
}

export function typeGradient(type) {
  return TYPE_GRADIENT[type] || TYPE_GRADIENT.OTHER;
}

export function campusLabel(campus) {
  return CAMPUS_LABEL[campus] || "校区待定";
}

export function statusMeta(status) {
  return ACTIVITY_STATUS[status] || { label: status || "未知", tone: "badge" };
}

export function enrollStatusMeta(status) {
  return ENROLL_STATUS[status] || { label: status || "未知", tone: "badge" };
}

export function creditMeta(level) {
  return CREDIT_LEVEL[level] || { label: "一般", tone: "badge" };
}

export function reasonTypeLabel(reasonType) {
  return REASON_TYPE[reasonType] || "其他问题";
}

export function reportStatusLabel(status) {
  if (status === "HANDLED") return "已处理";
  return REPORT_STATUS[status] || status || "待处理";
}

export function notifyTypeLabel(type) {
  return NOTIFY_TYPE[type] || "系统消息";
}

const pad2 = (n) => String(n).padStart(2, "0");

/** 解析 "yyyy-MM-dd HH:mm:ss"（也兼容 ISO）。时区按本地处理。 */
export function parseTime(value) {
  if (!value) return null;
  if (value instanceof Date) return value;
  const m = String(value).match(/^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})(?::(\d{2}))?/);
  if (!m) {
    const d = new Date(value);
    return Number.isNaN(d.getTime()) ? null : d;
  }
  return new Date(+m[1], +m[2] - 1, +m[3], +m[4], +m[5], +(m[6] || 0));
}

/** Date -> "yyyy-MM-dd HH:mm:ss"，写接口统一用这个格式 */
export function toApiTime(date) {
  const d = date instanceof Date ? date : parseTime(date);
  if (!d) return "";
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(
    d.getHours()
  )}:${pad2(d.getMinutes())}:00`;
}

/** Date -> "yyyy-MM-dd"，日期输入框用 */
export function toApiDate(date) {
  const d = date instanceof Date ? date : parseTime(date);
  if (!d) return "";
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`;
}

function dayDiff(target, base) {
  const a = new Date(target.getFullYear(), target.getMonth(), target.getDate());
  const b = new Date(base.getFullYear(), base.getMonth(), base.getDate());
  return Math.round((a - b) / 86400000);
}

/** "今天 19:30" / "明天 09:00" / "12-02 19:30" */
export function formatTimeShort(value) {
  const d = parseTime(value);
  if (!d) return "--";
  const diff = dayDiff(d, new Date());
  const hm = `${pad2(d.getHours())}:${pad2(d.getMinutes())}`;
  if (diff === 0) return `今天 ${hm}`;
  if (diff === 1) return `明天 ${hm}`;
  if (diff === 2) return `后天 ${hm}`;
  return `${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${hm}`;
}

/** 完整时间，用于详情与后台表格 */
export function formatDateTime(value) {
  const d = parseTime(value);
  if (!d) return "--";
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(
    d.getHours()
  )}:${pad2(d.getMinutes())}`;
}

/** "今天 19:30 - 21:00" */
export function formatRange(start, end) {
  const s = parseTime(start);
  const e = parseTime(end);
  if (!s || !e) return "--";
  const sameDay = s.toDateString() === e.toDateString();
  return sameDay
    ? `${formatTimeShort(s)} - ${pad2(e.getHours())}:${pad2(e.getMinutes())}`
    : `${formatTimeShort(s)} - ${formatTimeShort(e)}`;
}

/** 截止倒计时。前端只是提示，是否可报名以接口为准。 */
export function countdown(value) {
  const d = parseTime(value);
  if (!d) return { expired: true, text: "已截止" };
  const ms = d.getTime() - Date.now();
  if (ms <= 0) return { expired: true, text: "已截止" };
  const totalMin = Math.floor(ms / 60000);
  if (totalMin < 60) return { expired: false, text: `还剩 ${totalMin} 分钟` };
  const hours = Math.floor(totalMin / 60);
  if (hours < 24) return { expired: false, text: `还剩 ${hours} 小时 ${totalMin % 60} 分` };
  return { expired: false, text: `还剩 ${Math.floor(hours / 24)} 天 ${hours % 24} 小时` };
}

/** "3 分钟前" */
export function relativeTime(value) {
  const d = parseTime(value);
  if (!d) return "--";
  const ms = Date.now() - d.getTime();
  if (ms < 60000) return "刚刚";
  if (ms < 3600000) return `${Math.floor(ms / 60000)} 分钟前`;
  if (ms < 86400000) return `${Math.floor(ms / 3600000)} 小时前`;
  if (ms < 604800000) return `${Math.floor(ms / 86400000)} 天前`;
  return formatDateTime(d).slice(0, 10);
}

/** 名额告急：剩余不超过上限的 25% */
export function isTight(activity) {
  if (!activity || activity.remainCount <= 0) return false;
  return activity.remainCount <= Math.max(1, Math.floor(activity.maxNum * 0.25));
}

/** 由活动时间粗判是否已开始，仅用于展示层文案 */
export function hasStarted(activity) {
  const s = parseTime(activity && activity.startTime);
  return s ? s.getTime() <= Date.now() : false;
}

export function maskNickname(name) {
  const n = String(name || "同学");
  if (n.length <= 1) return n;
  return `${n.slice(0, 1)}${"*".repeat(Math.min(2, n.length - 1))}`;
}
