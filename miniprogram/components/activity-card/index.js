const labels = require('../../api/labels.js');
const config = require('../../config.js');

Component({
  properties: {
    activity: {
      type: Object,
      observer: function (value) {
        if (!value) return;
        const publisher = value.publisher || {};
        this.setData({
          typeText: labels.TYPE_LABEL[value.type] || value.type,
          campusText: labels.CAMPUS_LABEL[value.campus] || value.campus,
          statusText: labels.STATUS_LABEL[value.status] || value.status,
          creditText: labels.CREDIT_LABEL[publisher.creditLevel] || publisher.creditLevel || '',
          publisherName: publisher.nickname || '同学',
          publisherId: publisher.id || null,
          coverUrl: config.imageUrl(value.cover)
        });
      }
    },
    showReason: {
      type: Boolean,
      value: false
    }
  },
  data: {
    typeText: '',
    campusText: '',
    statusText: '',
    creditText: '',
    publisherName: '',
    publisherId: null,
    coverUrl: ''
  },
  methods: {
    onTap: function () {
      this.triggerEvent('tapcard', { id: this.properties.activity.id });
    },
    goPublisher: function () {
      const id = this.data.publisherId;
      if (!id) return;
      wx.navigateTo({ url: '/pages/user/profile/profile?id=' + id });
    }
  }
});
