const mock = require('../../api/mock.js');

Page({
  data: {
    me: null,
    creditText: ''
  },
  onLoad: function () {
    this.setData({
      me: mock.me,
      creditText: mock.CREDIT_LABEL[mock.me.creditLevel] || mock.me.creditLevel
    });
  },
  goCredit: function () {
    wx.navigateTo({ url: '/pages/mine/credit/credit' });
  },
  goInterests: function () {
    wx.navigateTo({ url: '/pages/mine/interests/interests' });
  },
  goFavorites: function () {
    wx.navigateTo({ url: '/pages/mine/favorites/favorites' });
  },
  goLogin: function () {
    wx.navigateTo({ url: '/pages/login/login' });
  },
  placeholder: function (e) {
    wx.showToast({ title: e.currentTarget.dataset.title + '（演示）', icon: 'none' });
  }
});
