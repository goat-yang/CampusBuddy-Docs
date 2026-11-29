const mock = require('../../api/mock.js');

Page({
  data: {
    tabs: ['我报名的', '我发布的'],
    tabIndex: 0,
    enrollments: [],
    published: []
  },
  onLoad: function () {
    // 接真实接口时：两个分段共用 GET /users/me/activities，
    // 传 role=enrolled 拿「我报名的」、role=published 拿「我发布的」，返回 ActivityCardPageEnvelope。
    // 原型阶段报名记录来自 mock.enrollments，把报名记录与对应活动拼起来展示，状态文案取自 ENROLL_LABEL。
    const enrollments = mock.enrollments.map(function (item) {
      const activity = mock.findActivity(item.activityId);
      return {
        id: item.id,
        activityId: item.activityId,
        title: activity.title,
        startTime: activity.startTime,
        place: activity.place,
        campusText: mock.CAMPUS_LABEL[activity.campus] || activity.campus,
        statusText: mock.ENROLL_LABEL[item.status] || item.status,
        signupTime: item.signupTime
      };
    });
    // 我发布的：只挑出 publisher 是自己的人。
    const published = mock.activities.filter(function (item) {
      return item.publisher.id === mock.me.id;
    });
    this.setData({ enrollments: enrollments, published: published });
  },
  onTab: function (e) {
    this.setData({ tabIndex: Number(e.currentTarget.dataset.index) });
  },
  goDetail: function (e) {
    wx.navigateTo({ url: '/pages/activity/detail/detail?id=' + e.currentTarget.dataset.id });
  }
});
