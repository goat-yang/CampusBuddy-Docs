const request = require('../../../api/request.js');
const labels = require('../../../api/labels.js');

function pad(n) {
  return n < 10 ? '0' + n : '' + n;
}

// 微信小程序 date/time picker 的日期默认值。契约要求 yyyy-MM-dd HH:mm:ss。
function today() {
  const base = typeof request.now === 'function' ? request.now() : Date.now();
  const d = new Date(base);
  return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
}

// picker 给出 date=yyyy-MM-dd、time=HH:mm，拼成契约要求的秒级格式。
function toApiTime(date, time) {
  if (!date || !time) return '';
  return date + ' ' + time + ':00';
}

// 字符串转毫秒，兼容 iOS（把空格与横杠替换掉）。
function toMillis(apiTime) {
  if (!apiTime) return NaN;
  return new Date(apiTime.replace(/-/g, '/')).getTime();
}

Page({
  data: {
    steps: ['类型', '时间地点', '人数', '描述标签', '提交'],
    current: 0,
    todayDate: today(),
    startDate: '',
    startTimeOfDay: '',
    endDate: '',
    endTimeOfDay: '',
    deadlineDate: '',
    deadlineDateValue: '',
    deadlineTimeOfDay: '',
    formErrors: {},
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
      maxNum: 6,
      needConfirm: false,
      allowWaitlist: true,
      imageUrls: [],
      tagIds: [],
      status: 'PENDING'
    },
    // 标签点选项直接用 labels.TAGS，id 与后端种子数据一致（网页端 TAG_LIBRARY 的 id 与后端不符）。
    tagOptions: labels.TAGS.map(function (t) {
      return { id: t.id, name: t.name, selected: false };
    }),
    selectedTagNames: '',
    submitted: false,
    submitting: false,
    uploading: false
  },
  onLoad: function () {
    // 若此前请求已记录服务端时间，进页面时同步日期下限。
    const day = today();
    // date picker 的 value 传空串在部分基础库会导致滚动回弹/无法停留，给合法占位。
    this.setData({ todayDate: day, deadlineDateValue: day });
  },
  onInput: function (e) {
    const field = e.currentTarget.dataset.field;
    const key = 'form.' + field;
    this.setData({ [key]: e.detail.value });
  },
  onStartDate: function (e) {
    const date = e.detail.value;
    const self = this;
    this.setData({
      startDate: date,
      'form.startTime': toApiTime(date, this.data.startTimeOfDay)
    }, function () {
      self.refreshDeadlineError();
    });
  },
  onStartTime: function (e) {
    const time = e.detail.value;
    const self = this;
    this.setData({
      startTimeOfDay: time,
      'form.startTime': toApiTime(this.data.startDate, time)
    }, function () {
      self.refreshDeadlineError();
    });
  },
  // 软校验：不改动用户已选的截止值，只在越界时标红提示，避免滑动时数值被清空/回弹。
  refreshDeadlineError: function () {
    const form = this.data.form;
    const errors = Object.assign({}, this.data.formErrors);
    const start = toMillis(form.startTime);
    const deadline = toMillis(form.enrollDeadline);
    if (form.enrollDeadline && start && deadline && deadline > start) {
      errors.enrollDeadline = '报名截止不能晚于活动开始';
    } else if (form.enrollDeadline) {
      delete errors.enrollDeadline;
    }
    this.setData({ formErrors: errors });
  },
  onEndDate: function (e) {
    const date = e.detail.value;
    this.setData({
      endDate: date,
      'form.endTime': toApiTime(date, this.data.endTimeOfDay)
    });
  },
  onEndTime: function (e) {
    const time = e.detail.value;
    this.setData({
      endTimeOfDay: time,
      'form.endTime': toApiTime(this.data.endDate, time)
    });
  },
  onDeadlineDate: function (e) {
    const date = e.detail.value;
    const self = this;
    this.setData({
      deadlineDate: date,
      deadlineDateValue: date,
      'form.enrollDeadline': toApiTime(date, this.data.deadlineTimeOfDay)
    }, function () {
      self.refreshDeadlineError();
    });
  },
  onDeadlineTime: function (e) {
    const time = e.detail.value;
    const self = this;
    this.setData({
      deadlineTimeOfDay: time,
      'form.enrollDeadline': toApiTime(this.data.deadlineDate, time)
    }, function () {
      self.refreshDeadlineError();
    });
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
  // 与网页端一致：标签点选，最多 5 个；直接存 id，不再用名称反查。
  onToggleTag: function (e) {
    const id = Number(e.currentTarget.dataset.id);
    const self = this;
    const tagIds = this.data.form.tagIds.slice();
    const idx = tagIds.indexOf(id);
    if (idx >= 0) {
      tagIds.splice(idx, 1);
    } else {
      if (tagIds.length >= 5) {
        wx.showToast({ title: '最多选择 5 个标签', icon: 'none' });
        return;
      }
      tagIds.push(id);
    }
    const tagOptions = this.data.tagOptions.map(function (tag) {
      return {
        id: tag.id,
        name: tag.name,
        selected: tagIds.indexOf(tag.id) >= 0
      };
    });
    const selectedTagNames = tagOptions
      .filter(function (tag) { return tag.selected; })
      .map(function (tag) { return tag.name; })
      .join('、');
    self.setData({
      'form.tagIds': tagIds,
      tagOptions: tagOptions,
      selectedTagNames: selectedTagNames,
      'formErrors.tags': ''
    });
  },
  onNeedConfirm: function () {
    this.setData({ 'form.needConfirm': !this.data.form.needConfirm });
  },
  // 通用布尔开关（候补等），供 wxml 的 toggleFlag 调用。
  toggleFlag: function (e) {
    const field = e.currentTarget.dataset.field;
    this.setData({ ['form.' + field]: !this.data.form[field] });
  },
  pickImage: function () {
    if (this.data.uploading) return;
    const remain = 3 - this.data.form.imageUrls.length;
    if (remain <= 0) return;
    const self = this;
    wx.chooseMedia({
      count: remain,
      mediaType: ['image'],
      sourceType: ['album', 'camera'],
      success: function (res) {
        const files = (res.tempFiles || []).filter(function (f) {
          return f.fileType !== 'video';
        });
        if (!files.length) return;
        let invalid = false;
        files.forEach(function (f) {
          if (f.size > 2 * 1024 * 1024) invalid = true;
        });
        if (invalid) {
          wx.showToast({ title: '图片不能超过 2MB', icon: 'none' });
          return;
        }
        self.setData({ uploading: true });
        const urls = [];
        let failed = false;
        const done = function () {
          self.setData({ uploading: false });
          if (urls.length) {
            self.setData({ 'form.imageUrls': self.data.form.imageUrls.concat(urls) });
          }
          if (!failed && urls.length) wx.showToast({ title: '上传成功', icon: 'success' });
        };
        let pending = files.length;
        files.forEach(function (f) {
          request.upload('/files/image', f.tempFilePath, { silent: true }).then(function (data) {
            if (data && data.url) urls.push(data.url);
            else failed = true;
          }).catch(function () {
            failed = true;
          }).then(function () {
            pending -= 1;
            if (pending === 0) done();
          });
        });
      }
    });
  },
  removeImage: function (e) {
    const index = Number(e.currentTarget.dataset.index);
    const urls = this.data.form.imageUrls.slice();
    if (index >= 0 && index < urls.length) {
      urls.splice(index, 1);
      this.setData({ 'form.imageUrls': urls });
    }
  },
  // 逐步校验：只检查输入格式与必填，字段规则和后端 ActivityService.create 一致。
  // 业务判定（能否发布、信用、敏感词、推荐）由服务端决定，这里不预判。
  validateStep: function (step) {
    const form = this.data.form;
    const errors = {};
    if (step === 0) {
      const title = (form.title || '').trim();
      if (title.length < 2 || title.length > 40) errors.title = '标题需要 2–40 个字';
    } else if (step === 1) {
      const place = (form.place || '').trim();
      if (!place) errors.place = '请填写具体地点';
      else if (place.length > 40) errors.place = '地点最多 40 个字';
      if ((form.placeNote || '').length > 80) errors.placeNote = '集合说明最多 80 个字';
      const start = toMillis(form.startTime);
      const end = toMillis(form.endTime);
      const deadline = toMillis(form.enrollDeadline);
      if (!form.startTime) errors.startTime = '请选择开始时间';
      if (!form.endTime) errors.endTime = '请选择结束时间';
      if (!form.enrollDeadline) errors.enrollDeadline = '请选择报名截止时间';
      if (start && end && end <= start) errors.endTime = '结束时间需晚于开始时间';
      const nowMs = typeof request.now === 'function' ? request.now() : Date.now();
      if (start && start < nowMs + 30 * 60000) errors.startTime = '开始时间至少要在 30 分钟以后';
      if (start && deadline && deadline > start) errors.enrollDeadline = '报名截止不能晚于活动开始';
    } else if (step === 2) {
      const min = Number(form.minNum);
      const max = Number(form.maxNum);
      if (!(max >= 2 && max <= 20)) errors.maxNum = '人数上限需在 2–20 之间';
      if (!(min >= 2)) errors.minNum = '人数下限不能小于 2';
      else if (min > max) errors.minNum = '人数下限不能大于上限';
    } else if (step === 3) {
      const description = (form.description || '').trim();
      if (!description) errors.description = '请填写活动说明';
      else if (description.length > 2000) errors.description = '活动说明最多 2000 字';
      const tagIds = form.tagIds || [];
      if (!tagIds.length || tagIds.length > 5) errors.tags = '请选择 1–5 个标签';
    }
    this.setData({ formErrors: errors });
    return Object.keys(errors).length === 0;
  },
  next: function () {
    if (!this.validateStep(this.data.current)) {
      wx.showToast({ title: '请先改完本页标红的问题', icon: 'none' });
      return;
    }
    if (this.data.current < 4) {
      this.setData({ current: this.data.current + 1 });
      return;
    }
    this.submit();
  },
  submit: function () {
    if (this.data.submitting || this.data.submitted) return;
    const form = this.data.form;
    // 提交前把每一步都过一遍，防止跳步后留空。
    for (let step = 0; step < 4; step++) {
      if (!this.validateStep(step)) {
        this.setData({ current: step });
        wx.showToast({ title: '请先改完标红的问题', icon: 'none' });
        return;
      }
    }
    const body = {
      title: form.title.trim(),
      type: form.type,
      tagIds: form.tagIds,
      description: form.description.trim(),
      campus: form.campus,
      place: form.place.trim(),
      placeNote: form.placeNote ? form.placeNote.trim() : null,
      startTime: form.startTime,
      endTime: form.endTime,
      enrollDeadline: form.enrollDeadline,
      minNum: Number(form.minNum),
      maxNum: Number(form.maxNum),
      needConfirm: !!form.needConfirm,
      allowWaitlist: form.allowWaitlist !== false,
      imageUrls: form.imageUrls || [],
      status: 'PENDING'
    };
    const self = this;
    // 静默请求：42900（每日发布上限）不是普通报错，下面用模态框说明原因与恢复时间。
    this.setData({ submitting: true });
    request.post('/activities', body, { silent: true }).then(function () {
      self.setData({ submitted: true, submitting: false });
      wx.showToast({ title: '已提交审核', icon: 'success' });
    }).catch(function (err) {
      self.setData({ submitting: false });
      if (err && err.code === 42900) {
        wx.showModal({
          title: '今日发布次数已用完',
          content: '每个账号每天最多发布 3 条活动，明天 0 点会自动恢复。你可以明天再发布，或换一个账号发布。已填写的内容会保留。',
          showCancel: false,
          confirmText: '知道了'
        });
      } else {
        wx.showToast({
          title: (err && err.message) || '提交失败，请稍后重试',
          icon: 'none'
        });
      }
    });
  },
  prev: function () {
    this.setData({ current: this.data.current - 1 });
  },
  reset: function () {
    wx.navigateBack({ delta: 1 });
  }
});
