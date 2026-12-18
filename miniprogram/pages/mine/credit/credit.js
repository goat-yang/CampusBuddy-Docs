const request = require('../../../api/request.js');
const labels = require('../../../api/labels.js');

Page({
  data: {
    list: [],
    score: 0,
    creditText: ''
  },
  onShow: function () {
    const self = this;
    request.get('/users/me').then(function (me) {
      self.setData({
        score: me.creditScore,
        creditText: labels.CREDIT_LABEL[me.creditLevel] || me.creditLevel || ''
      });
    }).catch(function () {});
    request.get('/users/me/credit/logs', { pageNum: 1, pageSize: 20 }).then(function (page) {
      self.setData({ list: (page && page.list) || [] });
    }).catch(function () {});
  }
});
