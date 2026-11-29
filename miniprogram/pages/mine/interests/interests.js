const mock = require('../../../api/mock.js');

// 静态原型：标签选项与已选 tagIds 都来自 mock，字段取自 OpenAPI Tag / Interests。
// 接真实接口时：GET /users/me/interests 读，PUT /users/me/interests 写（tagIds 长度 3–10，带 Idempotency-Key）。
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
    this.selected = mock.interests.tagIds.slice();
    this.refresh();
  },
  refresh: function () {
    const self = this;
    const tags = mock.interestTags.map(function (t) {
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
    // 原型只演示交互：真实接入改为 request.put('/users/me/interests', { tagIds: this.selected })。
    wx.showToast({ title: '已保存（演示）', icon: 'success' });
  }
});
