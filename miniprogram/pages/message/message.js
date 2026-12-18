const request = require('../../api/request.js');

Page({
  data: {
    list: [],
    unreadCount: 0
  },
  onShow: function () {
    this.load();
  },
  load: function () {
    const self = this;
    request.get('/notifications', { pageNum: 1, pageSize: 20 }).then(function (page) {
      self.setData({
        list: (page && page.list) || [],
        unreadCount: page && page.unreadCount ? page.unreadCount : 0
      });
    }).catch(function () {});
  },
  onRead: function (e) {
    const id = Number(e.currentTarget.dataset.id);
    if (!id) return;
    const self = this;
    request.patch('/notifications/' + id + '/read', { readFlag: true }).then(function () {
      const list = self.data.list.map(function (item) {
        return item.id === id ? Object.assign({}, item, { readFlag: true }) : item;
      });
      const unread = list.filter(function (item) { return !item.readFlag; }).length;
      self.setData({ list: list, unreadCount: unread });
    }).catch(function () {});
  },
  goDetail: function (e) {
    const id = Number(e.currentTarget.dataset.id);
    if (!id) return;
    wx.navigateTo({ url: '/pages/activity/detail/detail?id=' + id });
  }
});
