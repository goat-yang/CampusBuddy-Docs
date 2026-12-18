const request = require('../../../api/request.js');

Page({
  data: {
    list: [],
    loading: true
  },
  onShow: function () {
    const self = this;
    request.get('/users/me/footprints').then(function (data) {
      const list = Array.isArray(data) ? data : ((data && data.list) || []);
      self.setData({ list: list, loading: false });
    }).catch(function () {
      self.setData({ loading: false });
    });
  },
  goDetail: function (e) {
    wx.navigateTo({ url: '/pages/activity/detail/detail?id=' + e.currentTarget.dataset.id });
  }
});
