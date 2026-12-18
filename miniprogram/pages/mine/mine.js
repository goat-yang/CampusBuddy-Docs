const request = require('../../api/request.js');
const labels = require('../../api/labels.js');

Page({
  data: {
    me: null,
    creditText: ''
  },
  onShow: function () {
    const self = this;
    request.get('/users/me').then(function (me) {
      self.setData({
        me: me,
        creditText: labels.CREDIT_LABEL[me.creditLevel] || me.creditLevel || ''
      });
    }).catch(function () {
      self.setData({ me: null, creditText: '' });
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
    wx.showToast({ title: (e.currentTarget.dataset.title || '该功能') + '还没接上', icon: 'none' });
  }
});
