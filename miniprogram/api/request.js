/**
 * 统一请求层。只认 HTTP 200 且 body.code === 0。
 * 401 先用 refreshToken 调 /auth/refresh 续期并重试一次；续期失败才清 token 跳登录。
 */
const config = require('../config.js');

// 并发 401 时只跳一次登录页（时间戳节流，不依赖回调时机）
let lastLoginRedirectAt = 0;
// 并发 401 共用一次续期，避免重复刷新 refreshToken
let refreshingPromise = null;

// 从响应 Date 头记录服务端时间，发布页校验不用设备本机时间。
let serverTimeMs = 0;
let serverTimeLocalMs = 0;

function noteServerDate(header) {
  const raw = header && (header.Date || header.date);
  if (!raw) return;
  const parsed = Date.parse(raw);
  if (!isNaN(parsed)) {
    serverTimeMs = parsed;
    serverTimeLocalMs = Date.now();
  }
}

// 优先返回校准后的服务端时间；没有拿过响应头时回退本机时间。
function now() {
  if (serverTimeMs && serverTimeLocalMs) {
    return serverTimeMs + (Date.now() - serverTimeLocalMs);
  }
  return Date.now();
}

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

function saveTokens(data) {
  wx.setStorageSync('accessToken', data.accessToken);
  if (data.refreshToken) wx.setStorageSync('refreshToken', data.refreshToken);
  if (typeof getApp === 'function') {
    const app = getApp();
    if (app && app.globalData) app.globalData.token = data.accessToken;
  }
}

// 直接用 wx.request 调刷新接口，避免走 request() 自己触发 401 递归。
function refreshTokens() {
  if (refreshingPromise) return refreshingPromise;
  const refreshToken = wx.getStorageSync('refreshToken');
  if (!refreshToken) return Promise.reject({ code: 40100 });
  refreshingPromise = new Promise(function (resolve, reject) {
    wx.request({
      url: config.BASE_URL + '/auth/refresh',
      method: 'POST',
      data: { refreshToken: refreshToken },
      header: { 'content-type': 'application/json' },
      success: function (res) {
        noteServerDate(res.header);
        const body = res.data || {};
        if (res.statusCode === 200 && body.code === 0 && body.data && body.data.accessToken) {
          saveTokens(body.data);
          resolve(body.data);
        } else {
          reject(body);
        }
      },
      fail: function (err) {
        reject(err);
      }
    });
  }).then(function (data) {
    refreshingPromise = null;
    return data;
  }, function (err) {
    refreshingPromise = null;
    throw err;
  });
  return refreshingPromise;
}

function redirectToLogin() {
  wx.removeStorageSync('accessToken');
  wx.removeStorageSync('refreshToken');
  if (typeof getApp === 'function') {
    const app = getApp();
    if (app && app.globalData) app.globalData.token = '';
  }
  const t = Date.now();
  if (t - lastLoginRedirectAt <= 1000) return;
  lastLoginRedirectAt = t;

  let redirect = '';
  if (typeof getCurrentPages === 'function') {
    const pages = getCurrentPages();
    const current = pages[pages.length - 1];
    if (current && current.route && current.route !== 'pages/login/login') {
      const params = current.options || {};
      const query = Object.keys(params).map(function (key) {
        return key + '=' + encodeURIComponent(params[key]);
      }).join('&');
      redirect = '/' + current.route + (query ? '?' + query : '');
    }
  }
  wx.reLaunch({
    url: '/pages/login/login' + (redirect ? '?redirect=' + encodeURIComponent(redirect) : '')
  });
}

function request(options) {
  const opts = options || {};
  const method = opts.method || 'GET';
  const header = { 'content-type': 'application/json' };
  const token = wx.getStorageSync('accessToken');

  if (opts.auth !== false && token) header.Authorization = 'Bearer ' + token;
  if (opts.idempotent) {
    // 续期后重试必须复用同一个幂等键，否则服务端识别为两笔写操作。
    if (!opts._idempotencyKey) opts._idempotencyKey = uuid();
    header['Idempotency-Key'] = opts._idempotencyKey;
  }

  return new Promise(function (resolve, reject) {
    wx.request({
      url: config.BASE_URL + opts.url,
      method: method,
      data: opts.data,
      header: header,
      success: function (res) {
        noteServerDate(res.header);
        const body = res.data || {};
        const unauthorized = res.statusCode === 401 || body.code === 40100;
        if (unauthorized) {
          // 公开页浏览（redirectOn401:false）不续期、不跳登录，只清 token 后静默失败。
          if (opts.redirectOn401 === false) {
            wx.removeStorageSync('accessToken');
            if (typeof getApp === 'function') {
              const app = getApp();
              if (app && app.globalData) app.globalData.token = '';
            }
            reject(body);
            return;
          }
          // 还有 refreshToken 且没重试过：续期后重放原请求，用户无感。
          if (!opts._retried && wx.getStorageSync('refreshToken')) {
            refreshTokens().then(function () {
              return request(Object.assign({}, opts, { _retried: true }));
            }).then(resolve).catch(function (err) {
              redirectToLogin();
              reject(err);
            });
            return;
          }
          // 续期失败 / 没有 refreshToken：清栈跳登录，并带上原页面地址。
          redirectToLogin();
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

function write(method, url, data, options) {
  return request(Object.assign({ url: url, data: data, method: method, idempotent: true }, options || {}));
}

// 文件上传：契约 POST /files/image 是 multipart，字段名为 file，必须带 Idempotency-Key。
// wx.uploadFile 的响应是字符串，这里按请求层同一规则解析：HTTP 200 且 code===0 才算成功。
// 与主请求层一致：401 先用 refreshToken 续期再重传一次，复用同一幂等键。
function upload(url, filePath, options) {
  const opts = options || {};
  const idempotencyKey = opts.idempotencyKey || uuid();
  // 用闭包标记是否续期重试过，重试时沿用同一个幂等键。
  let retried = false;

  function doUpload() {
    const token = wx.getStorageSync('accessToken');
    const header = {};
    if (token) header.Authorization = 'Bearer ' + token;
    header['Idempotency-Key'] = idempotencyKey;
    return new Promise(function (resolve, reject) {
      wx.uploadFile({
        url: config.BASE_URL + url,
        filePath: filePath,
        name: 'file',
        header: header,
        success: function (res) {
          let body = {};
          try {
            body = typeof res.data === 'string' ? JSON.parse(res.data) : (res.data || {});
          } catch (e) {
            body = {};
          }
          if (res.statusCode === 401 || body.code === 40100) {
            if (!retried && wx.getStorageSync('refreshToken')) {
              retried = true;
              refreshTokens().then(function () {
                return doUpload();
              }).then(resolve).catch(function (err) {
                redirectToLogin();
                reject(err);
              });
              return;
            }
            redirectToLogin();
            reject(body);
            return;
          }
          if (res.statusCode === 200 && body.code === 0) {
            resolve(body.data);
            return;
          }
          // 带上 HTTP 状态码和后端原文，避免 502/413 等非业务错误被通用文案吞掉。
          const detail = Object.assign({}, body, {
            statusCode: res.statusCode,
            rawMessage: body.message || ''
          });
          if (!opts.silent) {
            wx.showToast({
              title: CODE_MESSAGE[body.code] || body.message || ('上传失败 HTTP ' + res.statusCode),
              icon: 'none'
            });
          }
          reject(detail);
        },
        fail: function (err) {
          const errMsg = (err && err.errMsg) || '未知网络错误';
          const detail = { code: 50000, message: 'network error: ' + errMsg, errMsg: errMsg };
          if (!opts.silent) {
            wx.showToast({ title: '网络异常，上传失败', icon: 'none' });
          }
          reject(detail);
        }
      });
    });
  }
  return doUpload();
}

module.exports = {
  request: request,
  get: read,
  post: function (url, data, options) { return write('POST', url, data, options); },
  put: function (url, data) { return write('PUT', url, data); },
  patch: function (url, data) { return write('PATCH', url, data); },
  del: function (url, data) { return write('DELETE', url, data); },
  upload: upload,
  CODE_MESSAGE: CODE_MESSAGE,
  uuid: uuid,
  now: now
};
