const request = require('../../../api/request.js');

Page({
  data: {
    favorites: []
  },
  onShow: function () {
    const self = this;
    request.get('/favorites', { pageNum: 1, pageSize: 20 }).then(function (page) {
      self.setData({ favorites: (page && page.list) || [] });
    }).catch(function () {});
  },
  goDetail: function (e) {
    const id = (e.detail && e.detail.id) || e.currentTarget.dataset.id;
    if (!id) return;
    wx.navigateTo({ url: '/pages/activity/detail/detail?id=' + id });
  }
});
