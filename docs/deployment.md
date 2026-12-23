# 构建与部署

## 本地构建

在仓库根目录执行，确保组织模块等内部依赖一起构建：

```sh
mvn clean verify
java -jar admin/target/admin-1.0.0.jar
```

`admin` 的 Spring Boot 插件已绑定 `repackage`，产物包含其余业务模块及运行依赖。不要只复制普通模块的 JAR，也不需要手动拼接 classpath。

开发时也可以先执行 `mvn install -DskipTests`，再使用 `mvn -pl admin spring-boot:run`。第一次安装数据库仍按 README 的顺序执行基础脚本；已有数据库使用增量迁移，避免重建数据表。

前端在 `web` 目录执行：

```sh
npm ci
npm run build
```

发布 `web/dist`。Vite 开发代理只在开发服务器中生效，生产环境通过反向代理提供 `/api/` 和 `/profile/` 资源请求。

## 生产配置

启动时激活 `prod`：

```sh
java -jar admin/target/admin-1.0.0.jar --spring.profiles.active=prod
```

`application-prod.yml` 使用以下环境变量覆盖本地配置：

| 环境变量 | 用途 | 默认值 |
| --- | --- | --- |
| DB_URL | 完整 JDBC 地址 | 必填 |
| DB_USERNAME | 数据库用户名 | 必填 |
| DB_PASSWORD | 数据库密码 | 必填 |
| JWT_SECRET | JWT 签名密钥，至少 32 字节随机内容 | 必填 |
| UPLOAD_PATH | 持久化上传目录 | 必填 |
| REDIS_HOST | Redis 地址 | 必填 |
| REDIS_PORT | Redis 端口 | 6379 |
| REDIS_PASSWORD | Redis 密码 | 空 |
| REDIS_DATABASE | Redis 数据库 | 0 |
| DB_POOL_SIZE | 最大数据库连接数 | 10 |
| SQL_LOG_MODE | SQL 监听日志模式 | off |

通过部署平台的环境配置注入凭据。上传目录需要独立于版本发布目录保存，便于更新应用时保留文件。预置远程客户端为占位，实现并配置真实客户端后才能启用远程存储。

## 反向代理示例

以下示例将前端和 API 放在同一域名；TLS 配置由实际部署环境提供。

```nginx
server {
    listen 80;
    server_name admin.example.com;
    root /srv/infraboot/web/dist;
    index index.html;
    client_max_body_size 100m;

    location /api/ {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    # /profile 是 SPA 个人资料页，/profile/ 才是资源路径。
    location /profile/ {
        proxy_pass http://127.0.0.1:8080/api/profile/;
        proxy_set_header Host $host;
    }

    location /assets/ {
        try_files $uri =404;
        expires 1y;
        add_header Cache-Control "public, immutable";
    }

    location = /index.html {
        add_header Cache-Control "no-cache";
    }

    location / {
        try_files $uri $uri/ /index.html;
    }
}
```

上传资源继续经过后端已有的访问规则。生产代理不要直接把整个上传目录映射为公开静态目录。
