/**
 * 统一请求层。只认 HTTP 200 且 body.code === 0。
 * 静态原型阶段不调用网络；本文件供接入真实接口时使用。
 */
const config = require('../config.js');

// 并发 401 时只跳一次登录页，避免重复 reLaunch（时间戳节流，不依赖回调时机）
let lastLoginRedirectAt = 0;

const CODE_MESSAGE = {
  40001: '请检查输入内容',
  40100: '登录已过期，请重新登录',
  40300: '先绑定学号才能继续',
  40301: '信用分不足，暂时不能发布或报名',
  40400: '内容不存在或不属于你',
  40901: '活动状态不允许该操作',
  40902: '你已经报名过这场活动',
  40903: '已满员，可加入候补',
  40904: '时间与其他活动冲突',
  40905: '重复提交内容不一致',
  42900: '操作太频繁，请稍后再试',
  50000: '系统开小差了，请重试'
};

function uuid() {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function (c) {
    const r = Math.floor(Math.random() * 16);
    const v = c === 'x' ? r : (r & 0x3) | 0x8;
    return v.toString(16);
  });
}

function request(options) {
  const opts = options || {};
  const method = opts.method || 'GET';
  const header = { 'content-type': 'application/json' };
  const token = wx.getStorageSync('accessToken');

  if (opts.auth !== false && token) header.Authorization = 'Bearer ' + token;
  if (opts.idempotent) header['Idempotency-Key'] = uuid();

  return new Promise(function (resolve, reject) {
    wx.request({
      url: config.BASE_URL + opts.url,
      method: method,
      data: opts.data,
      header: header,
      success: function (res) {
        const body = res.data || {};
        if (res.statusCode === 401 || body.code === 40100) {
          wx.removeStorageSync('accessToken');
          // 同步清掉内存态，避免页面读到过期 token
          if (typeof getApp === 'function') {
            const app = getApp();
            if (app && app.globalData) app.globalData.token = '';
          }
          // reLaunch 清栈跳登录，避免 navigateTo 在多个 401 并发时把登录页层层压栈
          // 1 秒内只跳一次：用时间戳而非 complete 回调，避免回调同步触发时开关过早重置
          const now = Date.now();
          if (now - lastLoginRedirectAt > 1000) {
            lastLoginRedirectAt = now;
            wx.reLaunch({ url: '/pages/login/login' });
          }
          reject(body);
          return;
        }
        if (res.statusCode === 200 && body.code === 0) {
          resolve(body.data);
          return;
        }
        if (!opts.silent) {
          wx.showToast({
            title: CODE_MESSAGE[body.code] || body.message || '操作失败',
            icon: 'none'
          });
        }
        reject(body);
      },
      fail: function () {
        wx.showToast({ title: '网络异常，请重试', icon: 'none' });
        reject({ code: 50000, message: 'network error' });
      }
    });
  });
}

function read(url, data, options) {
  return request(Object.assign({ url: url, data: data, method: 'GET' }, options || {}));
}

function write(method, url, data) {
  return request({ url: url, data: data, method: method, idempotent: true });
}

module.exports = {
  request: request,
  get: read,
  post: function (url, data) { return write('POST', url, data); },
  put: function (url, data) { return write('PUT', url, data); },
  patch: function (url, data) { return write('PATCH', url, data); },
  del: function (url, data) { return write('DELETE', url, data); },
  CODE_MESSAGE: CODE_MESSAGE,
  uuid: uuid
};
