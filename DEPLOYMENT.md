# 部署说明

本文说明如何从零部署「今晚吃什么」双人晚餐计划小程序。

项目由三部分组成：

```text
微信小程序（uni-app）
        │ HTTPS
        ▼
Nginx（80/443）
        │ /api/
        ▼
Spring Boot 后端（8080，仅 Docker 内网）
        │
        ├─ MySQL 8.0.30+
        └─ Redis 7（可选）
```

生产环境推荐：

```text
Linux 服务器 + Docker Compose + Nginx + 外部 MySQL
```

也可以不使用 Docker，直接用 `java -jar` 启动后端。

---

## 1. 环境要求

| 组件 | 版本/要求 |
| --- | --- |
| JDK | 17 |
| Maven | 3.9+ |
| Node.js | >= 22.12 |
| MySQL | 8.0.30+ |
| Redis | 7，可选 |
| Docker | 24+，仅容器部署需要 |
| 域名 | 已备案，支持 HTTPS |
| 微信小程序 | 已注册，取得 AppID/AppSecret |

微信小程序要求：

- `request` 合法域名配置为后端 HTTPS 域名
- `uploadFile` 合法域名配置为同一域名
- `downloadFile` 合法域名配置为同一域名
- 域名不能带端口，必须使用 443

---

## 2. 获取代码

```bash
git clone <your-repository-url>
cd eat-what
```

后端和前端在同一个仓库：

```text
src/main/java/       Spring Boot 后端
frontend/            uni-app 小程序
db/init.sql          数据库初始化脚本
nginx/               Nginx 配置示例
docker-compose.yml   Docker Compose 示例
```

---

## 3. 准备数据库

创建 MySQL 8.0.30+ 实例，并使用管理员账号执行：

```bash
mysql -h <mysql-host> -P 3306 -u <admin-user> -p < db/init.sql
```

脚本会：

- 创建 `dinner_plan` 数据库
- 创建 22 张表
- 写入积分规则、连续奖励和 8 种默认卡券

不会预置菜谱和全局食材。

创建应用账号，只授予业务库 DML 权限：

```sql
CREATE USER 'dinner'@'%' IDENTIFIED BY '<strong-password>';
GRANT SELECT, INSERT, UPDATE, DELETE ON dinner_plan.* TO 'dinner'@'%';
FLUSH PRIVILEGES;
```

将后端服务器出口 IP 加入数据库白名单。

> `db/init.sql` 只用于空库初始化。已有数据库不要重复执行。

---

## 4. 配置后端环境变量

复制示例文件：

```bash
cp .env.example .env
chmod 600 .env
```

填写：

```env
DB_HOST=<mysql-host>
DB_PORT=3306
DB_NAME=dinner_plan
DB_USER=dinner
DB_PASSWORD=<strong-password>

APP_JWT_SECRET=<at-least-32-random-bytes>
WX_APP_ID=<wechat-app-id>
WX_APP_SECRET=<wechat-app-secret>

WX_TMPL_CHORE_CONFIRM=
WX_TMPL_COUPON_ACCEPT=
WX_TMPL_COUPON_COMPLETE=

REDIS_PASSWORD=<redis-password>
REDIS_KEY_PREFIX=eatwhat:prod
```

生成 JWT 密钥：

```bash
openssl rand -hex 32
```

### 微信订阅消息模板

需要在小程序后台添加三类**一次性订阅模板**：

| 用途 | 字段约定 |
| --- | --- |
| 劳动待确认 | `thing1` / `time2` / `thing12` |
| 卡券接受/拒绝 | `thing13` / `date8` / `thing6` |
| 卡券待确认完成 | `thing1` / `time2` / `thing3` |

将模板 ID 填入：

```env
WX_TMPL_CHORE_CONFIRM=<template-id>
WX_TMPL_COUPON_ACCEPT=<template-id>
WX_TMPL_COUPON_COMPLETE=<template-id>
```

如果实际模板字段不同，需要同步修改：

```text
src/main/java/com/dinnerplan/wallet/service/WeChatSubscribeService.java
```

前端还需要在 `frontend/.env.production` 填入同样的模板 ID：

```env
VITE_WX_TMPL_CHORE_CONFIRM=
VITE_WX_TMPL_COUPON_ACCEPT=
VITE_WX_TMPL_COUPON_COMPLETE=
```

> 微信一次性订阅每授权一次只能发送一条消息。发送成功后需要用户再次授权。

---

## 5. 构建后端

```bash
mvn clean package -DskipTests
```

产物：

```text
target/dinner-plan-0.1.0-SNAPSHOT.jar
```

### 直接运行

```bash
java -jar target/dinner-plan-0.1.0-SNAPSHOT.jar
```

必须在进程环境中提供第 4 节的变量，或使用 `.env` 加载工具。

### 本地开发

```bash
export SPRING_PROFILES_ACTIVE=local
export DB_PASSWORD=<local-password>
mvn spring-boot:run
```

健康检查：

```bash
curl http://127.0.0.1:8080/api/v1/health
```

数据库不可用时接口仍可能返回 HTTP 200，要检查响应中的：

```json
{"data":{"db":"UP"}}
```

---

## 6. 配置并构建小程序

### 6.1 填写 AppID

编辑：

```text
frontend/src/manifest.json
```

```json
"mp-weixin": {
  "appid": "<your-wechat-appid>"
}
```

### 6.2 配置 API 地址

编辑：

```text
frontend/.env.production
```

```env
VITE_API_BASE_URL=https://<your-domain>/api/v1
VITE_MOCK_LOGIN=false
VITE_WX_TMPL_CHORE_CONFIRM=
VITE_WX_TMPL_COUPON_ACCEPT=
VITE_WX_TMPL_COUPON_COMPLETE=
```

### 6.3 构建

```bash
cd frontend
npm ci
npm run build:mp-weixin
```

产物：

```text
frontend/dist/build/mp-weixin
```

用微信开发者工具导入该目录，上传代码并在小程序后台：

- 设为体验版供内部使用
- 或提交审核后正式发布

### 6.4 开发环境

```bash
cd frontend
npm install
npm run dev:mp-weixin
```

开发环境默认使用 mock 登录：

```env
VITE_MOCK_LOGIN=true
VITE_MOCK_CODE=mock:user-a
```

模拟第二个用户时改为：

```env
VITE_MOCK_CODE=mock:user-b
```

---

## 7. Docker Compose 部署

### 7.1 准备目录

```bash
mkdir -p nginx/certs uploads
chmod 700 nginx/certs
chmod 600 .env
```

### 7.2 配置 Nginx 域名和证书

编辑：

```text
nginx/default.conf
```

将示例域名替换为实际域名：

```nginx
server_name <your-domain>;

ssl_certificate     /etc/nginx/certs/<your-domain>.pem;
ssl_certificate_key /etc/nginx/certs/<your-domain>.key;
```

把证书放到：

```text
nginx/certs/
```

### 7.3 准备 jar

```bash
cp target/dinner-plan-0.1.0-SNAPSHOT.jar app.jar
```

### 7.4 启动

```bash
docker compose up -d --build
docker compose ps
docker compose logs -f backend
```

检查：

```bash
curl https://<your-domain>/api/v1/health
```

### 7.5 上传目录权限

Nginx 容器需要能够读取 `uploads`：

```bash
chmod 755 uploads
find uploads -type d -exec chmod 755 {} \;
find uploads -type f -exec chmod 644 {} \;
```

如果图片返回 403，优先检查这里。

---

## 8. 生产配置检查

- [ ] `.env` 权限 600，且没有提交到 Git
- [ ] `APP_JWT_SECRET` 至少 32 字节随机值
- [ ] 数据库使用最小权限账号，不使用 root
- [ ] MySQL 白名单只开放服务器出口 IP
- [ ] Redis 不暴露公网
- [ ] 后端 8080 不暴露公网
- [ ] Nginx 只开放 80/443
- [ ] HTTPS 证书有效
- [ ] 微信 request/uploadFile/downloadFile 域名已配置
- [ ] 订阅消息模板 ID 前后端一致
- [ ] `uploads` 与数据库一起备份
- [ ] 健康检查返回 `db=UP`

---

## 9. 升级与回滚

### 升级后端

```bash
# 备份数据库与 uploads 后
scp target/dinner-plan-0.1.0-SNAPSHOT.jar <user>@<server>:/opt/eatwhat/app.jar.new

ssh <user>@<server>
cd /opt/eatwhat
cp app.jar app.jar.bak
mv app.jar.new app.jar
docker compose build backend
docker compose up -d backend
```

### 回滚

```bash
cd /opt/eatwhat
mv app.jar app.jar.failed
mv app.jar.bak app.jar
docker compose build backend
docker compose up -d backend
```

数据库结构变更前必须备份。应用回滚不会自动回滚数据库。

---

## 10. 备份

至少备份：

```text
MySQL 数据库
uploads 目录
.env（加密保存）
Nginx 配置和证书
```

示例：

```bash
mysqldump -h "$DB_HOST" -P "$DB_PORT" -u "$DB_USER" -p"$DB_PASSWORD" \
  --single-transaction --routines --triggers "$DB_NAME" \
  | gzip > "backup_$(date +%F).sql.gz"

tar -czf "uploads_$(date +%F).tar.gz" uploads
```

数据库和 `uploads` 必须使用同一批次备份，否则菜谱封面可能指向不存在的文件。

---

## 11. 常见问题

### 401 未登录

检查：

- 微信登录 `code` 是否有效
- `APP_JWT_SECRET` 是否在服务端配置
- 前端请求是否带 `Authorization: Bearer <token>`

### 图片 403

检查宿主机 `uploads` 目录权限，确保 Nginx 可读取：

```bash
chmod 755 uploads
```

### 微信订阅消息未弹出

检查：

- 前端是否使用最新构建
- 三个 `VITE_WX_TMPL_*` 是否都是有效模板 ID
- 模板是否已添加到小程序后台
- 用户是否取消了授权

### `errcode=43101`

用户没有可用授权。重新点击微信提醒并允许订阅。

### `errcode=47003`

模板字段不匹配。按第 4 节核对字段名。

### 菜谱列表为空

确认当前账号已加入空间，并检查：

```text
GET /api/v1/recipes
```

### 数据库连接失败

检查：

- `DB_HOST` / `DB_PORT` / `DB_NAME`
- 账号密码
- 白名单
- 数据库是否要求 TLS

---

## 12. 发布到微信

内部使用：

```text
上传代码 → 设为体验版 → 添加体验成员 → 扫码使用
```

对外发布：

```text
小程序备案 → 提交审核 → 审核通过 → 发布
```

只使用体验版时，当前微信实践通常不要求小程序备案；正式发布前必须完成备案和审核。

---

## 13. 相关文档

- [README](README.md)
- [API 文档](docs/04-api.md)
- [数据库设计](docs/03-database.md)
- [交付说明](docs/06-delivery.md)
