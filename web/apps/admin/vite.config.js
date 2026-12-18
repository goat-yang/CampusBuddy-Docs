import { defineConfig } from "vite";
import vue from "@vitejs/plugin-vue";
import { resolve } from "node:path";

export default defineConfig({
  base: "/ops/",
  root: resolve(__dirname),
  // 与 portal 分开缓存，避免同时启动时依赖预构建互相打断。
  cacheDir: resolve(__dirname, "../../node_modules/.vite/admin"),
  plugins: [vue()],
  resolve: {
    alias: { "@shared": resolve(__dirname, "../../shared") }
  },
  server: {
    port: 5174,
    fs: { allow: [resolve(__dirname, "../..")] },
    proxy: {
      "/api": { target: "http://127.0.0.1:8080", changeOrigin: true }
    }
  }
});
