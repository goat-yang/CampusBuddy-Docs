App({
  globalData: {
    token: '',
    demoMode: true
  },
  onLaunch() {
    const token = wx.getStorageSync('accessToken');
    if (token) this.globalData.token = token;
  }
});
