Component({
  properties: {
    steps: {
      type: Array,
      value: [],
      observer: function () { this.update(); }
    },
    current: {
      type: Number,
      value: 0,
      observer: function () { this.update(); }
    }
  },
  data: {
    displaySteps: []
  },
  methods: {
    update: function () {
      const current = this.properties.current || 0;
      const steps = this.properties.steps || [];
      this.setData({
        displaySteps: steps.map(function (text, index) {
          return { text: text, active: index <= current };
        })
      });
    }
  }
});
