const request = require('../../../api/request.js');

// 与后端 purgeExpiredDeletions 的 15 天冷静期保持一致
const COOLING_DAYS = 15;
const DAY_MS = 24 * 60 * 60 * 1000;

// 后端返回 "yyyy-MM-dd HH:mm:ss"，iOS 不认 '-' 格式，转成 '/' 再解析。
function parseTime(text) {
  if (!text || typeof text !== 'string') return 0;
  const ms = Date.parse(text.replace(/-/g, '/'));
  return isNaN(ms) ? 0 : ms;
}

function formatDate(ms) {
  const d = new Date(ms);
  const pad = function (n) { return n < 10 ? '0' + n : '' + n; };
  return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
}

Page({
  data: {
    tab: 'disclaimer',
    coolingDays: COOLING_DAYS,
    loading: true,
    deleting: false,
    deleteRequestTime: '',
    purgeDate: '',
    remainDays: 0,
    submitting: false
  },

  onShow: function () {
    this.refreshDeletionState();
  },

  // 从服务端 /users/me 读取注销申请状态，作为按钮展示依据。
  refreshDeletionState: function () {
    const self = this;
    return request.get('/users/me', {}, { silent: true }).then(function (me) {
      const reqTime = me.deleteRequestTime || '';
      const reqMs = parseTime(reqTime);
      let purgeDate = '';
      let remainDays = 0;
      if (reqMs) {
        const endMs = reqMs + COOLING_DAYS * DAY_MS;
        purgeDate = formatDate(endMs);
        remainDays = Math.max(0, Math.ceil((endMs - request.now()) / DAY_MS));
      }
      self.setData({
        loading: false,
        deleting: !!reqTime,
        deleteRequestTime: reqTime,
        purgeDate: purgeDate,
        remainDays: remainDays
      });
    }).catch(function () {
      self.setData({ loading: false });
    });
  },

  switchTab: function (e) {
    this.setData({ tab: e.currentTarget.dataset.tab });
  },

  // 申请注销：后端记录申请时间，进入 15 天冷静期。
  applyDeletion: function () {
    if (this.data.submitting) return;
    const self = this;
    wx.showModal({
      title: '确认注销账号',
      content: '申请后有 ' + COOLING_DAYS + ' 天冷静期，期间账号仍可正常使用、可随时撤销；期满后账号信息将被清除且无法恢复。确定申请注销吗？',
      confirmText: '确认申请',
      confirmColor: '#e54847',
      success: function (res) {
        if (!res.confirm) return;
        self.setData({ submitting: true });
        request.post('/users/me/deletion', {}, { silent: true }).then(function () {
          wx.showToast({ title: '已提交注销申请', icon: 'success' });
          return self.refreshDeletionState();
        }).catch(function (err) {
          if (err && err.code) {
            wx.showToast({ title: err.message || '申请失败，请重试', icon: 'none' });
          }
        }).then(function () {
          self.setData({ submitting: false });
        });
      }
    });
  },

  // 撤销注销：冷静期内可反悔，账号恢复正常。
  cancelDeletion: function () {
    if (this.data.submitting) return;
    const self = this;
    wx.showModal({
      title: '撤销注销申请',
      content: '撤销后账号保持正常，不会注销。确定撤销吗？',
      confirmText: '撤销申请',
      success: function (res) {
        if (!res.confirm) return;
        self.setData({ submitting: true });
        request.del('/users/me/deletion', {}, { silent: true }).then(function () {
          wx.showToast({ title: '已撤销注销申请', icon: 'success' });
          return self.refreshDeletionState();
        }).catch(function (err) {
          if (err && err.code) {
            wx.showToast({ title: err.message || '撤销失败，请重试', icon: 'none' });
          }
        }).then(function () {
          self.setData({ submitting: false });
        });
      }
    });
  }
});
