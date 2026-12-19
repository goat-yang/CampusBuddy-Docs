const request = require('../../../api/request.js');
const labels = require('../../../api/labels.js');
const config = require('../../../config.js');

const ACTION_BY_STATUS = {
  APPROVED: { text: '你已报名，可取消', kind: 'cancel' },
  APPLYING: { text: '已提交，等待发起人确认', kind: 'notice' },
  WAITLIST: { text: '候补中，可取消', kind: 'cancel' },
  DONE: { text: '已完成', kind: 'readonly' },
  UNSETTLED: { text: '待结算', kind: 'readonly' },
  NOSHOW: { text: '已爽约', kind: 'readonly' },
  CANCELED: { text: '已取消', kind: 'enroll' },
  REJECTED: { text: '未通过', kind: 'readonly' }
};
const DEFAULT_ACTION = { text: '立即报名', kind: 'enroll' };

const CANCELABLE = ['APPLYING', 'APPROVED', 'WAITLIST'];
const SIGNABLE_STATUS = ['SIGNUP', 'GROUPED', 'ONGOING'];
const REASON_KEYS = ['AD', 'HARASS', 'FAKE', 'DISCRIMINATION', 'OTHER'];

function pickPublisher(detail) {
  const profile = detail && detail.publisherProfile;
  if (profile && (profile.nickname || profile.creditScore !== undefined || profile.creditLevel)) {
    return profile;
  }
  return (detail && detail.publisher) || {};
}

function pad(n) { return n < 10 ? '0' + n : '' + n; }
function fmtTime(text) {
  if (!text) return '';
  const d = new Date(String(text).replace(/-/g, '/'));
  if (isNaN(d.getTime())) return String(text);
  return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()) + ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes());
}

function stars(score) {
  const n = Math.max(0, Math.min(5, Number(score) || 0));
  return '★'.repeat(n) + '☆'.repeat(5 - n);
}

function withinReviewWindow(endTime) {
  const t = Date.parse(String(endTime || '').replace(' ', 'T'));
  if (isNaN(t)) return true;
  return Date.now() <= t + 7 * 24 * 60 * 60 * 1000;
}

Page({
  data: {
    detail: null,
    imageDisplayUrls: [],
    publisher: {},
    publisherId: null,
    typeText: '',
    campusText: '',
    statusText: '',
    creditText: '',
    enrollText: '',
    actionText: '',
    actionKind: 'enroll',
    favorited: false,
    canCancel: false,
    canSign: false,
    canReview: false,
    signCode: '',
    reviews: [],
    reviewsLoading: true,
    reviewScore: 5,
    reviewScores: [1, 2, 3, 4, 5],
    reviewTags: labels.REVIEW_TAGS.map(function (name) { return { name: name, on: false }; }),
    reviewContent: '',
    reviewBusy: false,
    reportOpen: false,
    reportBusy: false,
    reportError: '',
    reasonKeys: REASON_KEYS,
    reasonOptions: REASON_KEYS.map(function (k) { return { key: k, label: labels.REASON_TYPE[k] }; }),
    reasonIndex: 2,
    reportContent: ''
  },

  noop: function () {},

  onShow: function () {
    if (this.activityId) this.load();
  },
  onLoad: function (options) {
    this.activityId = options.id;
    this.load();
  },

  load: function () {
    const self = this;
    const id = this.activityId;
    const favReq = request.get('/favorites', { pageNum: 1, pageSize: 50 }, { silent: true })
      .catch(function () { return { list: [] }; });
    const reviewReq = request.get('/activities/' + id + '/reviews', { pageNum: 1, pageSize: 10 }, { silent: true })
      .catch(function () { return { list: [] }; });
    const meReq = request.get('/users/me', {}, { silent: true, redirectOn401: false })
      .catch(function () { return null; });

    Promise.all([
      request.get('/activities/' + id),
      favReq,
      reviewReq,
      meReq
    ]).then(function (results) {
      const detail = results[0];
      const favList = (results[1] && results[1].list) || [];
      const reviews = (results[2] && results[2].list) || [];
      const me = results[3];
      const favorited = favList.some(function (item) {
        return Number(item.id) === Number(id);
      });
      const status = detail.myEnrollmentStatus;
      let action = status ? (ACTION_BY_STATUS[status] || DEFAULT_ACTION) : DEFAULT_ACTION;
      const open = detail.status === 'SIGNUP' || detail.status === 'GROUPED';
      if (!status && Number(detail.remainCount) <= 0 && open) {
        action = detail.allowWaitlist
          ? { text: '加入候补', kind: 'enroll' }
          : { text: '名额已满', kind: 'readonly' };
      }
      if (detail.status === 'OFFLINE') {
        action = { text: '活动已下架', kind: 'readonly' };
      }
      const publisher = pickPublisher(detail);
      const publisherId = detail.publisher && detail.publisher.id;
      const meId = (me && me.id) || wx.getStorageSync('userId');
      if (meId) wx.setStorageSync('userId', meId);
      const isPublisher = publisherId && meId && Number(publisherId) === Number(meId);
      if (isPublisher) action = { text: '你发起的活动', kind: 'readonly' };
      const rawImages = detail.images || detail.imageUrls || [];
      const canSign = !isPublisher && status === 'APPROVED' && SIGNABLE_STATUS.indexOf(detail.status) >= 0;
      const canReview = !isPublisher && detail.status === 'FINISHED' && status === 'DONE' && withinReviewWindow(detail.endTime);
      if (canSign) action = { text: '签到', kind: 'sign' };
      self.setData({
        detail: detail,
        imageDisplayUrls: rawImages.map(config.imageUrl),
        publisher: publisher,
        publisherId: publisherId,
        typeText: labels.TYPE_LABEL[detail.type] || detail.type,
        campusText: labels.CAMPUS_LABEL[detail.campus] || detail.campus,
        statusText: labels.STATUS_LABEL[detail.status] || detail.status,
        creditText: labels.CREDIT_LABEL[publisher.creditLevel] || publisher.creditLevel || '',
        enrollText: status ? (labels.ENROLL_LABEL[status] || status) : '未报名',
        actionText: action.text,
        actionKind: action.kind,
        canCancel: !isPublisher && detail.status !== 'OFFLINE' && CANCELABLE.indexOf(status) >= 0,
        canSign: canSign,
        canReview: canReview,
        signCode: isPublisher && detail.signCode ? detail.signCode : '',
        favorited: favorited,
        reviews: reviews.map(function (r, index) {
          return {
            key: (r.fromUser && r.fromUser.id ? r.fromUser.id : 'u') + '-' + (r.createTime || index),
            fromUserId: r.fromUser && r.fromUser.id,
            nickname: (r.fromUser && r.fromUser.nickname) || '匿名',
            score: r.score,
            stars: stars(r.score),
            content: r.content,
            createTime: fmtTime(r.createTime)
          };
        }),
        reviewsLoading: false
      });
    }).catch(function () {
      self.setData({ reviewsLoading: false });
    });
  },

  previewImage: function (e) {
    const current = e.currentTarget.dataset.src;
    const urls = this.data.imageDisplayUrls || [];
    if (!current || !urls.length) return;
    wx.previewImage({ current: current, urls: urls });
  },

  onAction: function () {
    const kind = this.data.actionKind;
    if (kind === 'readonly') return;
    if (kind === 'enroll') {
      wx.navigateTo({ url: '/pages/activity/enroll/enroll?id=' + this.activityId });
      return;
    }
    if (kind === 'cancel') {
      this.confirmCancel();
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

  confirmCancel: function () {
    const self = this;
    wx.showModal({
      title: '取消报名',
      content: '取消后名额会立即释放。活动开始前 2 小时内取消可能扣信用分，具体以服务端记录为准。确定取消吗？',
      confirmText: '确认取消',
      confirmColor: '#d93025',
      success: function (res) {
        if (!res.confirm) return;
        request.del('/activities/' + self.activityId + '/enroll').then(function () {
          wx.showToast({ title: '已取消报名', icon: 'success' });
          self.load();
        }).catch(function () {});
      }
    });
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

  onReviewScore: function (e) {
    this.setData({ reviewScore: Number(e.currentTarget.dataset.score) });
  },
  onReviewTag: function (e) {
    const name = e.currentTarget.dataset.name;
    const reviewTags = this.data.reviewTags.map(function (item) {
      return item.name === name ? { name: item.name, on: !item.on } : item;
    });
    this.setData({ reviewTags: reviewTags });
  },
  onReviewInput: function (e) {
    this.setData({ reviewContent: e.detail.value });
  },
  submitReview: function () {
    if (this.data.reviewBusy) return;
    const content = (this.data.reviewContent || '').trim();
    if (!content) {
      wx.showToast({ title: '请填写评价', icon: 'none' });
      return;
    }
    const tags = this.data.reviewTags.filter(function (item) { return item.on; }).map(function (item) { return item.name; });
    const self = this;
    this.setData({ reviewBusy: true });
    request.post('/reviews', {
      activityId: Number(this.activityId),
      score: this.data.reviewScore,
      content: content,
      tags: tags
    }).then(function () {
      wx.showToast({ title: '评价已留下', icon: 'success' });
      self.setData({
        reviewBusy: false,
        reviewContent: '',
        reviewScore: 5,
        reviewTags: labels.REVIEW_TAGS.map(function (name) { return { name: name, on: false }; }),
        canReview: false
      });
      self.load();
    }).catch(function () {
      self.setData({ reviewBusy: false });
    });
  },

  goReviewer: function (e) {
    const id = e.currentTarget.dataset.id;
    if (!id) return;
    wx.navigateTo({ url: '/pages/user/profile/profile?id=' + id });
  },

  toggleFavorite: function () {
    const self = this;
    request.post('/favorites/' + this.activityId, {}).then(function (data) {
      const favorited = !!(data && data.favorited);
      self.setData({ favorited: favorited });
      wx.showToast({ title: favorited ? '已收藏' : '已取消收藏', icon: 'success' });
    }).catch(function () {});
  },

  goPublisher: function () {
    if (!this.data.publisherId) return;
    wx.navigateTo({ url: '/pages/user/profile/profile?id=' + this.data.publisherId });
  },

  openReport: function () {
    this.setData({ reportOpen: true, reportError: '', reportContent: '', reasonIndex: 2 });
  },
  closeReport: function () {
    this.setData({ reportOpen: false });
  },
  onReasonChange: function (e) {
    this.setData({ reasonIndex: Number(e.detail.value) });
  },
  onReportInput: function (e) {
    this.setData({ reportContent: e.detail.value });
  },
  submitReport: function () {
    const self = this;
    const content = (this.data.reportContent || '').trim();

    if (content.length < 5) {
      this.setData({ reportError: '请补充至少 5 个字的说明' });
      return;
    }
    this.setData({ reportBusy: true, reportError: '' });
    request.post('/reports', {
      targetType: 'ACTIVITY',
      targetId: Number(this.activityId),
      reasonType: REASON_KEYS[this.data.reasonIndex],
      content: content,
      evidenceUrls: []
    }, { silent: true }).then(function (data) {
      self.setData({ reportOpen: false, reportBusy: false });
      wx.showToast({ title: '举报已提交', icon: 'success' });
      if (data && data.id) {
        wx.navigateTo({ url: '/pages/report/status/status?id=' + data.id });
      }
    }).catch(function (err) {
      self.setData({
        reportBusy: false,
        reportError: (err && (request.CODE_MESSAGE[err.code] || err.message)) || '提交失败，请重试'
      });
    });
  }
});
