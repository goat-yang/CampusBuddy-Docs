const request = require('../../api/request.js');
const labels = require('../../api/labels.js');

Page({
  data: {
    me: null,
    campusText: '',
    creditText: ''
  },
  onShow: function () {
    const self = this;
    request.get('/users/me').then(function (me) {
      self.setData({
        me: me,
        campusText: labels.CAMPUS_LABEL[me.campus] || me.campus || '校区未填写',
        creditText: labels.CREDIT_LABEL[me.creditLevel] || me.creditLevel || ''
      });
    }).catch(function () {
      self.setData({ me: null, creditText: '' });
    });
  },
  goCredit: function () {
    wx.navigateTo({ url: '/pages/mine/credit/credit' });
  },
  goEditProfile: function () {
    wx.navigateTo({ url: '/pages/mine/profile/profile' });
  },
  goFootprints: function () {
    wx.navigateTo({ url: '/pages/mine/footprints/footprints' });
  },
  goInterests: function () {
    wx.navigateTo({ url: '/pages/mine/interests/interests' });
  },
  goFavorites: function () {
    wx.navigateTo({ url: '/pages/mine/favorites/favorites' });
  },
  goSettings: function () {
    wx.navigateTo({ url: '/pages/mine/settings/settings' });
  },
  goLegal: function () {
    wx.navigateTo({ url: '/pages/mine/legal/legal' });
  },
  goLogin: function () {
    wx.navigateTo({ url: '/pages/login/login' });
  }
});
