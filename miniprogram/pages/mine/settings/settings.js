const request = require('../../../api/request.js');
const config = require('../../../config.js');

const STORE_KEY = 'subscribedTemplateIds';

Page({
  data: {
    tmplInput: '',
    savedIds: [],
    granted: {},
    saving: false
  },
  onLoad: function () {
    const saved = wx.getStorageSync(STORE_KEY) || [];
    const configured = (config.SUBSCRIBE_TMPL_IDS || []).slice();
    const merged = saved.length ? saved : configured;
    this.setData({ savedIds: merged, tmplInput: merged.join(',') });
    this.refreshGrantState();
  },
  // 用微信真实授权状态回填每个模板的开关，不伪造任何数据。
  refreshGrantState: function () {
    const ids = this.data.savedIds.slice();
    if (!ids.length || typeof wx.getSetting !== 'function') return;
    const self = this;
    wx.getSetting({
      withSubscriptions: true,
      success: function (res) {
        const items = (res && res.subscriptionsSetting && res.subscriptionsSetting.itemSettings) || {};
        const granted = {};
        ids.forEach(function (id) {
          granted[id] = items[id] === 'accept';
        });
        self.setData({ granted: granted });
      }
    });
  },
  onInput: function (e) {
    this.setData({ tmplInput: e.detail.value });
  },
  parseIds: function () {
    return this.data.tmplInput
      .split(/[,，\s]+/)
      .map(function (s) { return s.trim(); })
      .filter(function (s) { return !!s; });
  },
  subscribe: function () {
    const ids = this.parseIds();
    if (!ids.length) {
      wx.showToast({ title: '请填写订阅消息模板 ID', icon: 'none' });
      return;
    }
    if (typeof wx.requestSubscribeMessage !== 'function') {
      wx.showToast({ title: '当前微信版本不支持订阅消息', icon: 'none' });
      return;
    }
    const self = this;
    this.setData({ saving: true });
    wx.requestSubscribeMessage({
      tmplIds: ids,
      success: function (res) {
        const accepted = ids.filter(function (id) { return res[id] === 'accept'; });
        if (!accepted.length) {
          self.setData({ saving: false });
          wx.showToast({ title: '未获得订阅授权', icon: 'none' });
          return;
        }
        // 契约 SubscribeRequest：{ templateIds: string[] }，写操作带 Idempotency-Key。
        request.post('/notifications/subscribe', { templateIds: accepted }).then(function () {
          wx.setStorageSync(STORE_KEY, accepted);
          self.setData({ savedIds: accepted, saving: false });
          self.refreshGrantState();
          wx.showToast({ title: '订阅已开启', icon: 'success' });
        }).catch(function () {
          self.setData({ saving: false });
        });
      },
      fail: function () {
        self.setData({ saving: false });
        wx.showToast({ title: '订阅授权失败，请检查模板 ID', icon: 'none' });
      }
    });
  }
});
