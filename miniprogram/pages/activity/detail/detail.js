const mock = require('../../../api/mock.js');

// 报名状态决定主操作按钮：文案来自服务端状态，前端只做展示映射，不判断能否报名/发布。
// 已报名(APPROVED) 且活动进行中 → 签到；其余状态给对应提示或只读文案。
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
  onLoad: function (options) {
    const detail = mock.detail(options.id);
    const status = detail.myEnrollmentStatus;
    const action = status ? (ACTION_BY_STATUS[status] || DEFAULT_ACTION) : DEFAULT_ACTION;
    this.setData({
      detail: detail,
      typeText: mock.TYPE_LABEL[detail.type] || detail.type,
      campusText: mock.CAMPUS_LABEL[detail.campus] || detail.campus,
      statusText: mock.STATUS_LABEL[detail.status] || detail.status,
      creditText: mock.CREDIT_LABEL[detail.publisherProfile.creditLevel] || detail.publisherProfile.creditLevel,
      enrollText: status ? mock.ENROLL_LABEL[status] : '未报名',
      actionText: action.text,
      actionKind: action.kind
    });
  },
  onAction: function () {
    const kind = this.data.actionKind;
    if (kind === 'enroll') {
      wx.navigateTo({ url: '/pages/activity/enroll/enroll?id=' + this.data.detail.id });
      return;
    }
    if (kind === 'sign') {
      this.doSign();
      return;
    }
    if (kind === 'notice') {
      wx.showToast({ title: this.data.actionText + '，请留意通知', icon: 'none' });
      return;
    }
    // readonly：仅展示状态，不响应
  },
  doSign: function () {
    // 真实接口：POST /activities/{id}/sign（SignRequest { token }，写操作带 Idempotency-Key）。
    // token 是签到码，由发起人提供；能否签到、是否已签到由服务端判定，前端不预判。
    // 原型阶段不调网络，只演示交互流程。
    wx.showModal({
      title: '活动签到',
      content: '签到码由活动发起人在现场提供',
      editable: true,
      placeholderText: '请输入签到码',
      confirmText: '确认签到',
      success: (res) => {
        if (!res.confirm) return;
        if (!res.content) {
          wx.showToast({ title: '请输入签到码', icon: 'none' });
          return;
        }
        wx.showToast({ title: '签到成功（演示）', icon: 'none' });
      }
    });
  },
  toggleFavorite: function () {
    this.setData({ favorited: !this.data.favorited });
    wx.showToast({ title: this.data.favorited ? '已收藏（演示）' : '已取消收藏（演示）', icon: 'none' });
  }
});
