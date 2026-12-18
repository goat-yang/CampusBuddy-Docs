const request = require('../../../api/request.js');
const labels = require('../../../api/labels.js');
const config = require('../../../config.js');

Page({
  data: {
    steps: ['类型', '时间地点', '人数', '描述标签', '提交'],
    current: 0,
    typeValues: ['SPORT', 'STUDY', 'MEAL', 'CONTEST', 'FUN', 'TRIP', 'LECTURE', 'CLUB', 'GAME', 'MUSIC', 'VOLUNTEER', 'OTHER'],
    typeLabels: ['运动', '自习', '拼饭', '竞赛', '娱乐', '出行', '讲座', '社团', '游戏', '音乐', '志愿', '其他'],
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
      needConfirm: false,
      allowWaitlist: true,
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
  toggleFlag: function (e) {
    const field = e.currentTarget.dataset.field;
    this.setData({ ['form.' + field]: !this.data.form[field] });
  },
  pickImage: function () {
    const current = this.data.form.imageUrls || [];
    const left = 3 - current.length;
    if (left <= 0) {
      wx.showToast({ title: '最多 3 张图片', icon: 'none' });
      return;
    }
    const self = this;
    wx.chooseMedia({
      count: left,
      mediaType: ['image'],
      sizeType: ['compressed'],
      success: function (res) {
        (res.tempFiles || []).forEach(function (file) {
          if (file.size > 8 * 1024 * 1024) {
            wx.showToast({ title: '图片不能超过 8MB', icon: 'none' });
            return;
          }
          wx.uploadFile({
            url: config.BASE_URL + '/files/image',
            filePath: file.tempFilePath,
            name: 'file',
            header: {
              Authorization: 'Bearer ' + (wx.getStorageSync('accessToken') || ''),
              'Idempotency-Key': request.uuid()
            },
            success: function (up) {
              let body = {};
              try {
                body = JSON.parse(up.data || '{}');
              } catch (err) {
                body = {};
              }
              if (up.statusCode === 200 && body.code === 0 && body.data && body.data.url) {
                const urls = (self.data.form.imageUrls || []).concat([body.data.url]).slice(0, 3);
                self.setData({ 'form.imageUrls': urls });
                return;
              }
              wx.showToast({ title: (body && body.message) || '图片上传失败', icon: 'none' });
            },
            fail: function () {
              wx.showToast({ title: '图片上传失败', icon: 'none' });
            }
          });
        });
      }
    });
  },
  next: function () {
    if (this.data.current < 4) {
      this.setData({ current: this.data.current + 1 });
      return;
    }
    this.submit();
  },
  submit: function () {
    const form = this.data.form;
    if (!form.title || !form.description || !form.place || !form.startTime || !form.endTime || !form.enrollDeadline) {
      wx.showToast({ title: '请把标题、说明、地点和时间填完整', icon: 'none' });
      return;
    }
    const tags = labels.tagIdsFromNames(form.tags);
    if (tags.unknown.length) {
      wx.showToast({ title: '不认识的标签：' + tags.unknown[0], icon: 'none' });
      return;
    }
    if (!tags.ids.length) {
      wx.showToast({ title: '请至少填一个标签，如跑步', icon: 'none' });
      return;
    }
    const body = {
      title: form.title,
      type: form.type,
      tagIds: tags.ids,
      description: form.description,
      campus: form.campus,
      place: form.place,
      startTime: form.startTime,
      endTime: form.endTime,
      enrollDeadline: form.enrollDeadline,
      minNum: Number(form.minNum) || 2,
      maxNum: Number(form.maxNum) || 8,
      imageUrls: form.imageUrls || [],
      needConfirm: !!form.needConfirm,
      allowWaitlist: form.allowWaitlist !== false,
      status: 'PENDING'
    };
    if (form.placeNote) body.placeNote = form.placeNote;
    const self = this;
    request.post('/activities', body).then(function () {
      self.setData({ submitted: true });
      wx.showToast({ title: '已提交审核', icon: 'success' });
    }).catch(function () {});
  },
  prev: function () {
    this.setData({ current: this.data.current - 1 });
  },
  reset: function () {
    wx.navigateBack({ delta: 1 });
  }
});
