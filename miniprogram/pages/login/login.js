const request = require('../../api/request.js');

function saveSession(data) {
  wx.setStorageSync('accessToken', data.accessToken);
  if (data.refreshToken) wx.setStorageSync('refreshToken', data.refreshToken);
  const app = getApp();
  if (app && app.globalData) app.globalData.token = data.accessToken;
  wx.showToast({ title: '登录成功', icon: 'success' });
  wx.switchTab({ url: '/pages/index/index' });
}

Page({
  data: {
    mode: 'CAMPUS_PASSWORD',
    campusId: '',
    password: '',
    email: '',
    otp: '',
    sent: false,
    sending: false,
    loading: false
  },
  usePassword: function () {
    this.setData({ mode: 'CAMPUS_PASSWORD' });
  },
  useOtp: function () {
    this.setData({ mode: 'CAMPUS_OTP' });
  },
  onInput: function (e) {
    const field = e.currentTarget.dataset.field;
    this.setData({ [field]: e.detail.value });
  },
  sendOtp: function () {
    if (this.data.sending) return;
    if (!/^[A-Za-z0-9]{5,20}$/.test(this.data.campusId || '')) {
      wx.showToast({ title: '请先填写学号或工号', icon: 'none' });
      return;
    }
    if (!this.data.email) {
      wx.showToast({ title: '请填写学校邮箱', icon: 'none' });
      return;
    }
    const self = this;
    this.setData({ sending: true });
    request.post('/auth/otp/send', {
      channel: 'EMAIL',
      campusId: this.data.campusId.trim(),
      email: this.data.email.trim()
    }).then(function () {
      self.setData({ sent: true, sending: false });
      wx.showToast({ title: '验证码已发送到邮箱', icon: 'none' });
    }).catch(function () {
      self.setData({ sending: false });
    });
  },
  login: function () {
    if (this.data.loading) return;
    const campusId = (this.data.campusId || '').trim();
    if (!campusId) {
      wx.showToast({ title: '请填写学号或工号', icon: 'none' });
      return;
    }
    let payload;
    if (this.data.mode === 'CAMPUS_PASSWORD') {
      if (!this.data.password) {
        wx.showToast({ title: '请填写本平台密码', icon: 'none' });
        return;
      }
      payload = { mode: 'CAMPUS_PASSWORD', campusId: campusId, password: this.data.password };
    } else {
      if (!this.data.email || !/^\d{6}$/.test(this.data.otp || '')) {
        wx.showToast({ title: '请填写学校邮箱和 6 位验证码', icon: 'none' });
        return;
      }
      payload = {
        mode: 'CAMPUS_OTP',
        campusId: campusId,
        email: this.data.email.trim(),
        otp: this.data.otp
      };
      if (this.data.password) payload.password = this.data.password;
    }
    const self = this;
    this.setData({ loading: true });
    request.request({ url: '/auth/login', method: 'POST', data: payload, auth: false }).then(function (data) {
      self.setData({ loading: false });
      saveSession(data);
    }).catch(function () {
      self.setData({ loading: false });
    });
  },
  wechatLogin: function () {
    if (this.data.loading) return;
    const self = this;
    this.setData({ loading: true });
    wx.login({
      success: function (res) {
        if (!res.code) {
          self.setData({ loading: false });
          wx.showToast({ title: '没有拿到微信登录码', icon: 'none' });
          return;
        }
        request.request({
          url: '/auth/login',
          method: 'POST',
          data: { mode: 'WECHAT', code: res.code },
          auth: false
        }).then(function (data) {
          self.setData({ loading: false });
          saveSession(data);
        }).catch(function () {
          self.setData({ loading: false });
        });
      },
      fail: function () {
        self.setData({ loading: false });
        wx.showToast({ title: '微信登录不可用', icon: 'none' });
      }
    });
  }
});
