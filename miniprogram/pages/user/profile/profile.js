const request = require('../../../api/request.js');
const labels = require('../../../api/labels.js');

// 与网页端 maskNickname 一致的脱敏：保留首尾，中间用 * 代替。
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

Page({
  data: {
    profile: null,
    loading: true,
    displayName: '',
    campusText: '',
    creditText: '',
    reviewText: '--',
    reviewCount: 0
  },
  onLoad: function (options) {
    const self = this;
    request.get('/users/' + options.id + '/profile').then(function (profile) {
      const summary = profile.reviewSummary || {};
      self.setData({
        profile: profile,
        loading: false,
        displayName: maskNickname(profile.nickname),
        campusText: labels.CAMPUS_LABEL[profile.campus] || '校区未填写',
        creditText: labels.CREDIT_LABEL[profile.creditLevel] || profile.creditLevel || '',
        reviewText: reviewScore(summary),
        reviewCount: summary.count || 0
      });
    }).catch(function () {
      self.setData({ loading: false });
    });
  }
});
