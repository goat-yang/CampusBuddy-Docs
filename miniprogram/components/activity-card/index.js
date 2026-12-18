const labels = require('../../api/labels.js');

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
          creditText: labels.CREDIT_LABEL[publisher.creditLevel] || publisher.creditLevel || ''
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
    creditText: ''
  },
  methods: {
    onTap: function () {
      this.triggerEvent('tapcard', { id: this.properties.activity.id });
    }
  }
});
