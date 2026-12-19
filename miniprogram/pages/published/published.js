const request = require('../../api/request.js');
const labels = require('../../api/labels.js');

const ENROLL_TEXT = {
  APPLYING: '待确认',
  APPROVED: '已通过',
  WAITLIST: '候补',
  REJECTED: '未通过',
  CANCELED: '已取消',
  DONE: '已到场',
  NOSHOW: '已爽约',
  UNSETTLED: '待结算'
};

function decorate(item) {
  return Object.assign({}, item, {
    statusText: labels.STATUS_LABEL[item.status] || item.status,
    canManage: item.status !== 'DRAFT' && item.status !== 'PENDING' && item.status !== 'REJECTED'
  });
}

Page({
  data: {
    list: [],
    loading: true,
    expandedId: null,
    records: [],
    recordsLoading: false,
    presentMap: {},
    busy: false,
    rejectOpen: false,
    rejectReason: '',
    rejectTargetId: null,
    isClub: false,
    expandedOffline: false,
    expandedFinished: false
  },

  onLoad: function (options) {
    this.focusId = options && options.id ? String(options.id) : '';
  },

  onShow: function () {
    this.load();
  },

  noop: function () {},

  load: function () {
    const self = this;
    request.get('/users/me/activities', { role: 'published', pageNum: 1, pageSize: 50 }).then(function (page) {
      const list = ((page && page.list) || []).map(decorate);
      self.setData({ list: list, loading: false });
      // 从「我发布的」卡片进入时自动展开对应活动的名单。
      if (self.focusId) {
        const target = list.filter(function (item) { return String(item.id) === self.focusId; })[0];
        if (target) self.toggleExpand({ currentTarget: { dataset: { id: target.id } } });
      }
    }).catch(function () {
      self.setData({ loading: false });
    });
  },

  toggleExpand: function (e) {
    const id = e.currentTarget.dataset.id;
    const self = this;
    if (this.data.expandedId === id) {
      this.setData({ expandedId: null, records: [] });
      return;
    }
    const current = (this.data.list || []).filter(function (item) { return String(item.id) === String(id); })[0];
    this.setData({
      expandedId: id,
      expandedOffline: !!(current && current.status === 'OFFLINE'),
      expandedFinished: !!(current && (current.status === 'OFFLINE' || current.status === 'FINISHED')),
      records: [],
      recordsLoading: true,
      presentMap: {}
    });
    request.get('/activities/' + id + '/enrollments', { pageNum: 1, pageSize: 50 }).then(function (page) {
      const rows = (page && page.list) || [];
      const pending = rows.filter(function (r) { return r.status === 'APPLYING'; });
      const approved = rows.filter(function (r) { return r.status === 'APPROVED'; });
      const closed = rows.filter(function (r) { return ['APPLYING', 'APPROVED'].indexOf(r.status) < 0; });
      self.setData({
        recordsLoading: false,
        pending: pending.map(self.decorateRecord),
        approved: approved.map(self.decorateRecord),
        closed: closed.map(self.decorateRecord)
      });
    }).catch(function () {
      self.setData({ recordsLoading: false });
    });
  },

  decorateRecord: function (r) {
    return {
      id: r.id,
      activityId: r.activityId,
      userId: r.user && r.user.id,
      nickname: (r.user && r.user.nickname) || '同学',
      college: (r.user && r.user.college) || '学院未填写',
      creditScore: r.user && r.user.creditScore,
      applyMsg: r.applyMsg,
      statusText: ENROLL_TEXT[r.status] || r.status
    };
  },

  audit: function (e) {
    const id = e.currentTarget.dataset.id;
    const action = e.currentTarget.dataset.action;
    const self = this;
    const current = (this.data.list || []).filter(function (item) {
      return String(item.id) === String(self.data.expandedId);
    })[0];
    if (current && current.status === 'OFFLINE') {
      wx.showToast({ title: '活动已下架，不能再处理报名', icon: 'none' });
      return;
    }
    if (action === 'REJECT') {
      this.setData({ rejectOpen: true, rejectTargetId: id, rejectReason: '' });
      return;
    }
    this.setData({ busy: true });
    request.post('/enrollments/' + id + '/audit', { action: action }).then(function () {
      wx.showToast({ title: action === 'APPROVE' ? '已通过' : '已移出', icon: 'success' });
      self.reloadRecords();
    }).catch(function () {}).then(function () {
      self.setData({ busy: false });
    });
  },

  onRejectInput: function (e) {
    this.setData({ rejectReason: e.detail.value });
  },
  closeReject: function () {
    this.setData({ rejectOpen: false });
  },
  confirmReject: function () {
    const self = this;
    const id = this.data.rejectTargetId;
    this.setData({ busy: true });
    request.post('/enrollments/' + id + '/audit', {
      action: 'REJECT',
      reason: this.data.rejectReason || null
    }).then(function () {
      wx.showToast({ title: '已拒绝', icon: 'success' });
      self.setData({ rejectOpen: false });
      self.reloadRecords();
    }).catch(function () {}).then(function () {
      self.setData({ busy: false });
    });
  },

  togglePresent: function (e) {
    const id = String(e.currentTarget.dataset.id);
    const map = Object.assign({}, this.data.presentMap);
    map[id] = !map[id];
    this.setData({ presentMap: map });
  },

  submitFinish: function () {
    if (this.data.expandedFinished) {
      wx.showToast({ title: '活动已结束或已下架，不能再记到场', icon: 'none' });
      return;
    }
    const self = this;
    const map = this.data.presentMap;
    const records = (this.data.approved || []).filter(function (r) { return map[String(r.id)]; })
      .map(function (r) { return { userId: r.userId, present: true }; });
    if (!records.length) {
      wx.showToast({ title: '请至少标记一位到场的同学', icon: 'none' });
      return;
    }
    this.setData({ busy: true });
    request.post('/activities/' + this.data.expandedId + '/finish', { records: records }).then(function () {
      wx.showToast({ title: '已记下到场', icon: 'success' });
      self.setData({ presentMap: {} });
      self.reloadRecords();
    }).catch(function () {}).then(function () {
      self.setData({ busy: false });
    });
  },

  requestPin: function (e) {
    const id = e.currentTarget.dataset.id;
    request.post('/activities/' + id + '/pin-request', {}).then(function () {
      wx.showToast({ title: '已提交置顶申请', icon: 'success' });
    }).catch(function () {});
  },

  removeActivity: function (e) {
    const self = this;
    const id = e.currentTarget.dataset.id;
    wx.showModal({
      title: '删除活动',
      content: '删除后无法恢复，确定删除吗？',
      confirmColor: '#d93025',
      success: function (res) {
        if (!res.confirm) return;
        request.del('/activities/' + id).then(function () {
          wx.showToast({ title: '已删除', icon: 'success' });
          self.load();
        }).catch(function () {});
      }
    });
  },

  reloadRecords: function () {
    const self = this;
    const id = this.data.expandedId;
    if (!id) return;
    request.get('/activities/' + id + '/enrollments', { pageNum: 1, pageSize: 50 }).then(function (page) {
      const rows = (page && page.list) || [];
      self.setData({
        pending: rows.filter(function (r) { return r.status === 'APPLYING'; }).map(self.decorateRecord),
        approved: rows.filter(function (r) { return r.status === 'APPROVED'; }).map(self.decorateRecord),
        closed: rows.filter(function (r) { return ['APPLYING', 'APPROVED'].indexOf(r.status) < 0; }).map(self.decorateRecord)
      });
    }).catch(function () {});
  },

  goDetail: function (e) {
    wx.navigateTo({ url: '/pages/activity/detail/detail?id=' + e.currentTarget.dataset.id });
  },

  goProfile: function (e) {
    const id = e.currentTarget.dataset.id;
    if (!id) return;
    wx.navigateTo({ url: '/pages/user/profile/profile?id=' + id });
  }
});
