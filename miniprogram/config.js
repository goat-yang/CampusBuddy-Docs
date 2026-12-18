/**
 * 环境配置。路径前缀必须是 /api/v1。
 * develop：开发者工具。勾选「不校验合法域名」后可以打到线上。
 * 正式版不能用这台香港服务器上的域名：微信要求 HTTPS 且域名在大陆完成备案，香港机器办不了备案。
 * release 继续留空占位，避免把未备案域名写成已经可以提审。
 */
const ENV = 'develop';

const API_BASE = {
  develop: 'https://shucampusbuddy.online/api/v1',
  trial: 'http://192.168.1.10:8080/api/v1',
  release: 'https://api.example.com/api/v1'
};

module.exports = {
  ENV,
  BASE_URL: API_BASE[ENV],
  API_BASE
};
