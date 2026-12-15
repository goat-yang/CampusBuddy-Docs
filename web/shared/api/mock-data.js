// 演示数据。全部相对“今天”生成，不代表真实校园运营结果。
// 字段名严格对齐 contracts/openapi.yaml，不新造字段。

const pad2 = (n) => String(n).padStart(2, "0");

function at(dayOffset, time) {
  const d = new Date();
  d.setDate(d.getDate() + dayOffset);
  const [h, m] = String(time).split(":").map(Number);
  d.setHours(h || 0, m || 0, 0, 0);
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(
    d.getHours()
  )}:${pad2(d.getMinutes())}:00`;
}

function minutesAgo(min) {
  const d = new Date(Date.now() - min * 60000);
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(
    d.getHours()
  )}:${pad2(d.getMinutes())}:${pad2(d.getSeconds())}`;
}

export const DEMO_PORTAL = { campusId: "20250001", password: "campusbuddy" };
export const DEMO_ADMIN = { campusId: "admin", password: "admin123" };

/** 可切换的演示学生：学号对应不同 user id，登录后昵称、学院与信用随之变化。 */
export const DEMO_STUDENTS = [
  { campusId: "20250001", password: "campusbuddy", userId: 1 },
  { campusId: "20250002", password: "campusbuddy", userId: 2001 },
  { campusId: "20250003", password: "campusbuddy", userId: 2006 }
];
export const OTP_FIXED = "123456";
export const ALLOWED_EMAIL_DOMAINS = ["shu.edu.cn", "mail.shu.edu.cn"];
export const SENSITIVE_WORDS = ["代考", "刷单", "套现", "博彩"];

import { TAG_LIBRARY } from "../utils/tags.js";

export { TAG_LIBRARY };

const BRIEFS = {
  1: {
    id: 1,
    nickname: "演示同学",
    avatar: null,
    creditScore: 92,
    creditLevel: "EXCELLENT",
    college: "计算机工程与科学学院"
  },
  2001: {
    id: 2001,
    nickname: "林小满",
    avatar: null,
    creditScore: 96,
    creditLevel: "EXCELLENT",
    college: "体育学院"
  },
  2002: {
    id: 2002,
    nickname: "陈一鸣",
    avatar: null,
    creditScore: 93,
    creditLevel: "EXCELLENT",
    college: "理学院"
  },
  2003: {
    id: 2003,
    nickname: "苏晓",
    avatar: null,
    creditScore: 88,
    creditLevel: "GOOD",
    college: "外国语学院"
  },
  2004: {
    id: 2004,
    nickname: "顾远",
    avatar: null,
    creditScore: 81,
    creditLevel: "GOOD",
    college: "机电工程与自动化学院"
  },
  2005: {
    id: 2005,
    nickname: "何嘉",
    avatar: null,
    creditScore: 74,
    creditLevel: "NORMAL",
    college: "管理学院"
  },
  2006: {
    id: 2006,
    nickname: "郑郁",
    avatar: null,
    creditScore: 58,
    creditLevel: "RESTRICTED",
    college: "材料科学与工程学院"
  },
  2007: {
    id: 2007,
    nickname: "徐珂",
    avatar: null,
    creditScore: 66,
    creditLevel: "NORMAL",
    college: "社会学院"
  },
  2008: {
    id: 2008,
    nickname: "唐亦然",
    avatar: null,
    creditScore: 91,
    creditLevel: "EXCELLENT",
    college: "通信与信息工程学院"
  }
};

function user(id) {
  return { ...BRIEFS[id] };
}

export { user as demoUser };

function activity(base) {
  const remainCount = Math.max(0, base.maxNum - base.enrollNum);
  return {
    reason: null,
    cover: null,
    images: [],
    publisherProfile: user(base.publisher.id),
    myEnrollmentStatus: null,
    waitNum: 0,
    needConfirm: false,
    ...base,
    remainCount
  };
}

export function buildMockDb() {
  const activities = [
    activity({
      id: 1001,
      title: "今晚宝山操场慢跑 5 公里",
      type: "SPORT",
      tags: ["跑步", "健身"],
      campus: "BAOSHAN",
      place: "宝山校区东操场",
      placeNote: "看台旗杆下集合，先拉伸 5 分钟",
      startTime: at(0, "19:30"),
      endTime: at(0, "21:00"),
      enrollDeadline: at(0, "19:00"),
      minNum: 3,
      maxNum: 8,
      enrollNum: 5,
      status: "SIGNUP",
      publisher: user(2001),
      description:
        "配速 6 分半到 7 分，愿意跟着跑就好，不追配速不拉爆。跑完一起去便利店买水，认识几个同校的跑友。雨天顺延到第二天同一时间。"
    }),
    activity({
      id: 1002,
      title: "二食堂三楼拼饭，人均 20 左右",
      type: "MEAL",
      tags: ["食堂", "奶茶"],
      campus: "BAOSHAN",
      place: "二食堂三楼小炒窗口",
      placeNote: "先到先占座，门口集合",
      startTime: at(1, "11:50"),
      endTime: at(1, "12:40"),
      enrollDeadline: at(1, "11:30"),
      minNum: 2,
      maxNum: 4,
      enrollNum: 3,
      status: "SIGNUP",
      publisher: user(1),
      description:
        "三个人已经定了，还差一个凑满小桌。口味偏清淡，可以点两个辣的一个不辣的。迟到超过 10 分钟就不等了，会在群里说一声。"
    }),
    activity({
      id: 1003,
      title: "图书馆四楼自习，安静区",
      type: "STUDY",
      tags: ["自习", "考研"],
      campus: "BAOSHAN",
      place: "图书馆四楼自习区",
      placeNote: "门口刷卡进，靠窗那一排",
      startTime: at(1, "14:00"),
      endTime: at(1, "18:00"),
      enrollDeadline: at(1, "13:30"),
      minNum: 4,
      maxNum: 6,
      enrollNum: 6,
      status: "SIGNUP",
      publisher: user(2002),
      description:
        "四小时纯自习，中途可以在群里约着去接水。手机调静音，不聊天，不适合想讨论题目的同学。"
    }),
    activity({
      id: 1004,
      title: "明晚羽毛球，体育馆 3 号场",
      type: "SPORT",
      tags: ["羽毛球"],
      campus: "BAOSHAN",
      place: "宝山体育馆 3 号场",
      placeNote: "场地已订，球自备或 AA",
      startTime: at(1, "19:00"),
      endTime: at(1, "21:00"),
      enrollDeadline: at(1, "18:00"),
      minNum: 2,
      maxNum: 4,
      enrollNum: 2,
      status: "SIGNUP",
      publisher: user(2008),
      description:
        "双打为主，水平业余中段，会发球会接杀就行。场地费按人头平摊，大概每人 15 左右。"
    }),
    activity({
      id: 1005,
      title: "周六骑行滴水湖，来回约 60 公里",
      type: "TRIP",
      tags: ["骑行"],
      campus: "BAOSHAN",
      place: "学校北门集合",
      placeNote: "自备车与头盔，全程公路",
      startTime: at(3, "08:30"),
      endTime: at(3, "17:00"),
      enrollDeadline: at(3, "07:30"),
      minNum: 4,
      maxNum: 10,
      enrollNum: 6,
      status: "SIGNUP",
      publisher: user(2004),
      description:
        "中速巡航，均速 22 左右，每 15 公里休息一次。需要能连续骑 30 公里以上，新手不建议跟。午餐在滴水湖附近解决，费用 AA。"
    }),
    activity({
      id: 1006,
      title: "数学建模校赛组队，缺一个写论文的",
      type: "CONTEST",
      tags: ["数学建模", "编程"],
      campus: "BAOSHAN",
      place: "线上讨论 + 图书馆研讨间",
      placeNote: "先线上碰一次，确认分工",
      startTime: at(2, "20:00"),
      endTime: at(2, "22:00"),
      enrollDeadline: at(2, "19:00"),
      minNum: 2,
      maxNum: 3,
      enrollNum: 1,
      status: "SIGNUP",
      needConfirm: true,
      publisher: user(2002),
      description:
        "已有两人，一个负责建模一个负责编程，缺一个擅长写论文和排版的。校赛三天，需要全程在线。报名后会私聊聊一下过往经历。"
    }),
    activity({
      id: 1007,
      title: "周五桌游夜，狼人杀 + 阿瓦隆",
      type: "FUN",
      tags: ["桌游"],
      campus: "BAOSHAN",
      place: "西门咖啡店二楼",
      placeNote: "低消 15，店家提供桌游",
      startTime: at(2, "19:00"),
      endTime: at(2, "22:00"),
      enrollDeadline: at(2, "18:00"),
      minNum: 4,
      maxNum: 6,
      enrollNum: 4,
      status: "SIGNUP",
      publisher: user(2003),
      description: "规则会讲，新手友好。玩到十点结束，不熬夜。"
    }),
    activity({
      id: 1008,
      title: "期末冲刺自习，早九晚五",
      type: "STUDY",
      tags: ["自习", "考研"],
      campus: "BAOSHAN",
      place: "一教 305",
      placeNote: "教室已借，自带插排",
      startTime: at(2, "09:00"),
      endTime: at(2, "17:00"),
      enrollDeadline: at(2, "08:30"),
      minNum: 3,
      maxNum: 8,
      enrollNum: 3,
      status: "SIGNUP",
      publisher: user(1),
      description:
        "全天自习，中午一起去食堂。教室里可以小声讨论，但要控制音量。带电脑的同学坐后排，避免键盘声影响别人。"
    }),
    activity({
      id: 1009,
      title: "跨校区看展，西岸美术馆",
      type: "TRIP",
      tags: ["看展"],
      campus: "YANCHANG",
      place: "延长校区南门集合",
      placeNote: "地铁 1 号线转 11 号线",
      startTime: at(3, "13:00"),
      endTime: at(3, "18:00"),
      enrollDeadline: at(3, "12:00"),
      minNum: 2,
      maxNum: 6,
      enrollNum: 2,
      status: "SIGNUP",
      publisher: user(2003),
      description:
        "看常设展，门票学生票 60，自理。看展时间大概两小时，之后可以在江边走走。喜欢当代艺术的来。"
    }),
    activity({
      id: 1010,
      title: "嘉定夜跑团，绕校区两圈",
      type: "SPORT",
      tags: ["跑步"],
      campus: "JIADING",
      place: "嘉定校区体育场",
      placeNote: "体育场东门集合",
      startTime: at(0, "20:30"),
      endTime: at(0, "21:30"),
      enrollDeadline: at(0, "20:00"),
      minNum: 4,
      maxNum: 12,
      enrollNum: 8,
      status: "SIGNUP",
      publisher: user(2007),
      description: "两圈大概 6 公里，配速自由，跑完一起拉伸。每周固定，来一次也算。"
    }),
    activity({
      id: 1011,
      title: "摄影扫街，武康路到安福路",
      type: "OTHER",
      tags: ["摄影"],
      campus: "YANCHANG",
      place: "武康大楼楼下",
      placeNote: "自带相机或手机都可以",
      startTime: at(4, "15:00"),
      endTime: at(4, "18:00"),
      enrollDeadline: at(4, "14:00"),
      minNum: 2,
      maxNum: 8,
      enrollNum: 5,
      status: "SIGNUP",
      publisher: user(2004),
      description:
        "边走边拍，以建筑和街头为主。手机也可以参加，主要是有人一起走不无聊。结束后可以互相看看片子。"
    }),
    activity({
      id: 1012,
      title: "英语角，主题是校园生活",
      type: "STUDY",
      tags: ["英语角"],
      campus: "BAOSHAN",
      place: "外语楼一层咖啡区",
      placeNote: "全程英文，允许卡壳",
      startTime: at(1, "18:30"),
      endTime: at(1, "20:00"),
      enrollDeadline: at(1, "18:00"),
      minNum: 4,
      maxNum: 10,
      enrollNum: 7,
      status: "SIGNUP",
      publisher: user(2003),
      description:
        "每期一个主题，这次聊各自的校园生活。不需要准备，来了就开口。水平不限，说错了没人笑。"
    }),
    activity({
      id: 1013,
      title: "明晚电影，学校影院《海上钢琴师》",
      type: "FUN",
      tags: ["电影"],
      campus: "BAOSHAN",
      place: "学生活动中心影院",
      placeNote: "免费，需提前占座",
      startTime: at(1, "19:30"),
      endTime: at(1, "21:50"),
      enrollDeadline: at(1, "19:00"),
      minNum: 2,
      maxNum: 6,
      enrollNum: 2,
      status: "SIGNUP",
      publisher: user(2005),
      description: "学校影院免费放映，提前十分钟进场。看完可以聊聊感受，不强制。"
    }),
    activity({
      id: 1014,
      title: "周四下午篮球半场 3v3",
      type: "SPORT",
      tags: ["篮球"],
      campus: "BAOSHAN",
      place: "南区篮球场",
      placeNote: "带球衣，场地先到先得",
      startTime: at(2, "16:00"),
      endTime: at(2, "18:00"),
      enrollDeadline: at(2, "15:30"),
      minNum: 4,
      maxNum: 6,
      enrollNum: 0,
      status: "PENDING",
      publisher: user(2005),
      description: "打半场 3v3，缺两个人。水平业余，重在出汗。"
    }),
    activity({
      id: 1015,
      title: "拼车去虹桥机场，周六早上",
      type: "TRIP",
      tags: ["出行"],
      campus: "BAOSHAN",
      place: "学校西门",
      placeNote: "网约车，费用平摊",
      startTime: at(3, "06:30"),
      endTime: at(3, "07:30"),
      enrollDeadline: at(3, "05:30"),
      minNum: 2,
      maxNum: 4,
      enrollNum: 0,
      status: "PENDING",
      publisher: user(2007),
      description: "周六早上六点半出发去虹桥，车上还有两个位置，费用一人 30 左右。"
    }),
    activity({
      id: 1016,
      title: "期末复习资料互换局",
      type: "STUDY",
      tags: ["自习", "编程"],
      campus: "JIADING",
      place: "嘉定图书馆二层讨论间",
      placeNote: "带纸质或电子资料都行",
      startTime: at(4, "10:00"),
      endTime: at(4, "12:00"),
      enrollDeadline: at(4, "09:00"),
      minNum: 3,
      maxNum: 10,
      enrollNum: 0,
      status: "PENDING",
      publisher: user(2007),
      description: "把自己整理过的复习资料带来互换，不要直接传老师的原题。"
    })
  ];

  const enrollments = [
    { id: 5001, activityId: 1002, userId: 2002, status: "APPROVED", applyMsg: "我准时到，不辣就行", signupTime: minutesAgo(320) },
    { id: 5002, activityId: 1002, userId: 2003, status: "APPROVED", applyMsg: "带一个同学一起可以吗", signupTime: minutesAgo(260) },
    { id: 5003, activityId: 1002, userId: 1, status: "APPROVED", applyMsg: null, signupTime: minutesAgo(380) },
    { id: 5004, activityId: 1008, userId: 2001, status: "APPROVED", applyMsg: "我来自习，会安静", signupTime: minutesAgo(600) },
    { id: 5005, activityId: 1008, userId: 2005, status: "APPROVED", applyMsg: null, signupTime: minutesAgo(540) },
    { id: 5006, activityId: 1008, userId: 2006, status: "APPLYING", applyMsg: "能带插排吗", signupTime: minutesAgo(90) },
    { id: 5007, activityId: 1004, userId: 1, status: "APPROVED", applyMsg: "水平一般，求带", signupTime: minutesAgo(720) },
    { id: 5008, activityId: 1004, userId: 2005, status: "APPROVED", applyMsg: null, signupTime: minutesAgo(700) },
    { id: 5010, activityId: 1003, userId: 2002, status: "APPROVED", applyMsg: null, signupTime: minutesAgo(800) },
    { id: 5011, activityId: 1003, userId: 2003, status: "APPROVED", applyMsg: null, signupTime: minutesAgo(780) },
    { id: 5012, activityId: 1003, userId: 2004, status: "APPROVED", applyMsg: null, signupTime: minutesAgo(760) },
    { id: 5013, activityId: 1003, userId: 2005, status: "APPROVED", applyMsg: null, signupTime: minutesAgo(740) },
    { id: 5014, activityId: 1003, userId: 2006, status: "APPROVED", applyMsg: null, signupTime: minutesAgo(720) },
    { id: 5015, activityId: 1003, userId: 2007, status: "APPROVED", applyMsg: null, signupTime: minutesAgo(700) },
    { id: 5016, activityId: 1006, userId: 2003, status: "APPLYING", applyMsg: "写过两次校赛论文，可以发你之前的东西", signupTime: minutesAgo(45) },
    { id: 5017, activityId: 1008, userId: 1, status: "APPROVED", applyMsg: null, signupTime: minutesAgo(620) }
  ]
    .filter((item) => item.status)
    .map((item) => ({
      id: item.id,
      activityId: item.activityId,
      user: user(item.userId),
      status: item.status,
      applyMsg: item.applyMsg,
      signupTime: item.signupTime || minutesAgo(100)
    }));

  activities.forEach((item) => {
    if (item.id === 1004) item.myEnrollmentStatus = "APPROVED";
    if (item.id === 1006) item.waitNum = 0;
  });

  const me = {
    ...user(1),
    campusIdMasked: "2412****",
    grade: "2024 级",
    major: "计算机科学与技术",
    campus: "BAOSHAN",
    bio: "大二，喜欢跑步和羽毛球，习惯提前十分钟到。",
    emailMasked: "2412****@shu.edu.cn"
  };

  const adminUsers = [
    me,
    ...[2001, 2002, 2003, 2004, 2005, 2006, 2007, 2008].map((id, index) => ({
      ...user(id),
      campusIdMasked: `2${300 + id}****`,
      grade: "2023 级",
      major: ["体育教育", "数学与应用数学", "英语", "机械工程", "工商管理", "材料科学", "社会学", "通信工程"][index],
      campus: ["BAOSHAN", "BAOSHAN", "YANCHANG", "BAOSHAN", "JIADING", "BAOSHAN", "YANCHANG", "BAOSHAN"][index],
      bio: null,
      emailMasked: `2${300 + id}****@shu.edu.cn`,
      status: id === 2006 ? "BANNED_ENROLL" : "NORMAL",
      createTime: minutesAgo(60 * 24 * (index + 2))
    }))
  ];

  const notifications = [
    {
      id: 9001,
      type: "ENROLL",
      title: "报名待发起人确认",
      content: "你报名的「数学建模校赛组队」需要发起人确认，确认前不占名额。",
      bizId: 1006,
      readFlag: false,
      createTime: minutesAgo(45)
    },
    {
      id: 9002,
      type: "AUDIT",
      title: "活动审核通过",
      content: "「二食堂三楼拼饭，人均 20 左右」已通过审核，现已对外展示。",
      bizId: 1002,
      readFlag: false,
      createTime: minutesAgo(300)
    },
    {
      id: 9003,
      type: "ACTIVITY",
      title: "活动即将截止报名",
      content: "你发布的活动「期末冲刺自习，早九晚五」还有 3 个名额，报名将于明天 08:30 截止。",
      bizId: 1008,
      readFlag: true,
      createTime: minutesAgo(720)
    },
    {
      id: 9004,
      type: "CREDIT",
      title: "信用分 +2",
      content: "完成「图书馆自习」活动，信用分 +2，当前 92 分。",
      bizId: 1003,
      readFlag: true,
      createTime: minutesAgo(1500)
    },
    {
      id: 9005,
      type: "SYSTEM",
      title: "演示环境说明",
      content: "当前为演示数据，所有活动与用户均为虚构，不代表真实校园运营结果。",
      bizId: null,
      readFlag: true,
      createTime: minutesAgo(2880)
    }
  ];

  const creditLogs = [
    { id: 7001, changeScore: 2, beforeScore: 90, afterScore: 92, reason: "完成活动「图书馆自习」", bizType: "ACTIVITY_DONE", createTime: minutesAgo(1500) },
    { id: 7002, changeScore: -5, beforeScore: 95, afterScore: 90, reason: "活动开始前 2 小时取消报名", bizType: "LATE_CANCEL", createTime: minutesAgo(3200) },
    { id: 7003, changeScore: 2, beforeScore: 93, afterScore: 95, reason: "完成活动「宝山操场慢跑」", bizType: "ACTIVITY_DONE", createTime: minutesAgo(6000) },
    { id: 7004, changeScore: 3, beforeScore: 90, afterScore: 93, reason: "发起活动成团并全部到场", bizType: "PUBLISH_DONE", createTime: minutesAgo(9000) },
    { id: 7005, changeScore: 0, beforeScore: 90, afterScore: 90, reason: "初始信用分", bizType: "INIT", createTime: minutesAgo(20000) }
  ];

  const reports = [
    {
      id: 6001,
      targetType: "ACTIVITY",
      targetId: 1013,
      reasonType: "FAKE",
      status: "PENDING",
      result: null,
      createTime: minutesAgo(180),
      content: "活动地点与描述不符，到场后没有放映。"
    },
    {
      id: 6002,
      targetType: "USER",
      targetId: 2006,
      reasonType: "HARASS",
      status: "PROCESSING",
      result: null,
      createTime: minutesAgo(1400),
      content: "在报名留言里反复发送无关内容。"
    },
    {
      id: 6003,
      targetType: "ACTIVITY",
      targetId: 1010,
      reasonType: "AD",
      status: "CONFIRMED",
      result: "已下架活动并对发起人扣 10 分。",
      createTime: minutesAgo(4300),
      content: "活动描述里放了外部付费群二维码。"
    }
  ];

  const reviews = [
    { id: 8001, activityId: 1001, fromUser: user(2002), score: 5, content: "配速很稳，全程没人掉队。", createTime: minutesAgo(5000) },
    { id: 8002, activityId: 1001, fromUser: user(2003), score: 4, content: "组织得不错，就是操场人有点多。", createTime: minutesAgo(4800) },
    { id: 8003, activityId: 1002, fromUser: user(2002), score: 5, content: "点菜很合理，吃得挺开心。", createTime: minutesAgo(2600) },
    { id: 8004, activityId: 1004, fromUser: user(2005), score: 5, content: "场地订得好，打得很尽兴。", createTime: minutesAgo(1200) }
  ];

  const logs = [
    { adminId: 90001, module: "审核", action: "PASS", target: "活动 1002", ip: "10.20.3.14", createTime: minutesAgo(300) },
    { adminId: 90001, module: "审核", action: "REJECT", target: "活动 1010", ip: "10.20.3.14", createTime: minutesAgo(4300) },
    { adminId: 90002, module: "用户", action: "调分 -10", target: "用户 2006", ip: "10.20.3.22", createTime: minutesAgo(4500) },
    { adminId: 90001, module: "举报", action: "CONFIRM", target: "工单 6003", ip: "10.20.3.14", createTime: minutesAgo(4300) },
    { adminId: 90002, module: "推荐", action: "PUT 权重", target: "reco-config", ip: "10.20.3.22", createTime: minutesAgo(6000) }
  ];

  return {
    me,
    activities,
    enrollments,
    notifications,
    creditLogs,
    reports,
    reviews,
    logs,
    adminUsers,
    favorites: [1003, 1005],
    recoConfig: {
      weights: { tag: 0.3, time: 0.2, geo: 0.15, credit: 0.1, hot: 0.15, cf: 0.1 },
      recallSize: 200,
      cacheTtlSec: 300
    },
    interests: { tagIds: [1, 2, 8], tags: TAG_LIBRARY.filter((t) => [1, 2, 8].includes(t.id)) },
    stats: {
      overview: { users: 1832, dau: 624, todayActivities: 37, todayEnrolls: 214, groupRate: 0.68, recoCvr: 0.127 },
      activityType: [
        { type: "SPORT", publishCount: 128, enrollCount: 742, groupRate: 0.74 },
        { type: "MEAL", publishCount: 96, enrollCount: 431, groupRate: 0.81 },
        { type: "STUDY", publishCount: 87, enrollCount: 356, groupRate: 0.62 },
        { type: "FUN", publishCount: 54, enrollCount: 241, groupRate: 0.7 },
        { type: "TRIP", publishCount: 33, enrollCount: 148, groupRate: 0.58 },
        { type: "CONTEST", publishCount: 21, enrollCount: 87, groupRate: 0.52 },
        { type: "OTHER", publishCount: 14, enrollCount: 39, groupRate: 0.44 }
      ],
      creditDistribution: { EXCELLENT: 412, GOOD: 903, NORMAL: 468, RESTRICTED: 49 }
    }
  };
}

/** 演示登录态：用于刷新后恢复 */
export const MOCK_TOKEN_PREFIX = "mock-token";
