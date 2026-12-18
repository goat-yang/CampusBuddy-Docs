App({
  globalData: {
    token: '',
    demoMode: false
  },
  onLaunch() {
    const token = wx.getStorageSync('accessToken');
    if (token) this.globalData.token = token;
  }
});
