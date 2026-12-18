Page({
  data: {
    tab: 'disclaimer'
  },
  switchTab: function (e) {
    this.setData({ tab: e.currentTarget.dataset.tab });
  },
  copyContact: function () {
    wx.setClipboardData({
      data: 'campusbuddy@shu.edu.cn',
      success: function () {
        wx.showToast({ title: '邮箱已复制', icon: 'success' });
      }
    });
  }
});
