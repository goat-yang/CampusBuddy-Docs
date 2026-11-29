const mock = require('../../api/mock.js');

Page({
  data: {
    list: [],
    unreadCount: 0
  },
  onShow: function () {
    this.setData({
      list: mock.notifications,
      unreadCount: mock.unreadCount()
    });
  },
  onRead: function (e) {
    const id = Number(e.currentTarget.dataset.id);
    const list = this.data.list.map(function (item) {
      return item.id === id ? Object.assign({}, item, { readFlag: true }) : item;
    });
    mock.notifications = list;
    this.setData({ list: list, unreadCount: mock.unreadCount() });
    wx.showToast({ title: '已标记为已读（演示）', icon: 'none' });
  },
  goDetail: function (e) {
    const id = Number(e.currentTarget.dataset.id);
    if (!id) return;
    wx.navigateTo({ url: '/pages/activity/detail/detail?id=' + id });
  }
});
