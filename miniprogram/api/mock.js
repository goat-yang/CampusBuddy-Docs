/**
 * 静态原型假数据。字段名严格取自 contracts/openapi.yaml。
 * 都是演示数据，不写成真实校园运营结果；接真实接口后本文件可删除。
 */
const me = {
  id: 1001,
  nickname: '小杨同学',
  avatar: null,
  creditScore: 92,
  creditLevel: 'EXCELLENT',
  college: 'SHU',
  campusIdMasked: '22*****18',
  grade: '2022',
  major: '软件工程',
  campus: 'BAOSHAN',
  bio: '想找人一起跑步和自习',
  emailMasked: 'yang***@shu.edu.cn'
};

const publisher = {
  id: 1001,
  nickname: '小杨同学',
  avatar: null,
  creditScore: 92,
  creditLevel: 'EXCELLENT',
  college: 'SHU'
};

const otherPublisher = {
  id: 1002,
  nickname: '小林同学',
  avatar: null,
  creditScore: 78,
  creditLevel: 'GOOD',
  college: 'SHU'
};

const activities = [
  {
    id: 101,
    title: '今晚宝山操场跑步',
    type: 'SPORT',
    tags: ['跑步', '夜跑'],
    campus: 'BAOSHAN',
    place: '操场',
    startTime: '2026-11-29 19:30:00',
    endTime: '2026-11-29 21:00:00',
    enrollDeadline: '2026-11-29 19:00:00',
    minNum: 3,
    maxNum: 8,
    enrollNum: 3,
    remainCount: 5,
    status: 'SIGNUP',
    cover: null,
    publisher: publisher,
    reason: '兴趣标签「跑步」匹配'
  },
  {
    id: 102,
    title: '周末羽毛球局',
    type: 'SPORT',
    tags: ['羽毛球'],
    campus: 'BAOSHAN',
    place: '体育馆',
    startTime: '2026-11-30 10:00:00',
    endTime: '2026-11-30 12:00:00',
    enrollDeadline: '2026-11-29 22:00:00',
    minNum: 4,
    maxNum: 6,
    enrollNum: 4,
    remainCount: 2,
    status: 'SIGNUP',
    cover: null,
    publisher: otherPublisher,
    reason: '时间合适 · 同校区'
  },
  {
    id: 103,
    title: '图书馆期末自习搭子',
    type: 'STUDY',
    tags: ['自习', '期末'],
    campus: 'BAOSHAN',
    place: '图书馆三楼',
    startTime: '2026-11-29 20:00:00',
    endTime: '2026-11-29 22:00:00',
    enrollDeadline: '2026-11-29 19:30:00',
    minNum: 2,
    maxNum: 6,
    enrollNum: 6,
    remainCount: 0,
    status: 'SIGNUP',
    cover: null,
    publisher: otherPublisher,
    reason: '同专业 · 常去图书馆'
  },
  {
    id: 104,
    title: '一起吃晚饭',
    type: 'MEAL',
    tags: ['拼饭'],
    campus: 'BAOSHAN',
    place: '南区食堂',
    startTime: '2026-11-29 18:00:00',
    endTime: '2026-11-29 19:00:00',
    enrollDeadline: '2026-11-29 17:30:00',
    minNum: 2,
    maxNum: 4,
    enrollNum: 0,
    remainCount: 4,
    status: 'PUBLISHED',
    cover: null,
    publisher: publisher,
    reason: null
  },
  {
    id: 105,
    title: '竞赛组队：找一位前端',
    type: 'CONTEST',
    tags: ['竞赛', '前端'],
    campus: 'BAOSHAN',
    place: '线下 + 线上',
    startTime: '2026-12-02 19:00:00',
    endTime: '2026-12-02 21:00:00',
    enrollDeadline: '2026-12-01 20:00:00',
    minNum: 3,
    maxNum: 5,
    enrollNum: 4,
    remainCount: 1,
    status: 'SIGNUP',
    cover: null,
    publisher: otherPublisher,
    reason: '技能标签「前端」匹配'
  },
  {
    id: 106,
    title: '延长校区夜跑小队',
    type: 'SPORT',
    tags: ['跑步'],
    campus: 'YANCHANG',
    place: '延长校区操场',
    startTime: '2026-11-29 20:00:00',
    endTime: '2026-11-29 21:30:00',
    enrollDeadline: '2026-11-29 19:30:00',
    minNum: 3,
    maxNum: 8,
    enrollNum: 2,
    remainCount: 6,
    status: 'SIGNUP',
    cover: null,
    publisher: publisher,
    reason: '同校区 · 兴趣标签「跑步」匹配'
  },
  {
    id: 107,
    title: '嘉定校区周五自习局',
    type: 'STUDY',
    tags: ['自习'],
    campus: 'JIADING',
    place: '嘉定校区图书馆',
    startTime: '2026-11-29 19:00:00',
    endTime: '2026-11-29 22:00:00',
    enrollDeadline: '2026-11-29 18:30:00',
    minNum: 2,
    maxNum: 6,
    enrollNum: 3,
    remainCount: 3,
    status: 'SIGNUP',
    cover: null,
    publisher: otherPublisher,
    reason: null
  }
];

const TYPE_LABEL = {
  MEAL: '拼饭', SPORT: '运动', STUDY: '自习', TRIP: '出行',
  CONTEST: '竞赛', FUN: '娱乐', LECTURE: '讲座', CLUB: '社团',
  GAME: '游戏', MUSIC: '音乐', VOLUNTEER: '志愿', OTHER: '其他'
};

const CAMPUS_LABEL = {
  BAOSHAN: '宝山', YANCHANG: '延长', JIADING: '嘉定', OTHER: '其他'
};

const CREDIT_LABEL = {
  EXCELLENT: '优秀', GOOD: '良好', NORMAL: '正常', RESTRICTED: '受限'
};

const STATUS_LABEL = {
  DRAFT: '草稿', PENDING: '待审', REJECTED: '已驳回', PUBLISHED: '已发布',
  SIGNUP: '报名中', GROUPED: '已成团', ONGOING: '进行中',
  FINISHED: '已结束', OFFLINE: '已下架'
};

const ENROLL_LABEL = {
  APPLYING: '申请中', APPROVED: '已报名', WAITLIST: '候补中',
  REJECTED: '未通过', CANCELED: '已取消', NOSHOW: '爽约', DONE: '已完成'
};

// 兴趣标签库：Tag = {id, name, category}（取自 OpenAPI schemas/Tag）。
// 契约没有独立的「标签清单」接口，真实接入时标签选项由服务端预置库提供，
// 这里作为原型占位；已选 tagIds 长度需在 3–10 之间（UpdateInterestsRequest 约束）。
const interestTags = [
  { id: 1, name: '跑步', category: 'SPORT' },
  { id: 2, name: '羽毛球', category: 'SPORT' },
  { id: 3, name: '篮球', category: 'SPORT' },
  { id: 4, name: '自习', category: 'STUDY' },
  { id: 5, name: '期末复习', category: 'STUDY' },
  { id: 6, name: '拼饭', category: 'MEAL' },
  { id: 7, name: '电影', category: 'FUN' },
  { id: 8, name: '竞赛', category: 'CONTEST' },
  { id: 9, name: '前端', category: 'SKILL' },
  { id: 10, name: '出行', category: 'TRIP' }
];

const interests = {
  tagIds: [1, 4, 6],
  tags: interestTags.filter(function (t) { return [1, 4, 6].indexOf(t.id) >= 0; })
};

// 收藏列表：get MyFavorites 返回 ActivityCardPageEnvelope，这里只取活动卡片内容。
const favorites = [activities[1], activities[4]];

const notifications = [
  {
    id: 501,
    type: 'GROUPED',
    title: '活动已成团',
    content: '「今晚宝山操场跑步」已达到人数下限，记得准时到场。',
    bizId: 101,
    readFlag: false,
    createTime: '2026-11-29 18:20:00'
  },
  {
    id: 502,
    type: 'REMIND',
    title: '报名即将截止',
    content: '「周末羽毛球局」报名截止时间为 2026-11-29 22:00:00。',
    bizId: 102,
    readFlag: false,
    createTime: '2026-11-29 17:05:00'
  },
  {
    id: 503,
    type: 'CREDIT',
    title: '信用分变动',
    content: '完成一次活动，信用分 +2。',
    bizId: null,
    readFlag: true,
    createTime: '2026-11-28 21:10:00'
  }
];

const creditLogs = [
  { id: 601, changeScore: 2, beforeScore: 90, afterScore: 92, reason: '活动完成到场', bizType: 'COMPLETE', createTime: '2026-11-28 21:10:00' },
  { id: 602, changeScore: -5, beforeScore: 95, afterScore: 90, reason: '迟到取消报名', bizType: 'LATE_CANCEL', createTime: '2026-11-20 12:00:00' },
  { id: 603, changeScore: 2, beforeScore: 93, afterScore: 95, reason: '活动完成到场', bizType: 'COMPLETE', createTime: '2026-11-12 20:30:00' }
];

const enrollments = [
  {
    id: 701,
    activityId: 101,
    user: publisher,
    status: 'APPROVED',
    applyMsg: '第一次参加，想跑 5 公里',
    signupTime: '2026-11-29 18:02:00'
  },
  {
    id: 702,
    activityId: 102,
    user: publisher,
    status: 'WAITLIST',
    applyMsg: null,
    signupTime: '2026-11-28 20:14:00'
  }
];

function findActivity(id) {
  const target = Number(id);
  return activities.find(function (item) { return item.id === target; }) || activities[0];
}

function detail(id) {
  const card = findActivity(id);
  const target = Number(id);
  // 真实接口：GET /activities/{id} 会带当前用户的 myEnrollmentStatus。
  // 原型阶段从 mock.enrollments 反查当前用户（me）对该活动的报名记录，
  // 保证从「我的活动」点进详情时能正确显示报名状态，而不是一律「未报名」。
  const mine = enrollments.find(function (item) {
    return item.activityId === target && item.user.id === me.id;
  });
  return Object.assign({}, card, {
    description: '轻松慢跑 5 公里，配速不限，来了就是队友。集合后统一热身，结束各自返程。',
    images: [],
    publisherProfile: card.publisher,
    myEnrollmentStatus: mine ? mine.status : null,
    waitNum: card.remainCount === 0 ? 2 : 0,
    needConfirm: false
  });
}

function unreadCount() {
  return notifications.filter(function (item) { return !item.readFlag; }).length;
}

module.exports = {
  me: me,
  activities: activities,
  notifications: notifications,
  creditLogs: creditLogs,
  enrollments: enrollments,
  interestTags: interestTags,
  interests: interests,
  favorites: favorites,
  findActivity: findActivity,
  detail: detail,
  unreadCount: unreadCount,
  TYPE_LABEL: TYPE_LABEL,
  CAMPUS_LABEL: CAMPUS_LABEL,
  CREDIT_LABEL: CREDIT_LABEL,
  STATUS_LABEL: STATUS_LABEL,
  ENROLL_LABEL: ENROLL_LABEL
};
