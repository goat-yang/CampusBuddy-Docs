const mock = require('../../../api/mock.js');

Page({
  data: {
    detail: null,
    typeText: '',
    campusText: '',
    statusText: '',
    creditText: '',
    enrollText: '未报名',
    favorited: false
  },
  onLoad: function (options) {
    const detail = mock.detail(options.id);
    this.setData({
      detail: detail,
      typeText: mock.TYPE_LABEL[detail.type] || detail.type,
      campusText: mock.CAMPUS_LABEL[detail.campus] || detail.campus,
      statusText: mock.STATUS_LABEL[detail.status] || detail.status,
      creditText: mock.CREDIT_LABEL[detail.publisherProfile.creditLevel] || detail.publisherProfile.creditLevel,
      enrollText: detail.myEnrollmentStatus
        ? mock.ENROLL_LABEL[detail.myEnrollmentStatus]
        : '未报名'
    });
  },
  goEnroll: function () {
    wx.navigateTo({ url: '/pages/activity/enroll/enroll?id=' + this.data.detail.id });
  },
  toggleFavorite: function () {
    this.setData({ favorited: !this.data.favorited });
    wx.showToast({ title: this.data.favorited ? '已收藏（演示）' : '已取消收藏（演示）', icon: 'none' });
  }
});
