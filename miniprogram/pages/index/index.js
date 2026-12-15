const request = require('../../api/request.js');

const TYPE_VALUES = ['ALL', 'MEAL', 'SPORT', 'STUDY', 'TRIP', 'CONTEST', 'FUN', 'OTHER'];
const TYPE_LABELS = ['全部类型', '拼饭', '运动', '自习', '出行', '竞赛', '娱乐', '其他'];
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
    sortLabels: SORT_LABELS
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
    this.setData({ typeIndex: idx, typeText: TYPE_LABELS[idx] }, () => this.apply());
  },

  onSort: function (e) {
    const idx = Number(e.detail.value);
    this.setData({ sortIndex: idx, sortText: SORT_LABELS[idx] }, () => this.apply());
  },

  onQuick: function (e) {
    const index = Number(e.currentTarget.dataset.index);
    const quickFilters = this.data.quickFilters.map(function (item, i) {
      const active = i === index ? !item.active : item.active;
      return { text: item.text, active: active, cls: active ? 'chip-on' : '' };
    });
    this.setData({ quickFilters: quickFilters }, () => this.apply());
  },

  loadUnread: function () {
    const self = this;
    request.get('/notifications', { pageNum: 1, pageSize: 1 }, { silent: true }).then(function (page) {
      self.setData({ unreadCount: page && page.unreadCount ? page.unreadCount : 0 });
    }).catch(function () {});
  },

  apply: function () {
    const d = this.data;
    const keyword = (d.keyword || '').trim();
    const type = TYPE_VALUES[d.typeIndex];
    const campus = d.campusTouched ? CAMPUS_VALUES[d.campusIndex] : 'ALL';
    const tonight = d.quickFilters[0].active;
    const sport = d.quickFilters[1].active;
    const study = d.quickFilters[2].active;
    let typeFilter = type;
    if (typeFilter === 'ALL' && sport && !study) typeFilter = 'SPORT';
    if (typeFilter === 'ALL' && study && !sport) typeFilter = 'STUDY';
    const isReco = !keyword && typeFilter === 'ALL' && campus === 'ALL' && !tonight && d.sortIndex === 0;
    const self = this;

    if (isReco) {
      request.get('/reco/for-you', { pageSize: 10 }).then(function (feed) {
        const list = (feed && feed.list) || [];
        self.setData({
          activities: list,
          isReco: true,
          sectionTitle: '为你推荐',
          degraded: !!(feed && feed.degraded),
          showDegraded: !!(feed && feed.degraded)
        });
      }).catch(function () {
        self.setData({ activities: [], isReco: true, sectionTitle: '为你推荐', showDegraded: false });
      });
      return;
    }

    const query = { pageNum: 1, pageSize: 20, sort: SORT_VALUES[d.sortIndex] };
    if (keyword) query.keyword = keyword;
    if (typeFilter !== 'ALL') query.type = typeFilter;
    if (campus !== 'ALL') query.campus = campus;
    if (tonight) query.timeRange = 'tonight';

    request.get('/activities', query).then(function (page) {
      self.setData({
        activities: (page && page.list) || [],
        isReco: false,
        sectionTitle: '筛选结果',
        showDegraded: false
      });
    }).catch(function () {
      self.setData({ activities: [], isReco: false, sectionTitle: '筛选结果', showDegraded: false });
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

  goDetail: function (e) {
    wx.navigateTo({ url: '/pages/activity/detail/detail?id=' + e.detail.id });
  }
});
