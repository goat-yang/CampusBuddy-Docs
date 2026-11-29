const mock = require('../../api/mock.js');

Component({
  properties: {
    activity: {
      type: Object,
      observer: function (value) {
        if (!value) return;
        this.setData({
          typeText: mock.TYPE_LABEL[value.type] || value.type,
          campusText: mock.CAMPUS_LABEL[value.campus] || value.campus,
          statusText: mock.STATUS_LABEL[value.status] || value.status,
          creditText: mock.CREDIT_LABEL[value.publisher.creditLevel] || value.publisher.creditLevel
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
