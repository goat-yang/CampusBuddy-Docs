const request = require('../../../api/request.js');
const labels = require('../../../api/labels.js');

Page({
  data: {
    list: [],
    score: 0,
    creditText: '',
    rule: null
  },
  onShow: function () {
    const self = this;
    request.get('/users/me').then(function (me) {
      self.setData({
        score: me.creditScore,
        creditText: labels.CREDIT_LABEL[me.creditLevel] || me.creditLevel || ''
      });
    }).catch(function () {});
    request.get('/users/me/credit/logs', { pageNum: 1, pageSize: 20 }).then(function (page) {
      self.setData({ list: (page && page.list) || [] });
    }).catch(function () {});
    request.get('/credit/rule', {}, { silent: true }).then(function (rule) {
      self.setData({ rule: rule });
    }).catch(function () {});
  },

  appeal: function (e) {
    const self = this;
    const id = e.currentTarget.dataset.id;
    wx.showModal({
      title: '申诉这条扣分',
      content: '说明为什么这条扣分需要复核',
      editable: true,
      placeholderText: '请输入申诉理由',
      success: function (res) {
        if (!res.confirm) return;
        const reason = (res.content || '').trim();
        if (reason.length < 2) {
          wx.showToast({ title: '请填写至少 2 个字的理由', icon: 'none' });
          return;
        }
        request.post('/users/me/credit/appeals', { recordId: Number(id), reason: reason }).then(function () {
          wx.showToast({ title: '已提交申诉', icon: 'success' });
          const list = self.data.list.map(function (log) {
            return Number(log.id) === Number(id) ? Object.assign({}, log, { appealed: true }) : log;
          });
          self.setData({ list: list });
        }).catch(function () {});
      }
    });
  }
});
