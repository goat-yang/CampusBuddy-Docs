/**
 * 展示文案。活动标签 id 与 V1 种子数据一致，兴趣页和发布页用名称换 id。
 */
const TYPE_LABEL = {
  MEAL: '拼饭',
  SPORT: '运动',
  STUDY: '自习',
  TRIP: '出行',
  CONTEST: '竞赛',
  FUN: '娱乐',
  LECTURE: '讲座',
  CLUB: '社团',
  GAME: '游戏',
  MUSIC: '音乐',
  VOLUNTEER: '志愿',
  OTHER: '其他'
};

const CAMPUS_LABEL = {
  BAOSHAN: '宝山',
  YANCHANG: '延长',
  JIADING: '嘉定'
};

const STATUS_LABEL = {
  DRAFT: '草稿',
  PENDING: '待审核',
  REJECTED: '已驳回',
  SIGNUP: '报名中',
  GROUPED: '已成团',
  ONGOING: '进行中',
  FINISHED: '已结束',
  OFFLINE: '已下架'
};

const ENROLL_LABEL = {
  APPLYING: '待确认',
  APPROVED: '已报名',
  WAITLIST: '候补',
  REJECTED: '未通过',
  CANCELED: '已取消',
  DONE: '已完成',
  NOSHOW: '已爽约',
  UNSETTLED: '待结算'
};

const CREDIT_LABEL = {
  EXCELLENT: '优秀',
  GOOD: '良好',
  NORMAL: '正常',
  RESTRICTED: '受限'
};

const TAGS = [
  { id: 2, name: '跑步', category: 'SPORT' },
  { id: 7, name: '篮球', category: 'SPORT' },
  { id: 8, name: '羽毛球', category: 'SPORT' },
  { id: 11, name: '骑行', category: 'SPORT' },
  { id: 13, name: '健身', category: 'SPORT' },
  { id: 14, name: '足球', category: 'SPORT' },
  { id: 15, name: '乒乓球', category: 'SPORT' },
  { id: 16, name: '游泳', category: 'SPORT' },
  { id: 17, name: '排球', category: 'SPORT' },
  { id: 1, name: '拼饭', category: 'MEAL' },
  { id: 18, name: '食堂', category: 'MEAL' },
  { id: 19, name: '奶茶', category: 'MEAL' },
  { id: 20, name: '火锅', category: 'MEAL' },
  { id: 21, name: '早餐', category: 'MEAL' },
  { id: 3, name: '自习', category: 'STUDY' },
  { id: 9, name: '图书馆', category: 'STUDY' },
  { id: 22, name: '考研', category: 'STUDY' },
  { id: 23, name: '编程', category: 'STUDY' },
  { id: 24, name: '英语角', category: 'STUDY' },
  { id: 25, name: '小组讨论', category: 'STUDY' },
  { id: 4, name: '出游', category: 'TRIP' },
  { id: 26, name: '看展', category: 'TRIP' },
  { id: 27, name: '爬山', category: 'TRIP' },
  { id: 28, name: '旅游', category: 'TRIP' },
  { id: 5, name: '竞赛', category: 'CONTEST' },
  { id: 29, name: '数学建模', category: 'CONTEST' },
  { id: 30, name: '程序设计', category: 'CONTEST' },
  { id: 6, name: '桌游', category: 'FUN' },
  { id: 10, name: '电影', category: 'FUN' },
  { id: 31, name: '唱歌', category: 'FUN' },
  { id: 32, name: '剧本杀', category: 'FUN' },
  { id: 33, name: '密室', category: 'FUN' },
  { id: 36, name: '学术讲座', category: 'LECTURE' },
  { id: 37, name: '分享会', category: 'LECTURE' },
  { id: 38, name: '招新', category: 'CLUB' },
  { id: 39, name: '例会', category: 'CLUB' },
  { id: 40, name: '手游', category: 'GAME' },
  { id: 41, name: '主机游戏', category: 'GAME' },
  { id: 42, name: '乐队', category: 'MUSIC' },
  { id: 43, name: '琴房', category: 'MUSIC' },
  { id: 44, name: '校园志愿', category: 'VOLUNTEER' },
  { id: 45, name: '支教', category: 'VOLUNTEER' },
  { id: 34, name: '摄影', category: 'OTHER' },
  { id: 35, name: '舞蹈', category: 'OTHER' },
  { id: 12, name: '其他', category: 'OTHER' }
];

// 举报原因与进度，和网页端 web/shared/utils/format.js 保持一致
const REASON_TYPE = {
  AD: '广告营销',
  HARASS: '骚扰攻击',
  FAKE: '虚假活动',
  DISCRIMINATION: '歧视言论',
  OTHER: '其他问题'
};

const REPORT_STATUS = {
  PENDING: '待处理',
  PROCESSING: '处理中',
  CONFIRMED: '已认定',
  DENIED: '未认定'
};

const REVIEW_TAGS = ['准时', '态度好', '组织清楚', '地点准确', '氛围轻松', '值得再来'];

function tagIdsFromNames(names) {
  const ids = [];
  const unknown = [];
  (names || []).forEach(function (raw) {
    const name = String(raw || '').trim();
    if (!name) return;
    const found = TAGS.filter(function (tag) { return tag.name === name; })[0];
    if (!found) {
      unknown.push(name);
      return;
    }
    if (ids.indexOf(found.id) < 0) ids.push(found.id);
  });
  return { ids: ids, unknown: unknown };
}

module.exports = {
  TYPE_LABEL: TYPE_LABEL,
  CAMPUS_LABEL: CAMPUS_LABEL,
  STATUS_LABEL: STATUS_LABEL,
  ENROLL_LABEL: ENROLL_LABEL,
  CREDIT_LABEL: CREDIT_LABEL,
  REASON_TYPE: REASON_TYPE,
  REPORT_STATUS: REPORT_STATUS,
  REVIEW_TAGS: REVIEW_TAGS,
  TAGS: TAGS,
  tagIdsFromNames: tagIdsFromNames
};
