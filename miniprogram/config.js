/**
 * 环境配置。路径前缀必须是 /api/v1。
 * develop：开发者工具模拟器，可用 127.0.0.1。
 * trial：真机预览，把 IP 改成电脑的局域网 IP，手机与电脑同一 Wi-Fi，电脑防火墙放行 8080。
 * release：域名备案并配置 request 合法域名后再填。
 */
const ENV = 'develop';

const API_BASE = {
  develop: 'http://127.0.0.1:8080/api/v1',
  trial: 'http://192.168.1.10:8080/api/v1',
  release: 'https://api.example.com/api/v1'
};

module.exports = {
  ENV,
  BASE_URL: API_BASE[ENV],
  API_BASE
};
