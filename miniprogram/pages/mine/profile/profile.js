const request = require('../../../api/request.js');
const labels = require('../../../api/labels.js');

const CAMPUS_KEYS = ['BAOSHAN', 'YANCHANG', 'JIADING', 'OTHER'];

Page({
  data: {
    form: {
      nickname: '', avatar: null, college: '', grade: '', major: '', campus: 'BAOSHAN', bio: ''
    },
    campusKeys: CAMPUS_KEYS,
    campusOptions: CAMPUS_KEYS.map(function (k) { return labels.CAMPUS_LABEL[k] || '其他'; }),
    campusIndex: 0,
    masked: { campusIdMasked: '', emailMasked: '' },
    submitting: false
  },
  onShow: function () {
    const self = this;
    request.get('/users/me').then(function (me) {
      const campus = me.campus || 'BAOSHAN';
      self.setData({
        form: {
          nickname: me.nickname || '',
          avatar: me.avatar || null,
          college: me.college || '',
          grade: me.grade || '',
          major: me.major || '',
          campus: CAMPUS_KEYS.indexOf(campus) >= 0 ? campus : 'BAOSHAN',
          bio: me.bio || ''
        },
        campusIndex: CAMPUS_KEYS.indexOf(campus) >= 0 ? CAMPUS_KEYS.indexOf(campus) : 0,
        masked: {
          campusIdMasked: me.campusIdMasked || '',
          emailMasked: me.emailMasked || ''
        }
      });
    }).catch(function () {});
  },

  onField: function (e) {
    const key = e.currentTarget.dataset.key;
    const form = Object.assign({}, this.data.form);
    form[key] = e.detail.value;
    this.setData({ form: form });
  },
  onCampus: function (e) {
    const idx = Number(e.detail.value);
    const form = Object.assign({}, this.data.form);
    form.campus = CAMPUS_KEYS[idx];
    this.setData({ campusIndex: idx, form: form });
  },

  save: function () {
    const self = this;
    const form = this.data.form;
    if (!form.nickname || !form.nickname.trim()) {
      wx.showToast({ title: '请填写昵称', icon: 'none' });
      return;
    }
    if (form.nickname.trim().length > 20) {
      wx.showToast({ title: '昵称最多 20 字', icon: 'none' });
      return;
    }
    this.setData({ submitting: true });
    request.put('/users/me', {
      nickname: form.nickname.trim(),
      avatar: form.avatar || null,
      college: form.college.trim() || null,
      grade: form.grade.trim() || null,
      major: form.major.trim() || null,
      campus: form.campus,
      bio: form.bio.trim() || null
    }).then(function () {
      wx.showToast({ title: '已保存', icon: 'success' });
      setTimeout(function () { wx.navigateBack(); }, 600);
    }).catch(function () {}).then(function () {
      self.setData({ submitting: false });
    });
  }
});
