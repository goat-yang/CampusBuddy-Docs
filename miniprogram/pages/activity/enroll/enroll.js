const request = require('../../../api/request.js');
const labels = require('../../../api/labels.js');

Page({
  data: {
    steps: ['确认活动', '填写留言', '查看结果'],
    current: 0,
    activity: null,
    applyMsg: '',
    resultOk: false,
    resultText: '',
    resultStatus: '',
    submitting: false
  },
  onLoad: function (options) {
    this.activityId = options.id;
    const self = this;
    request.get('/activities/' + options.id).then(function (detail) {
      self.setData({ activity: detail });
    }).catch(function () {});
  },
  onMsg: function (e) {
    this.setData({ applyMsg: e.detail.value });
  },
  next: function () {
    if (this.data.current === 0) {
      if (!this.data.activity) return;
      this.setData({ current: 1 });
      return;
    }
    if (this.data.current === 1) {
      this.submit();
      return;
    }
    wx.navigateBack({ delta: 1 });
  },
  submit: function () {
    if (this.data.submitting) return;
    const self = this;
    this.setData({ submitting: true });
    request.request({
      url: '/activities/' + this.activityId + '/enroll',
      method: 'POST',
      data: { applyMsg: this.data.applyMsg || '' },
      idempotent: true,
      silent: true
    }).then(function (data) {
      const status = data && data.status ? data.status : '';
      const label = labels.ENROLL_LABEL[status] || status;
      self.setData({
        current: 2,
        submitting: false,
        resultOk: true,
        resultStatus: label,
        resultText: '报名已提交'
      });
    }).catch(function (body) {
      self.setData({
        current: 2,
        submitting: false,
        resultOk: false,
        resultStatus: body && body.code ? String(body.code) : '',
        resultText: (body && (request.CODE_MESSAGE[body.code] || body.message)) || '报名失败'
      });
    });
  },
  prev: function () {
    if (this.data.current <= 0) return;
    this.setData({ current: this.data.current - 1 });
  },
  backDetail: function () {
    wx.navigateBack({ delta: 1 });
  }
});
