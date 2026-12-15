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
  { id: 1, name: '拼饭', category: 'MEAL' },
  { id: 2, name: '跑步', category: 'SPORT' },
  { id: 3, name: '自习', category: 'STUDY' },
  { id: 4, name: '出游', category: 'TRIP' },
  { id: 5, name: '竞赛', category: 'CONTEST' },
  { id: 6, name: '桌游', category: 'FUN' },
  { id: 7, name: '篮球', category: 'SPORT' },
  { id: 8, name: '羽毛球', category: 'SPORT' },
  { id: 9, name: '图书馆', category: 'STUDY' },
  { id: 10, name: '电影', category: 'FUN' },
  { id: 11, name: '骑行', category: 'SPORT' },
  { id: 12, name: '其他', category: 'OTHER' }
];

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
  TAGS: TAGS,
  tagIdsFromNames: tagIdsFromNames
};
