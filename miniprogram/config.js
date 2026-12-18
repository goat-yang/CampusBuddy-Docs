/**
 * 环境配置。路径前缀必须是 /api/v1。
 * 三个环境指向团队已上线的同一后端，正常开发/预览直接用线上域名。
 * develop：开发者工具模拟器。需在「详情 → 本地设置」勾选「不校验合法域名」。
 * trial：真机预览。真机右上角胶囊 → 打开调试，跳过域名校验。
 * release：正式版。需在微信公众平台把该域名配进 request 合法域名。
 * 若要在本地起后端联调，把 develop 临时改成 http://127.0.0.1:8080/api/v1
 * （本地 HTTP 同样需要在开发者工具勾选「不校验合法域名」）。
 */
const ENV = 'develop';

const API_BASE = {
  develop: 'https://shucampusbuddy.online/api/v1',
  trial: 'https://shucampusbuddy.online/api/v1',
  release: 'https://shucampusbuddy.online/api/v1'
};

module.exports = {
  ENV,
  BASE_URL: API_BASE[ENV],
  API_BASE,
  // 订阅消息模板 ID：在微信公众平台「订阅消息」申请后填入，可留空由用户在设置页自行填写。
  SUBSCRIBE_TMPL_IDS: []
};
