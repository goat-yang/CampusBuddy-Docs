const request = require('../../../api/request.js');
const labels = require('../../../api/labels.js');
const config = require('../../../config.js');

// 后端只接受 jpg/png，且 wx.chooseMedia 在 iOS 拍照时可能给出 heic 等临时文件。
// 无扩展名的微信临时路径（wxfile://tmp_xxx）放行，交给后端做最终校验。
function imageExtension(filePath) {
  const clean = String(filePath || '').split('?')[0];
  const match = clean.match(/\.([a-zA-Z0-9]+)$/);
  return match ? match[1].toLowerCase() : '';
}

// 表单初始值：提交完成后重置复用，避免表单字段在多处重复定义而遗漏。
function createForm() {
  return {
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
  };
}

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

// 与网页端一致：预设标签只展示当前活动类型对应的（labels.TAGS 的 category 与后端一致）。
function makeTagOptions(type, selectedIds) {
  const selected = selectedIds || [];
  return labels.TAGS
    .filter(function (t) { return t.category === type; })
    .map(function (t) {
      return { id: t.id, name: t.name, selected: selected.indexOf(t.id) >= 0 };
    });
}

function namesOf(options) {
  return options
    .filter(function (tag) { return tag.selected; })
    .map(function (tag) { return tag.name; })
    .join('、');
}

// 自定义标签按名称查是否已存在（预设表或已加的自定义标签），对齐网页端 addCustomTag。
function findKnownTag(name, extraTags) {
  return labels.TAGS.find(function (t) { return t.name === name; }) ||
    extraTags.find(function (t) { return t.name === name; }) || null;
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
    form: createForm(),
    // 标签按活动类型联动，仅展示当前类型（默认 SPORT）对应的标签；id 与后端种子数据一致。
    tagOptions: makeTagOptions('SPORT'),
    // 自定义标签：网页端 POST /tags 解析（重名复用、新名建 OTHER 类），不属于任何预设类型，切换类型时保留。
    extraTags: [],
    customName: '',
    addingTag: false,
    selectedTagNames: '',
    submitted: false,
    submitting: false,
    uploading: false,
    // 后端返回的是相对路径 /files/xxx.jpg，展示用拼好域名的完整 URL；提交仍用 form.imageUrls 的相对路径。
    imageDisplayUrls: []
  },
  onLoad: function () {
    // 若此前请求已记录服务端时间，进页面时同步日期下限。
    const day = today();
    // date picker 的 value 传空串在部分基础库会导致滚动回弹/无法停留，给合法占位。
    this.setData({ todayDate: day, deadlineDateValue: day });
  },
  onShow: function () {
    // 提交成功后若用户没点「完成」而是直接切 tab 离开，再次进入时也要开新表单。
    if (this.data.submitted) this.resetForm();
  },
  // 发布页是 tabBar 页面，切换 tab 不会销毁实例，需显式清空所有草稿状态。
  resetForm: function () {
    const day = today();
    this.setData({
      current: 0,
      todayDate: day,
      startDate: '',
      startTimeOfDay: '',
      endDate: '',
      endTimeOfDay: '',
      deadlineDate: '',
      deadlineDateValue: day,
      deadlineTimeOfDay: '',
      formErrors: {},
      typeIndex: 0,
      campusIndex: 0,
      form: createForm(),
      tagOptions: makeTagOptions('SPORT'),
      extraTags: [],
      customName: '',
      addingTag: false,
      selectedTagNames: '',
      submitted: false,
      submitting: false,
      uploading: false,
      imageDisplayUrls: []
    });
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
    const type = this.data.typeValues[index];
    // 与网页端 selectType 一致：切换类型后，预设标签只保留属于新类型的，
    // 自定义标签（extraTags，归属 OTHER）无论何时都保留，避免误清用户自建标签。
    const allowedIds = labels.TAGS
      .filter(function (t) { return t.category === type; })
      .map(function (t) { return t.id; });
    const extraIds = this.data.extraTags.map(function (t) { return t.id; });
    const keptTagIds = this.data.form.tagIds.filter(function (id) {
      return allowedIds.indexOf(id) >= 0 || extraIds.indexOf(id) >= 0;
    });
    const options = makeTagOptions(type, keptTagIds);
    const extra = this.data.extraTags.map(function (t) {
      return { id: t.id, name: t.name, selected: keptTagIds.indexOf(t.id) >= 0 };
    });
    this.setData({
      typeIndex: index,
      'form.type': type,
      'form.tagIds': keptTagIds,
      tagOptions: options,
      extraTags: extra,
      selectedTagNames: namesOf(options.concat(extra)),
      'formErrors.tags': ''
    });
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
    const extraTags = self.data.extraTags.map(function (tag) {
      return {
        id: tag.id,
        name: tag.name,
        selected: tagIds.indexOf(tag.id) >= 0
      };
    });
    self.setData({
      'form.tagIds': tagIds,
      tagOptions: tagOptions,
      extraTags: extraTags,
      selectedTagNames: namesOf(tagOptions.concat(extraTags)),
      'formErrors.tags': ''
    });
  },
  onCustomName: function (e) {
    this.setData({ customName: e.detail.value, 'formErrors.tags': '' });
  },
  // 与网页端 addCustomTag 一致：重名直接选中（跨类型则提示切换），新名字走 POST /tags 解析。
  addCustomTag: function () {
    const self = this;
    if (this.data.addingTag) return;
    const name = (this.data.customName || '').trim();
    if (!name) return;
    const type = this.data.form.type;
    const known = findKnownTag(name, this.data.extraTags);
    if (known) {
      // 预设标签若属于别的类型，提示先切换类型（自定义标签无 category，不会进这里）。
      if (known.category && known.category !== type) {
        const idx = this.data.typeValues.indexOf(known.category);
        const catLabel = idx >= 0 ? this.data.typeLabels[idx] : '其他';
        this.setData({ 'formErrors.tags': '「' + name + '」属于' + catLabel + '，请先切换活动类型' });
        return;
      }
      const tagIds = this.data.form.tagIds.slice();
      if (tagIds.indexOf(known.id) < 0) {
        if (tagIds.length >= 5) {
          this.setData({ 'formErrors.tags': '最多选择 5 个标签' });
          return;
        }
        tagIds.push(known.id);
      }
      const options = this.data.tagOptions.map(function (t) {
        return { id: t.id, name: t.name, selected: tagIds.indexOf(t.id) >= 0 };
      });
      const extra = this.data.extraTags.map(function (t) {
        return { id: t.id, name: t.name, selected: tagIds.indexOf(t.id) >= 0 };
      });
      this.setData({
        'form.tagIds': tagIds,
        tagOptions: options,
        extraTags: extra,
        selectedTagNames: namesOf(options.concat(extra)),
        customName: '',
        'formErrors.tags': ''
      });
      return;
    }
    // 2–8 个汉字、字母或数字，与后端 TagService 正则一致。
    if (!/^[\u4e00-\u9fffA-Za-z0-9]{2,8}$/.test(name)) {
      this.setData({ 'formErrors.tags': '自定义标签需要 2 到 8 个汉字、字母或数字' });
      return;
    }
    if (this.data.form.tagIds.length >= 5) {
      this.setData({ 'formErrors.tags': '最多选择 5 个标签' });
      return;
    }
    this.setData({ addingTag: true });
    request.post('/tags', { name: name }, { silent: true }).then(function (data) {
      const extra = self.data.extraTags.slice();
      if (data && data.id && !extra.some(function (t) { return t.id === data.id; }) &&
          !labels.TAGS.some(function (t) { return t.id === data.id; })) {
        extra.push({ id: data.id, name: data.name, selected: false });
      }
      const tagIds = self.data.form.tagIds.slice();
      if (data && data.id && tagIds.indexOf(data.id) < 0) tagIds.push(data.id);
      const options = self.data.tagOptions.map(function (t) {
        return { id: t.id, name: t.name, selected: tagIds.indexOf(t.id) >= 0 };
      });
      const extraView = extra.map(function (t) {
        return { id: t.id, name: t.name, selected: tagIds.indexOf(t.id) >= 0 };
      });
      self.setData({
        'form.tagIds': tagIds,
        tagOptions: options,
        extraTags: extraView,
        selectedTagNames: namesOf(options.concat(extraView)),
        customName: '',
        addingTag: false,
        'formErrors.tags': ''
      });
    }).catch(function (err) {
      self.setData({
        addingTag: false,
        'formErrors.tags': (err && err.message) || '自定义标签添加失败'
      });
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
        // 与后端 ImageStorage / 网页端一致：只接受 jpg/png，最大 8MB。
        const allowed = ['jpg', 'jpeg', 'png'];
        let badType = false;
        let tooLarge = false;
        files.forEach(function (f) {
          const ext = imageExtension(f.tempFilePath);
          if (ext && allowed.indexOf(ext) < 0) badType = true;
          if (f.size > 8 * 1024 * 1024) tooLarge = true;
        });
        if (badType) {
          wx.showToast({ title: '仅支持 JPG 或 PNG 格式', icon: 'none' });
          return;
        }
        if (tooLarge) {
          wx.showToast({ title: '图片不能超过 8MB', icon: 'none' });
          return;
        }
        self.setData({ uploading: true });
        // 按选择顺序归位，避免并发上传返回先后打乱封面顺序（第一张是封面）。
        const results = new Array(files.length);
        let failed = false;
        let firstError = '';
        let pending = files.length;
        // 把后端返回的具体原因透传出来，避免只显示笼统的"上传失败"看不到症结。
        const errorMessage = function (err) {
          if (!err) return '';
          const detail = err.message || err.errMsg || '';
          // 网络/域名/证书类错误虽然 code 是 50000，但真实 errMsg 才是症结，优先展示。
          if (detail && /network error|domain|ssl|hand shake|certificate|timeout|fail|域名|证书|超时/i.test(detail)) {
            return err.statusCode ? 'HTTP ' + err.statusCode + '：' + detail : detail;
          }
          if (err.statusCode && detail) return 'HTTP ' + err.statusCode + '：' + detail;
          if (err.statusCode) return 'HTTP ' + err.statusCode;
          if (request.CODE_MESSAGE[err.code]) return request.CODE_MESSAGE[err.code];
          return detail || (err.code ? '错误码 ' + err.code : '');
        };
        const done = function () {
          const urls = results.filter(function (u) { return !!u; });
          self.setData({ uploading: false });
          if (urls.length) {
            const next = self.data.form.imageUrls.concat(urls);
            self.setData({
              'form.imageUrls': next,
              imageDisplayUrls: next.map(config.imageUrl)
            });
          }
          if (failed) {
            wx.showModal({
              title: '图片上传失败',
              content: (firstError || '服务器未返回图片地址，请重试。') + '\n\n请确认已登录、图片为 jpg/png 且不超过 8MB；真机需配置 uploadFile 合法域名或打开调试。',
              showCancel: false,
              confirmText: '知道了'
            });
          } else if (urls.length) {
            wx.showToast({ title: '上传成功', icon: 'success' });
          }
        };
        files.forEach(function (f, index) {
          request.upload('/files/image', f.tempFilePath, { silent: true }).then(function (data) {
            if (data && data.url) results[index] = data.url;
            else { failed = true; if (!firstError) firstError = '服务器未返回图片地址'; }
          }).catch(function (err) {
            failed = true;
            if (!firstError) firstError = errorMessage(err) || '网络异常，请检查域名或调试设置';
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
      this.setData({
        'form.imageUrls': urls,
        imageDisplayUrls: urls.map(config.imageUrl)
      });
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
    // 发布页是 tabBar 根页面，没有返回栈，navigateBack 会静默失败；用 switchTab 回首页。
    // 先清空表单，否则 tabBar 页面实例不销毁，再次进入会残留上次发布记录。
    this.resetForm();
    wx.switchTab({ url: '/pages/index/index' });
  }
});
