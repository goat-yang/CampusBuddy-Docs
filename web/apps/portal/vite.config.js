import { defineConfig } from "vite";
import vue from "@vitejs/plugin-vue";
import { resolve } from "node:path";

export default defineConfig({
  root: resolve(__dirname),
  // 两个入口共用 web/node_modules，缓存目录必须分开，否则并行启动会互相覆盖预构建结果。
  cacheDir: resolve(__dirname, "../../node_modules/.vite/portal"),
  plugins: [vue()],
  resolve: {
    alias: { "@shared": resolve(__dirname, "../../shared") }
  },
  server: {
    port: 5173,
    fs: { allow: [resolve(__dirname, "../..")] },
    proxy: {
      "/api": { target: "http://127.0.0.1:8080", changeOrigin: true }
    }
  }
});
