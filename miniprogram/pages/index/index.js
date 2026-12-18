const request = require('../../api/request.js');

const TYPE_VALUES = ['ALL', 'MEAL', 'SPORT', 'STUDY', 'TRIP', 'CONTEST', 'FUN', 'LECTURE', 'CLUB', 'GAME', 'MUSIC', 'VOLUNTEER', 'OTHER'];
const TYPE_LABELS = ['全部类型', '拼饭', '运动', '自习', '出行', '竞赛', '娱乐', '讲座', '社团', '游戏', '音乐', '志愿', '其他'];
const CAMPUS_VALUES = ['ALL', 'BAOSHAN', 'YANCHANG', 'JIADING'];
const CAMPUS_LABELS = ['全部校区', '宝山', '延长', '嘉定'];
const SORT_VALUES = ['time', 'hot', 'credit', 'distance'];
const SORT_LABELS = ['按时间', '按热度', '按信用', '按距离'];

Page({
  data: {
    activities: [],
    degraded: false,
    showDegraded: false,
    unreadCount: 0,
    keyword: '',
    isReco: true,
    sectionTitle: '为你推荐',
    campusIndex: 1,
    campusText: '宝山',
    campusTouched: false,
    typeIndex: 0,
    typeText: '全部类型',
    sortIndex: 0,
    sortText: '按时间',
    quickFilters: [
      { text: '今晚', active: false, cls: '' },
      { text: '运动', active: false, cls: '' },
      { text: '自习', active: false, cls: '' }
    ],
    typeLabels: TYPE_LABELS,
    campusLabels: CAMPUS_LABELS,
    sortLabels: SORT_LABELS,
    recoMode: true,
    pageNum: 1,
    hasMore: true,
    loadingMore: false
  },

  onShow: function () {
    this.apply();
    this.loadUnread();
  },

  onKeyword: function (e) {
    this.setData({ keyword: e.detail.value || '' });
  },

  onSearch: function () {
    this.apply();
  },

  onCampusTop: function (e) {
    const idx = Number(e.detail.value);
    this.setData({
      campusIndex: idx,
      campusText: CAMPUS_LABELS[idx],
      campusTouched: true
    }, () => this.apply());
  },

  onType: function (e) {
    const idx = Number(e.detail.value);
    const type = TYPE_VALUES[idx];
    const quickFilters = this.data.quickFilters.map(function (item, i) {
      if (i !== 1 && i !== 2) return Object.assign({}, item);
      const active = (i === 1 && type === 'SPORT') || (i === 2 && type === 'STUDY');
      return { text: item.text, active: active, cls: active ? 'chip-on' : '' };
    });
    this.setData({ typeIndex: idx, typeText: TYPE_LABELS[idx], quickFilters: quickFilters }, () => this.apply());
  },

  onSort: function (e) {
    const idx = Number(e.detail.value);
    this.setData({ sortIndex: idx, sortText: SORT_LABELS[idx] }, () => this.apply());
  },

  // 契约里 type 是单值，运动/自习 chip 必须互斥，并与类型下拉双向联动，
  // 否则同选时会既不进推荐也不带 type 参数，造成筛选错配。
  onQuick: function (e) {
    const index = Number(e.currentTarget.dataset.index);
    const quickFilters = this.data.quickFilters.map(function (item, i) {
      if (i !== 1 && i !== 2) return Object.assign({}, item);
      const active = i === index ? !item.active : false;
      return { text: item.text, active: active, cls: active ? 'chip-on' : '' };
    });
    let typeIndex = this.data.typeIndex;
    if (index === 1) typeIndex = quickFilters[1].active ? TYPE_VALUES.indexOf('SPORT') : 0;
    else if (index === 2) typeIndex = quickFilters[2].active ? TYPE_VALUES.indexOf('STUDY') : 0;
    this.setData({
      quickFilters: quickFilters,
      typeIndex: typeIndex,
      typeText: TYPE_LABELS[typeIndex]
    }, () => this.apply());
  },

  loadUnread: function () {
    if (!wx.getStorageSync('accessToken')) {
      this.setData({ unreadCount: 0 });
      return;
    }
    const self = this;
    request.get('/notifications', { pageNum: 1, pageSize: 1 }, { silent: true, redirectOn401: false }).then(function (page) {
      self.setData({ unreadCount: page && page.unreadCount ? page.unreadCount : 0 });
    }).catch(function () {});
  },

  apply: function () {
    const d = this.data;
    const keyword = (d.keyword || '').trim();
    const type = TYPE_VALUES[d.typeIndex];
    const campus = d.campusTouched ? CAMPUS_VALUES[d.campusIndex] : 'ALL';
    const tonight = d.quickFilters[0].active;
    const isReco = !keyword && type === 'ALL' && campus === 'ALL' && !tonight && d.sortIndex === 0;

    this.setData({
      recoMode: isReco,
      pageNum: 1,
      hasMore: true,
      loadingMore: false,
      activities: []
    });
    this.fetchList(1, false, isReco, keyword, type, campus, tonight);
  },

  // 推荐流契约没有 total，满页就认为还有下一页；检索流用 total 精确判断。
  fetchList: function (pageNum, append, isReco, keyword, type, campus, tonight) {
    const seq = (this.fetchSeq || 0) + 1;
    this.fetchSeq = seq;
    this.setData({ loadingMore: append });
    const self = this;
    // 未登录时推荐接口不可用，退化为公开热榜（不跳登录页）。
    if (isReco && !wx.getStorageSync('accessToken')) {
      this.loadHot();
      return;
    }
    let promise;
    if (isReco) {
      promise = request.get('/reco/for-you', { scene: 'home', pageNum: pageNum, pageSize: 10 });
    } else {
      const query = { pageNum: pageNum, pageSize: 20, sort: SORT_VALUES[this.data.sortIndex] };
      if (keyword) query.keyword = keyword;
      if (type !== 'ALL') query.type = type;
      if (campus !== 'ALL') query.campus = campus;
      if (tonight) query.timeRange = 'tonight';
      promise = request.get('/activities', query);
    }
    promise.then(function (res) {
      if (seq !== self.fetchSeq) return;
      const list = (res && res.list) || [];
      const pageSize = isReco ? 10 : 20;
      const merged = append ? self.data.activities.concat(list) : list;
      const total = res && typeof res.total === 'number' ? res.total : null;
      const degraded = isReco ? !!(res && res.degraded) : false;
      self.setData({
        activities: merged,
        isReco: isReco,
        sectionTitle: isReco ? '为你推荐' : '筛选结果',
        degraded: degraded,
        showDegraded: degraded,
        pageNum: pageNum,
        hasMore: list.length >= pageSize && (total === null || merged.length < total),
        loadingMore: false
      });
      if (!append) self.track(list, 'EXPOSE', isReco ? 'home' : 'search');
    }).catch(function () {
      if (isReco) {
        self.loadHot();
        return;
      }
      if (seq !== self.fetchSeq) return;
      self.setData({
        activities: append ? self.data.activities : [],
        isReco: isReco,
        sectionTitle: isReco ? '为你推荐' : '筛选结果',
        showDegraded: false,
        loadingMore: false,
        hasMore: false
      });
    });
  },

  onReachBottom: function () {
    const d = this.data;
    if (!d.hasMore || d.loadingMore) return;
    this.fetchList(
      d.pageNum + 1, true, d.recoMode,
      (d.keyword || '').trim(),
      TYPE_VALUES[d.typeIndex],
      d.campusTouched ? CAMPUS_VALUES[d.campusIndex] : 'ALL',
      d.quickFilters[0].active
    );
  },

  loadHot: function () {
    const self = this;
    request.get('/activities/hot', { pageSize: 10 }, { redirectOn401: false }).then(function (page) {
      self.showFeed((page && page.list) || [], false, '按热度排序', false);
    }).catch(function () {
      self.setData({ activities: [], isReco: false, sectionTitle: '按热度排序', showDegraded: false });
    });
  },

  showFeed: function (list, reco, title, degraded) {
    this.setData({
      activities: list,
      isReco: reco,
      sectionTitle: title,
      degraded: degraded,
      showDegraded: degraded
    });
    this.track(list, 'EXPOSE', reco ? 'home' : 'search');
  },

  // 曝光/点击埋点：契约 POST /reco/event，失败静默，不影响主流程。
  track: function (list, eventType, scene) {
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
          eventType: eventType,
          position: position,
          scene: scene
        }
      }).catch(function () {});
    });
  },

  reset: function () {
    this.setData({
      keyword: '',
      campusIndex: 1,
      campusText: '宝山',
      campusTouched: false,
      typeIndex: 0,
      typeText: '全部类型',
      sortIndex: 0,
      sortText: '按时间',
      quickFilters: this.data.quickFilters.map(function (item) {
        return { text: item.text, active: false, cls: '' };
      })
    }, () => this.apply());
  },

  goMessage: function () {
    wx.switchTab({ url: '/pages/message/message' });
  },

  // 首页“全部活动”入口：进入独立的全量列表页（网页端“发现活动”），带上当前筛选延续体验。
  goAllActivities: function () {
    const d = this.data;
    const params = [];
    const type = TYPE_VALUES[d.typeIndex];
    if (type && type !== 'ALL') params.push('type=' + type);
    const campus = d.campusTouched ? CAMPUS_VALUES[d.campusIndex] : 'ALL';
    if (campus && campus !== 'ALL') params.push('campus=' + campus);
    const keyword = (d.keyword || '').trim();
    if (keyword) params.push('keyword=' + encodeURIComponent(keyword));
    wx.navigateTo({ url: '/pages/activities/activities' + (params.length ? '?' + params.join('&') : '') });
  },

  goDetail: function (e) {
    const id = e.detail.id;
    this.track([{ id: id }], 'CLICK', this.data.isReco ? 'home' : 'search');
    wx.navigateTo({ url: '/pages/activity/detail/detail?id=' + id });
  }
});
