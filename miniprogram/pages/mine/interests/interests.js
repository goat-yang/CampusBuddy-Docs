const request = require('../../../api/request.js');
const labels = require('../../../api/labels.js');

const MIN = 3;
const MAX = 10;

Page({
  data: {
    tags: [],
    selectedIds: [],
    countText: '',
    canSubmit: false
  },
  onLoad: function () {
    this.selected = [];
    const self = this;
    request.get('/users/me/interests').then(function (data) {
      self.selected = ((data && data.tagIds) || []).slice();
      self.refresh();
    }).catch(function () {
      self.refresh();
    });
  },
  refresh: function () {
    const self = this;
    const tags = labels.TAGS.map(function (t) {
      return {
        id: t.id,
        name: t.name,
        category: t.category,
        cls: self.selected.indexOf(t.id) >= 0 ? 'tag tag-on' : 'tag'
      };
    });
    const n = this.selected.length;
    this.setData({
      tags: tags,
      selectedIds: this.selected.slice(),
      countText: '已选 ' + n + ' 个（需 ' + MIN + '–' + MAX + ' 个）',
      canSubmit: n >= MIN && n <= MAX
    });
  },
  onToggle: function (e) {
    const id = Number(e.currentTarget.dataset.id);
    const idx = this.selected.indexOf(id);
    if (idx >= 0) {
      this.selected.splice(idx, 1);
    } else if (this.selected.length < MAX) {
      this.selected.push(id);
    } else {
      wx.showToast({ title: '最多选 ' + MAX + ' 个', icon: 'none' });
      return;
    }
    this.refresh();
  },
  onSubmit: function () {
    if (!this.data.canSubmit) {
      wx.showToast({ title: '至少选 ' + MIN + ' 个标签', icon: 'none' });
      return;
    }
    request.put('/users/me/interests', { tagIds: this.selected }).then(function () {
      wx.showToast({ title: '已保存', icon: 'success' });
    }).catch(function () {});
  }
});
