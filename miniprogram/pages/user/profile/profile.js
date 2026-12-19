const request = require('../../../api/request.js');
const labels = require('../../../api/labels.js');

function maskNickname(name) {
  const text = String(name || '同学');
  if (text.length <= 2) return text;
  return text.charAt(0) + '*'.repeat(text.length - 2) + text.charAt(text.length - 1);
}

function reviewScore(summary) {
  if (!summary || summary.avgScore == null || summary.avgScore === '') return '--';
  const score = Number(summary.avgScore);
  if (!isFinite(score)) return '--';
  return Number.isInteger(score) ? String(score) : score.toFixed(1);
}

function stars(score) {
  const n = Math.max(0, Math.min(5, Number(score) || 0));
  return '★'.repeat(n) + '☆'.repeat(5 - n);
}

Page({
  data: {
    profile: null,
    loading: true,
    displayName: '',
    campusText: '',
    creditText: '',
    reviewText: '--',
    reviewCount: 0,
    activities: [],
    reviews: []
  },
  onLoad: function (options) {
    this.userId = options.id;
    this.load();
  },
  load: function () {
    const self = this;
    const id = this.userId;
    this.setData({ loading: true });
    Promise.all([
      request.get('/users/' + id + '/profile'),
      request.get('/users/' + id + '/activities', { pageNum: 1, pageSize: 12 }),
      request.get('/users/' + id + '/reviews', { pageNum: 1, pageSize: 12 })
    ]).then(function (results) {
      const profile = results[0];
      const summary = profile.reviewSummary || {};
      const reviews = ((results[2] && results[2].list) || []).map(function (item, index) {
        return {
          key: (item.activityId || 'a') + '-' + (item.createTime || index) + '-' + ((item.fromUser && item.fromUser.id) || 'u'),
          activityId: item.activityId,
          activityTitle: item.activityTitle || '活动',
          fromUserId: item.fromUser && item.fromUser.id,
          nickname: (item.fromUser && item.fromUser.nickname) || '同学',
          stars: stars(item.score),
          content: item.content,
          createTime: item.createTime
        };
      });
      self.setData({
        profile: profile,
        loading: false,
        displayName: maskNickname(profile.nickname),
        campusText: labels.CAMPUS_LABEL[profile.campus] || '校区未填写',
        creditText: labels.CREDIT_LABEL[profile.creditLevel] || profile.creditLevel || '',
        reviewText: reviewScore(summary),
        reviewCount: summary.count || 0,
        activities: (results[1] && results[1].list) || [],
        reviews: reviews
      });
    }).catch(function () {
      self.setData({ loading: false, profile: null });
    });
  },
  goDetail: function (e) {
    const id = (e.detail && e.detail.id) || e.currentTarget.dataset.id;
    if (!id) return;
    wx.navigateTo({ url: '/pages/activity/detail/detail?id=' + id });
  },
  goReviewer: function (e) {
    const id = e.currentTarget.dataset.id;
    if (!id) return;
    wx.navigateTo({ url: '/pages/user/profile/profile?id=' + id });
  }
});
