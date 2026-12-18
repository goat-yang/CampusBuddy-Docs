const request = require('../../api/request.js');
const labels = require('../../api/labels.js');

// 全部活动页：与网页端“发现活动”一致，走 GET /activities（审核通过的公开活动），
// 支持类型/校区/时间/信用/名额/排序筛选 + 关键词搜索 + 分页。推荐流只在首页出现。
const TYPE_VALUES = ['', 'MEAL', 'SPORT', 'STUDY', 'TRIP', 'CONTEST', 'FUN', 'LECTURE', 'CLUB', 'GAME', 'MUSIC', 'VOLUNTEER', 'OTHER'];
const TYPE_LABELS = ['全部类型', '拼饭', '运动', '自习', '出行', '竞赛', '娱乐', '讲座', '社团', '游戏', '音乐', '志愿', '其他'];
const CAMPUS_VALUES = ['', 'ALL', 'BAOSHAN', 'YANCHANG', 'JIADING'];
const CAMPUS_LABELS = ['全部校区', '所有校区', '宝山', '延长', '嘉定'];
const TIME_VALUES = ['', 'tonight', 'tomorrow', 'week'];
const TIME_LABELS = ['全部时间', '今晚', '明天', '本周内'];
const CREDIT_VALUES = ['', '60', '80', '90'];
const CREDIT_LABELS = ['不限信用', '信用 60+', '信用 80+', '信用 90+'];
const SORT_VALUES = ['time', 'hot', 'credit', 'distance'];
const SORT_LABELS = ['时间优先', '热度优先', '信用优先', '本校区优先'];

Page({
  data: {
    activities: [],
    loading: true,
    loadingMore: false,
    hasMore: true,
    pageNum: 1,
    pageSize: 12,
    total: 0,
    keyword: '',
    typeIndex: 0,
    campusIndex: 0,
    timeIndex: 0,
    creditIndex: 0,
    sortIndex: 0,
    typeLabels: TYPE_LABELS,
    campusLabels: CAMPUS_LABELS,
    timeLabels: TIME_LABELS,
    creditLabels: CREDIT_LABELS,
    sortLabels: SORT_LABELS,
    onlyOpen: false
  },
  onLoad: function (options) {
    // 首页“查看全部活动”可带 type/campus 等筛选参数过来。
    const q = options || {};
    const patch = {};
    if (q.type) {
      const i = TYPE_VALUES.indexOf(q.type);
      if (i >= 0) patch.typeIndex = i;
    }
    if (q.campus) {
      const i = CAMPUS_VALUES.indexOf(q.campus);
      if (i >= 0) patch.campusIndex = i;
    }
    if (q.keyword) patch.keyword = q.keyword;
    this.setData(patch);
  },
  onShow: function () {
    this.reload();
  },
  onKeyword: function (e) {
    this.setData({ keyword: e.detail.value || '' });
  },
  onSearch: function () {
    this.reload();
  },
  onType: function (e) {
    this.setData({ typeIndex: Number(e.detail.value) }, () => this.reload());
  },
  onCampus: function (e) {
    this.setData({ campusIndex: Number(e.detail.value) }, () => this.reload());
  },
  onTime: function (e) {
    this.setData({ timeIndex: Number(e.detail.value) }, () => this.reload());
  },
  onCredit: function (e) {
    this.setData({ creditIndex: Number(e.detail.value) }, () => this.reload());
  },
  onSort: function (e) {
    this.setData({ sortIndex: Number(e.detail.value) }, () => this.reload());
  },
  onToggleOpen: function () {
    this.setData({ onlyOpen: !this.data.onlyOpen }, () => this.reload());
  },
  clearFilters: function () {
    this.setData({
      keyword: '', typeIndex: 0, campusIndex: 0, timeIndex: 0,
      creditIndex: 0, sortIndex: 0, onlyOpen: false
    }, () => this.reload());
  },
  hasFilter: function () {
    const d = this.data;
    return !!(d.keyword || d.typeIndex || d.campusIndex || d.timeIndex || d.creditIndex || d.sortIndex || d.onlyOpen);
  },
  buildQuery: function (pageNum) {
    const d = this.data;
    const query = {
      pageNum: pageNum,
      pageSize: d.pageSize,
      sort: SORT_VALUES[d.sortIndex]
    };
    if (TYPE_VALUES[d.typeIndex]) query.type = TYPE_VALUES[d.typeIndex];
    if (CAMPUS_VALUES[d.campusIndex]) query.campus = CAMPUS_VALUES[d.campusIndex];
    if (TIME_VALUES[d.timeIndex]) query.timeRange = TIME_VALUES[d.timeIndex];
    if (CREDIT_VALUES[d.creditIndex]) query.minCredit = Number(CREDIT_VALUES[d.creditIndex]);
    if (d.keyword) query.keyword = d.keyword.trim();
    if (d.onlyOpen) query.onlyOpen = 'true';
    return query;
  },
  reload: function () {
    const seq = (this.fetchSeq || 0) + 1;
    this.fetchSeq = seq;
    this.setData({ loading: true, loadingMore: false, hasMore: true, activities: [], pageNum: 1 });
    this.fetch(1, false, seq);
  },
  fetch: function (pageNum, append, seq) {
    const self = this;
    request.get('/activities', this.buildQuery(pageNum)).then(function (res) {
      if (seq !== self.fetchSeq) return;
      const list = (res && res.list) || [];
      const merged = append ? self.data.activities.concat(list) : list;
      const total = res && typeof res.total === 'number' ? res.total : null;
      self.setData({
        activities: merged,
        loading: false,
        loadingMore: false,
        pageNum: pageNum,
        total: total === null ? self.data.total : total,
        hasMore: list.length >= self.data.pageSize && (total === null || merged.length < total)
      });
      self.track(list);
    }).catch(function () {
      if (seq !== self.fetchSeq) return;
      self.setData({
        activities: append ? self.data.activities : [],
        loading: false,
        loadingMore: false,
        hasMore: false
      });
    });
  },
  onReachBottom: function () {
    const d = this.data;
    if (!d.hasMore || d.loadingMore || d.loading) return;
    const seq = this.fetchSeq;
    this.setData({ loadingMore: true });
    this.fetch(d.pageNum + 1, true, seq);
  },
  goDetail: function (e) {
    const id = (e.detail && e.detail.id) || e.currentTarget.dataset.id;
    if (!id) return;
    wx.navigateTo({ url: '/pages/activity/detail/detail?id=' + id });
  },
  track: function (list) {
    if (!list || !list.length) return;
    const batchId = request.uuid();
    list.forEach(function (item, position) {
      if (!item || !item.id) return;
      request.request({
        url: '/reco/event',
        method: 'POST',
        silent: true,
        redirectOn401: false,
        data: {
          batchId: batchId,
          activityId: item.id,
          eventType: 'EXPOSE',
          position: position,
          scene: 'search'
        }
      }).catch(function () {});
    });
  }
});
