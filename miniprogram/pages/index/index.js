const mock = require('../../api/mock.js');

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

  onLoad: function () {
    this.setData({
      activities: mock.activities.slice(0, 4),
      unreadCount: mock.unreadCount()
    });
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

  toggleDegraded: function () {
    const degraded = !this.data.degraded;
    this.setData({
      degraded: degraded,
      showDegraded: degraded && this.data.isReco
    });
  },

  apply: function () {
    // 原型阶段本地过滤与排序；接真实接口后由服务端完成，前端不判断业务资格、不重算推荐分。
    const d = this.data;
    const keyword = (d.keyword || '').trim();
    const type = TYPE_VALUES[d.typeIndex];
    const campus = d.campusTouched ? CAMPUS_VALUES[d.campusIndex] : 'ALL';
    const hasQuick = d.quickFilters.some(function (q) { return q.active; });
    const isReco = !keyword && type === 'ALL' && campus === 'ALL' && !hasQuick;

    if (isReco) {
      this.setData({
        activities: mock.activities.slice(0, 4),
        isReco: true,
        sectionTitle: '为你推荐',
        showDegraded: d.degraded
      });
      return;
    }

    const list = mock.activities.filter(function (item) {
      const matchKeyword = !keyword
        || item.title.indexOf(keyword) >= 0
        || item.place.indexOf(keyword) >= 0;
      const matchType = type === 'ALL' || item.type === type;
      const matchCampus = campus === 'ALL' || item.campus === campus;
      const matchQuick = d.quickFilters.every(function (q) {
        if (!q.active) return true;
        if (q.text === '运动') return item.type === 'SPORT';
        if (q.text === '自习') return item.type === 'STUDY';
        if (q.text === '今晚') return item.startTime.indexOf('2026-11-29') === 0;
        return true;
      });
      return matchKeyword && matchType && matchCampus && matchQuick;
    });

    const sort = SORT_VALUES[d.sortIndex];
    list.sort(function (a, b) {
      if (sort === 'hot') return b.enrollNum - a.enrollNum;
      if (sort === 'credit') return b.publisher.creditScore - a.publisher.creditScore;
      if (sort === 'distance') return a.place.localeCompare(b.place);
      return a.startTime.localeCompare(b.startTime);
    });

    this.setData({
      activities: list,
      isReco: false,
      sectionTitle: '筛选结果',
      showDegraded: false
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
