# 部署骨架

F 所有。当前还没有打好的业务镜像。

```bash
cp ../.env.example ../.env
docker compose --env-file ../.env up -d mysql redis
```

Docker Hub 超时见 [开发环境](../docs/18-dev-environment.md)：先把 `mysql:8.0` 和 `redis:7-alpine` 从镜像站拉下来并打回原名，再执行上面的命令。

等 `backend` 能 `mvn -q test` 后再：

```bash
cd ../backend
mvnw.cmd -q package
cd ../deploy
docker compose --env-file ../.env --profile app up --build
```

`backend/Dockerfile` 直接复制 `target/campusbuddy-0.0.1-SNAPSHOT.jar`，所以要先在本机打包；`--build` 不会替你跑 Maven。

端口：MySQL 3306、Redis 6379、API 8080。小程序真机不要填 `localhost`。

## 网页与 Nginx

`nginx` 服务在 `app` profile 下，挂载两个入口的构建产物：用户端 80，管理后台 8081。启动前先在 `web` 目录构建，否则挂到的是空目录：

```bash
cd ../web
npm run build:portal
npm run build:admin
cd ../deploy
docker compose --profile app up -d --build
```

打开 `http://服务器IP/` 是用户端，`http://服务器IP:8081/` 是管理后台。`/api/` 由 [nginx.conf](nginx.conf) 原样转给 `api:8080`，前端 `VITE_API_BASE` 保持默认 `/api/v1` 即可。

只改页面时不用重建后端：重新执行 `npm run build:*`，Nginx 读挂载目录，刷新浏览器就能看到新产物。

默认构建仍走 mock，不发真实请求。接后端时先在 `web` 下建 `.env.production`，写入 `VITE_USE_MOCK=false` 与 `VITE_API_BASE=/api/v1`，再重新构建。

主机 80 端口被占用时，改 compose 里 `80:80` 与 `8081:8081` 冒号左边的端口。
