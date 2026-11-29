const mock = require('../../../api/mock.js');

Page({
  data: {
    steps: ['类型', '时间地点', '人数', '描述标签', '提交'],
    current: 0,
    typeValues: ['SPORT', 'STUDY', 'MEAL', 'CONTEST', 'FUN', 'TRIP', 'OTHER'],
    typeLabels: ['运动', '自习', '拼饭', '竞赛', '娱乐', '出行', '其他'],
    campusValues: ['BAOSHAN', 'YANCHANG', 'JIADING'],
    campusLabels: ['宝山', '延长', '嘉定'],
    typeIndex: 0,
    campusIndex: 0,
    form: {
      title: '',
      type: 'SPORT',
      description: '',
      campus: 'BAOSHAN',
      place: '',
      placeNote: '',
      startTime: '',
      endTime: '',
      enrollDeadline: '',
      minNum: 3,
      maxNum: 8,
      imageUrls: [],
      tags: [],
      status: 'PENDING'
    },
    tagsText: '',
    submitted: false
  },
  onInput: function (e) {
    const field = e.currentTarget.dataset.field;
    const key = 'form.' + field;
    this.setData({ [key]: e.detail.value });
  },
  onNumber: function (e) {
    const field = e.currentTarget.dataset.field;
    const key = 'form.' + field;
    this.setData({ [key]: Number(e.detail.value) });
  },
  onType: function (e) {
    const index = Number(e.detail.value);
    this.setData({ typeIndex: index, 'form.type': this.data.typeValues[index] });
  },
  onCampus: function (e) {
    const index = Number(e.detail.value);
    this.setData({ campusIndex: index, 'form.campus': this.data.campusValues[index] });
  },
  onTags: function (e) {
    const text = e.detail.value;
    this.setData({
      tagsText: text,
      'form.tags': text.split(/[,，\s]+/).filter(function (item) { return !!item; })
    });
  },
  pickImage: function () {
    wx.showToast({ title: '演示模式：暂不上传图片', icon: 'none' });
  },
  next: function () {
    if (this.data.current < 4) {
      this.setData({ current: this.data.current + 1 });
      return;
    }
    if (!this.data.form.title) {
      wx.showToast({ title: '请填写活动标题', icon: 'none' });
      return;
    }
    this.setData({ submitted: true });
    wx.showToast({ title: '已提交审核（演示）', icon: 'none' });
  },
  prev: function () {
    this.setData({ current: this.data.current - 1 });
  },
  reset: function () {
    wx.showToast({ title: '演示模式：不重置', icon: 'none' });
  }
});
