const mock = require('../../../api/mock.js');

Page({
  data: {
    list: [],
    score: 0,
    creditText: ''
  },
  onLoad: function () {
    this.setData({
      list: mock.creditLogs,
      score: mock.me.creditScore,
      creditText: mock.CREDIT_LABEL[mock.me.creditLevel] || mock.me.creditLevel
    });
  }
});
