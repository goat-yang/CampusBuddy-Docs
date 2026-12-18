const request = require('../../../api/request.js');
const labels = require('../../../api/labels.js');

const ACTION_BY_STATUS = {
  APPROVED: { text: '去签到', kind: 'sign' },
  APPLYING: { text: '审核中', kind: 'notice' },
  WAITLIST: { text: '候补中', kind: 'notice' },
  DONE: { text: '已完成', kind: 'readonly' },
  UNSETTLED: { text: '待结算', kind: 'readonly' },
  NOSHOW: { text: '已爽约', kind: 'readonly' },
  CANCELED: { text: '已取消', kind: 'enroll' },
  REJECTED: { text: '未通过', kind: 'readonly' }
};
const DEFAULT_ACTION = { text: '立即报名', kind: 'enroll' };

Page({
  data: {
    detail: null,
    typeText: '',
    campusText: '',
    statusText: '',
    creditText: '',
    enrollText: '未报名',
    actionText: '立即报名',
    actionKind: 'enroll',
    favorited: false
  },
  onShow: function () {
    if (this.activityId) this.load();
  },
  onLoad: function (options) {
    this.activityId = options.id;
    this.load();
  },
  load: function () {
    const self = this;
    request.get('/activities/' + this.activityId).then(function (detail) {
      const status = detail.myEnrollmentStatus;
      let action = status ? (ACTION_BY_STATUS[status] || DEFAULT_ACTION) : DEFAULT_ACTION;
      const open = detail.status === 'SIGNUP' || detail.status === 'GROUPED';
      if (!status && detail.remainCount <= 0 && open) {
        action = detail.allowWaitlist
          ? { text: '加入候补', kind: 'enroll' }
          : { text: '名额已满', kind: 'readonly' };
      }
      const publisher = detail.publisherProfile || detail.publisher || {};
      self.setData({
        detail: detail,
        typeText: labels.TYPE_LABEL[detail.type] || detail.type,
        campusText: labels.CAMPUS_LABEL[detail.campus] || detail.campus,
        statusText: labels.STATUS_LABEL[detail.status] || detail.status,
        creditText: labels.CREDIT_LABEL[publisher.creditLevel] || publisher.creditLevel || '',
        enrollText: status ? (labels.ENROLL_LABEL[status] || status) : '未报名',
        actionText: action.text,
        actionKind: action.kind
      });
    }).catch(function () {});
  },
  onAction: function () {
    const kind = this.data.actionKind;
    if (kind === 'enroll') {
      wx.navigateTo({ url: '/pages/activity/enroll/enroll?id=' + this.activityId });
      return;
    }
    if (kind === 'sign') {
      this.doSign();
      return;
    }
    if (kind === 'notice') {
      wx.showToast({ title: this.data.actionText + '，请留意通知', icon: 'none' });
    }
  },
  doSign: function () {
    const self = this;
    wx.showModal({
      title: '活动签到',
      content: '签到码由活动发起人在现场提供',
      editable: true,
      placeholderText: '请输入签到码',
      confirmText: '确认签到',
      success: function (res) {
        if (!res.confirm) return;
        if (!res.content) {
          wx.showToast({ title: '请输入签到码', icon: 'none' });
          return;
        }
        request.post('/activities/' + self.activityId + '/sign', { token: res.content }).then(function () {
          wx.showToast({ title: '签到成功', icon: 'success' });
          self.load();
        }).catch(function () {});
      }
    });
  },
  toggleFavorite: function () {
    if (this.data.favorited) {
      wx.showToast({ title: '已经收藏过', icon: 'none' });
      return;
    }
    const self = this;
    request.post('/favorites/' + this.activityId, {}).then(function (data) {
      self.setData({ favorited: !!(data && data.favorited) });
      wx.showToast({ title: '已收藏', icon: 'success' });
    }).catch(function () {});
  }
});
