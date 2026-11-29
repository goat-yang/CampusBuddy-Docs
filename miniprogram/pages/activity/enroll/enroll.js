const mock = require('../../../api/mock.js');
const request = require('../../../api/request.js');

Page({
  data: {
    steps: ['确认活动', '填写留言', '查看结果'],
    current: 0,
    activity: null,
    applyMsg: '',
    demoCode: 0,
    resultOk: false,
    resultText: ''
  },
  onLoad: function (options) {
    this.setData({ activity: mock.findActivity(options.id) });
  },
  onMsg: function (e) {
    this.setData({ applyMsg: e.detail.value });
  },
  next: function () {
    if (this.data.current < 2) {
      this.setData({ current: this.data.current + 1 });
      return;
    }
    this.setData({ resultOk: true, resultText: '报名成功（演示）' });
  },
  prev: function () {
    this.setData({ current: this.data.current - 1 });
  },
  simulate: function (e) {
    const code = Number(e.currentTarget.dataset.code);
    this.setData({
      current: 2,
      demoCode: code,
      resultOk: false,
      resultText: request.CODE_MESSAGE[code] || '操作失败'
    });
  },
  backDetail: function () {
    wx.navigateBack({ delta: 1 });
  }
});
