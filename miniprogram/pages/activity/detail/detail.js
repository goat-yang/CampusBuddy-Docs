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
const REASON_KEYS = ['AD', 'HARASS', 'FAKE', 'DISCRIMINATION', 'OTHER'];

// 契约里 publisherProfile 必填，但后端异常时可能返回空对象，此时回退到 publisher。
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

Page({
  data: {
    detail: null,
    // 后端 images 是 /files/xxx.jpg 相对路径，展示需拼完整域名；原始数据不变。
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
    reviews: [],
    reviewsLoading: true,
    // 举报弹窗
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
      const publisher = pickPublisher(detail);
      const publisherId = detail.publisher && detail.publisher.id;
      const meId = (me && me.id) || wx.getStorageSync('userId');
      if (meId) wx.setStorageSync('userId', meId);
      const isPublisher = publisherId && meId && Number(publisherId) === Number(meId);
      if (isPublisher) action = { text: '你发起的活动', kind: 'readonly' };
      // 契约/后端详情字段名是 images（imageUrls 仅用于发布写请求）；兼容两种写法以防后端差异。
      const rawImages = detail.images || detail.imageUrls || [];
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
        canCancel: CANCELABLE.indexOf(status) >= 0,
        favorited: favorited,
        reviews: reviews.map(function (r) {
          return {
            id: r.id,
            nickname: (r.fromUser && r.fromUser.nickname) || '匿名',
            score: r.score,
            stars: '★'.repeat(Math.max(0, Math.min(5, r.score || 0))) + '☆'.repeat(5 - Math.max(0, Math.min(5, r.score || 0))),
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
  },

  goPublisher: function () {
    if (!this.data.publisherId) return;
    wx.navigateTo({ url: '/pages/user/profile/profile?id=' + this.data.publisherId });
  },

  // 举报弹窗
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
