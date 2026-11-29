const mock = require('../../../api/mock.js');

// 静态原型：收藏列表来自 mock.favorites，卡片字段取自 OpenAPI ActivityCard。
// 接真实接口时改为 GET /favorites，返回 ActivityCardPageEnvelope，分页取 data.list（字段 items 不存在）。
Page({
  data: {
    favorites: []
  },
  onLoad: function () {
    this.setData({ favorites: mock.favorites });
  },
  goDetail: function (e) {
    wx.navigateTo({ url: '/pages/activity/detail/detail?id=' + e.currentTarget.dataset.id });
  }
});
