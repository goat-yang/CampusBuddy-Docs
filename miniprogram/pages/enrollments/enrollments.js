const request = require('../../api/request.js');
const labels = require('../../api/labels.js');

function asEnrollment(card) {
  return {
    id: card.id,
    activityId: card.id,
    title: card.title,
    startTime: card.startTime,
    place: card.place,
    statusText: labels.STATUS_LABEL[card.status] || card.status,
    signupTime: ''
  };
}

Page({
  data: {
    tabs: ['我报名的', '我发布的'],
    tabIndex: 0,
    enrollments: [],
    published: []
  },
  onShow: function () {
    const self = this;
    request.get('/users/me/activities', { role: 'enrolled', pageNum: 1, pageSize: 20 }).then(function (page) {
      self.setData({ enrollments: ((page && page.list) || []).map(asEnrollment) });
    }).catch(function () {});
    request.get('/users/me/activities', { role: 'published', pageNum: 1, pageSize: 20 }).then(function (page) {
      self.setData({ published: (page && page.list) || [] });
    }).catch(function () {});
  },
  onTab: function (e) {
    this.setData({ tabIndex: Number(e.currentTarget.dataset.index) });
  },
  goDetail: function (e) {
    const id = (e.detail && e.detail.id) || e.currentTarget.dataset.id;
    if (!id) return;
    // 「我发布的」进入发布管理页（名单/审核/结算）；「我报名的」进普通详情。
    if (this.data.tabIndex === 1) {
      wx.navigateTo({ url: '/pages/published/published?id=' + id });
      return;
    }
    wx.navigateTo({ url: '/pages/activity/detail/detail?id=' + id });
  }
});
