const request = require('../../../api/request.js');
const labels = require('../../../api/labels.js');

function pad(n) { return n < 10 ? '0' + n : '' + n; }
function fmtTime(text) {
  if (!text) return '';
  const d = new Date(String(text).replace(/-/g, '/'));
  if (isNaN(d.getTime())) return String(text);
  return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()) + ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes());
}

Page({
  data: {
    report: null,
    loading: true,
    statusText: '',
    reasonText: '',
    targetText: '',
    createTime: ''
  },
  onLoad: function (options) {
    this.reportId = options.id;
    const self = this;
    request.get('/reports/' + this.reportId).then(function (report) {
      self.setData({
        report: report,
        loading: false,
        statusText: labels.REPORT_STATUS[report.status] || report.status,
        reasonText: labels.REASON_TYPE[report.reasonType] || report.reasonType,
        targetText: (report.targetType === 'ACTIVITY' ? '活动' : '用户') + ' #' + report.targetId,
        createTime: fmtTime(report.createTime)
      });
    }).catch(function () {
      self.setData({ loading: false });
    });
  },
  goTarget: function () {
    const report = this.data.report;
    if (!report || report.targetType !== 'ACTIVITY') return;
    wx.navigateTo({ url: '/pages/activity/detail/detail?id=' + report.targetId });
  },
  goNotifications: function () {
    // 消息页是 tabBar 页面，必须用 switchTab；navigateTo 会静默失败（表现为按钮点了没反应）。
    wx.switchTab({ url: '/pages/message/message' });
  }
});
