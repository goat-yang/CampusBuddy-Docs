/**
 * 环境配置。路径前缀必须是 /api/v1。
 * 三个环境指向团队已上线的同一后端，正常开发/预览直接用线上域名。
 * develop：开发者工具模拟器。需在「详情 → 本地设置」勾选「不校验合法域名」。
 * trial：真机预览。真机右上角胶囊 → 打开调试，跳过域名校验。
 * release：正式版。需在微信公众平台把该域名配进 request / uploadFile / downloadFile 三类合法域名
 * （图片上传走 uploadFile、图片展示走 downloadFile，只配 request 会导致上传/显示失败）。
 * 若要在本地起后端联调，把 develop 临时改成 http://127.0.0.1:8080/api/v1
 * （本地 HTTP 同样需要在开发者工具勾选「不校验合法域名」）。
 * 风险提示：当前线上域名部署在香港服务器，微信要求 HTTPS 且域名在大陆完成 ICP 备案，
 * 香港机器无法完成大陆备案——正式版/体验版可能因域名未备案而无法联网，需换大陆域名或接受真机开调试。
 */
const ENV = 'develop';

const API_BASE = {
  develop: 'https://shucampusbuddy.online/api/v1',
  trial: 'https://shucampusbuddy.online/api/v1',
  release: 'https://shucampusbuddy.online/api/v1'
};

// 库里存的是 /files/xxx.jpg，线上详情和列表会改写成 /api/v1/files/xxx.jpg。
// 站点根路径 /files/ 会被网页回退成 HTML，小程序必须走 /api/v1/files/。
const IMAGE_BASE = API_BASE[ENV].replace(/\/api\/v1\/?$/, '');
function imageUrl(path) {
  if (!path) return '';
  if (/^https?:\/\//i.test(path)) return path;
  var normalized = path.charAt(0) === '/' ? path : '/' + path;
  if (normalized.indexOf('/files/') === 0) normalized = '/api/v1' + normalized;
  return IMAGE_BASE + normalized;
}

module.exports = {
  ENV,
  BASE_URL: API_BASE[ENV],
  API_BASE,
  IMAGE_BASE,
  imageUrl,
  // 订阅消息模板 ID：在微信公众平台「订阅消息」申请后填入，可留空由用户在设置页自行填写。
  SUBSCRIBE_TMPL_IDS: []
};
