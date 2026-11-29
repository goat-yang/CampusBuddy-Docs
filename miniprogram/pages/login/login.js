Page({
  data: {
    mode: 'CAMPUS_PASSWORD',
    campusId: '',
    password: '',
    email: '',
    otp: '',
    sent: false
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
    if (!this.data.email) {
      wx.showToast({ title: '请填写学校邮箱', icon: 'none' });
      return;
    }
    this.setData({ sent: true });
    wx.showToast({ title: '验证码已发送（演示）', icon: 'none' });
  },
  login: function () {
    if (!this.data.campusId) {
      wx.showToast({ title: '请填写学号或工号', icon: 'none' });
      return;
    }
    wx.setStorageSync('accessToken', 'demo-token');
    wx.showToast({ title: '登录成功（演示）', icon: 'none' });
    wx.switchTab({ url: '/pages/index/index' });
  },
  wechatLogin: function () {
    wx.showToast({ title: '微信预览登录：仅可浏览', icon: 'none' });
  }
});
