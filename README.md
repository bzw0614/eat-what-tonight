# 今晚吃什么 · 双人晚餐计划 MVP

两个人共同生活的「选菜 → 定菜单 → 算食材 → 采购 → 完成 → 留档」闭环。后端 Spring Boot 3 + MySQL 8，前端 uni-app（Vue 3）+ TDesign UniApp，微信小程序端。

> 本仓库是 `docs/00-overview.md` ～ `docs/05-plan.md` 设计文档的**第一版可运行实现**。设计基线、接口与验收口径保持与文档一致；实现状态与偏差见 [docs/06-delivery.md](docs/06-delivery.md)。
>
> 从零部署、环境变量、微信配置和升级回滚见 [DEPLOYMENT.md](DEPLOYMENT.md)。

## 当前状态

| 项 | 状态 |
| --- | --- |
| 数据库 22 张表；每个空间 21 种默认食材 | ✅ 已落盘并执行；菜谱、分类、食材、冰箱由用户自行维护 |
| 后端 37 个已验收接口（含退出空间/移除成员；积分·卡券脚手架未计入） | ✅ 已实现 |
| 微信小程序 11 个页面（uni-app + TDesign） | ✅ 已实现，`build:mp-weixin` 通过 |
| 接口端到端测试 | ✅ `scripts/smoke_test.py`：**260 项检查全部通过**（S1–S3、幂等、并发、自动重建、菜谱/分类/食材/冰箱管理、跨空间） |
| 微信真机 / AppID / 提审 | ⛔ 未执行（需要真实 AppID、HTTPS 域名与微信开发者工具登录） |

## 技术栈

| 层 | 选型 |
| --- | --- |
| 后端 | Java 17、Spring Boot 3.3.5、MyBatis-Plus 3.5.7、MySQL 8.0.30+ |
| 中间件 | Redis 7（成员缓存、分类/食材缓存、登录/邀请码限流；不可用时自动回源） |
| 鉴权 | JWT HS256（jjwt 0.12.6），7 天有效 |
| 前端 | uni-app Vue 3 / Vite、`@tdesign/uniapp` 1.0.0、微信小程序 |
| 测试 | JUnit 5 + MockMvc 上下文测试；Python 标准库接口 E2E |

> uni-app 依赖锁定在 `3.0.0-alpha-5030320261021002`；该版本工具链要求 **Node >= 22.12.0**（设计文档原写 Node 20，实际以依赖要求为准）。

## 目录结构

```text
.
├─ pom.xml
├─ db/
│  └─ init.sql                   # 最终初始化脚本：22 张表 + 默认积分/卡券数据
├─ src/main/java/com/dinnerplan/
│  ├─ auth/ user/ space/         # 登录、用户、双人空间
│  ├─ ingredient/ recipe/        # 食材、菜谱、分类、推荐
│  ├─ mealplan/                  # 晚餐计划聚合与状态机
│  ├─ shopping/                  # 清单生成、合并、勾选、幂等
│  ├─ fridge/                    # 冰箱库存、临期提醒、按现有食材推荐
│  ├─ common/ config/ health/    # 统一响应、错误码、配置、健康检查
│  ├─ 每个业务功能统一分层：
│  │  ├─ controller/             # REST Controller
│  │  ├─ service/                # 业务 Service
│  │  ├─ mapper/                 # MyBatis Mapper
│  │  ├─ dto/ vo/                # 请求和响应对象
│  │  └─ model/                  # 数据库实体（Recipe / MealPlan / ShoppingList 等）
│  └─ resources/mapper/*.xml     # 菜谱/清单联表 SQL
├─ src/test/java/com/dinnerplan/ # 数量合并、邀请码、上下文启动测试
├─ frontend/                     # uni-app + TDesign 小程序端
├─ scripts/
│  ├─ smoke_test.py              # 真实 HTTP 端到端验收脚本
│  └─ gen_assets.py              # 生成 tabBar 图标
├─ api-test/main-flow.http       # IntelliJ / VS Code REST Client 用例
├─ docs/                         # 设计文档 + 交付说明 + 截图
└─ README.md
```

## 快速开始

### 0. 环境要求

- JDK 17；Maven 3.9+
- MySQL 8.0.30+（本机默认 `127.0.0.1:3306`）
- Node.js **22.12+**、npm 10+
- 微信开发者工具（本地联调）

### 1. 初始化数据库

```powershell
# 在仓库根目录执行；-p 后按提示输入 MySQL 密码
cmd /c "mysql -u root -p < db\init.sql"
mysql -u root -p -e "USE dinner_plan; SHOW TABLES; SELECT COUNT(*) FROM ingredient; SELECT COUNT(*) FROM recipe;"
```

预期：22 张表；`ingredient` 为空。`init.sql` 会同时写入积分规则、连续奖励和 8 种默认卡券。创建空间时后端自动为每个空间生成 21 种默认食材；菜谱和分类由用户自行维护。

`init.sql` 只用于空库初始化。已有数据库不要执行 `init.sql`，也不要删除现有表；后续结构变更请单独编写迁移脚本并先备份。

本机开发默认读取 `DB_USER=root`、`DB_PASSWORD=123456`（见 `application-local.yml`）；如不同，设置环境变量：

```powershell
$env:DB_USER="root"
$env:DB_PASSWORD="你的密码"
```

### 2. 启动后端（local profile）

```powershell
$env:DB_PASSWORD="123456"
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```

```powershell
curl.exe -s http://127.0.0.1:8080/api/v1/health
# {"code":0,"message":"ok","data":{"status":"UP","db":"UP",...}}
```

- 本地默认允许 `mock:<后缀>` 登录（仅 `local` profile）。
- JWT 本地密钥写在 `application-local.yml`；**生产必须**通过 `APP_JWT_SECRET` 注入 ≥32 字节密钥。
- 生产还会校验 `WX_APP_ID`、`WX_APP_SECRET`，且禁止 `mock-enabled=true`。

### 2.1 Redis（可选）

默认连接：

```text
127.0.0.1:6379
database 0
```

可用环境变量覆盖：

```powershell
$env:REDIS_HOST="127.0.0.1"
$env:REDIS_PORT="6379"
$env:REDIS_PASSWORD=""
$env:REDIS_DATABASE="0"
$env:REDIS_KEY_PREFIX="eatwhat:local"
```

本地检查：

```powershell
redis-cli ping
```

Redis 当前用于：

- `userId -> spaceId` 成员缓存
- 登录/邀请码限流
- 分类、食材列表缓存

Redis 不可用时自动回源 MySQL，登录和业务接口不会被阻断。  
需要完全关闭：

```powershell
$env:REDIS_ENABLED="false"
$env:RATE_LIMIT_ENABLED="false"
```

`application-test.yml` 已默认关闭 Redis 和限流。当前仓库不保留 `src/test` 测试类，发布前使用 `mvn package -DskipTests`，接口验收使用 `scripts/smoke_test.py`。

### 2.2 Docker 部署（自用，外部 MySQL）

```powershell
mvn clean package -DskipTests
Copy-Item target\dinner-plan-0.1.0-SNAPSHOT.jar app.jar
Copy-Item .env.example .env
# 修改 .env 中的 DB_HOST / DB_PORT / DB_USER / DB_PASSWORD
docker compose up -d --build
```

首次使用外部 MySQL：

```powershell
mysql -h <MySQL地址> -P 3306 -u <管理员账号> -p < db\init.sql
```

- 应用账号只授予 `dinner_plan` 的 DML 权限，建库和建表使用管理员账号
- 数据库白名单只放行服务器出口 IP
- 应用容器通过 `.env` 的 `DB_HOST` 连接外部 MySQL
- 上传目录：`./uploads`，容器内 `/data/uploads`
- Nginx 通过 `/uploads/` 读取同一个目录
- 数据库和 uploads 需要分别备份
- 不要执行 `docker compose down -v`
- `.env`、`app.jar`、`uploads/` 已加入 `.gitignore`

完整步骤见 [DEPLOYMENT.md](DEPLOYMENT.md)。

### 3. 启动前端并导入微信开发者工具

```powershell
cd frontend
npm install
npm run dev:mp-weixin
```

微信开发者工具导入 `frontend/dist/dev/mp-weixin`：

1. 详情 → 本地设置 → 勾选「不校验合法域名、web-view（业务域名）、TLS 版本以及 HTTPS 证书」。
2. `frontend/src/manifest.json` 填小程序 AppID；本地无 AppID 可用测试号。
3. 开发环境默认 mock 登录 `mock:user-a`（`frontend/.env.development`）。要模拟第二个人，把 `VITE_MOCK_CODE` 改成 `mock:user-b` 后重新编译，或在「我们」页用真实微信账号加入空间。

生产构建：

```powershell
cd frontend
npm run build:mp-weixin
# 产物：frontend/dist/build/mp-weixin
```

上线前必须修改：

- `frontend/.env.production` 的 `VITE_API_BASE_URL` 为已备案 HTTPS 域名；
- `frontend/src/manifest.json` 的 `mp-weixin.appid`；
- 后端 `APP_JWT_SECRET`、`DB_*`、`WX_APP_ID`、`WX_APP_SECRET`，并使用 `--spring.profiles.active=prod`。

### 本地敏感配置（不要提交）

真实的数据库密码、JWT 密钥、微信 AppSecret **不要写进受版本控制的 `src/main/resources/*.yml`**。推荐放在项目根目录：

```text
config/application-local.yml
```

该目录已加入 `.gitignore`，Spring Boot 启动时会自动读取并覆盖 classpath 里的同名配置。示例：

```yaml
spring:
  datasource:
    url: jdbc:mysql://127.0.0.1:3306/dinner_plan?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
    username: root
    password: 你的数据库密码

app:
  jwt:
    secret: 至少32字节的随机字符串
  wx:
    app-id: 你的小程序AppID
    app-secret: 你的小程序AppSecret
```

也可以不建文件，直接通过环境变量 `DB_USER`、`DB_PASSWORD`、`APP_JWT_SECRET`、`WX_APP_ID`、`WX_APP_SECRET` 注入。仓库里的 `application-local.yml` 只保留本地开发默认值。

### 4. 运行验收

```powershell
# 后端需先启动（local profile）
python scripts/smoke_test.py
```

`smoke_test.py` 每次使用带时间戳的新 mock 账号，不污染既有空间；覆盖登录、空间上限、菜谱/分类创建与管理、菜谱步骤、计划状态机、数量合并、清单幂等、勾选、撤回确认自动重建、菜谱删除/跨空间隔离、并发生成、并发抢位、404 等 260 项检查。

## 前端性能约束

- `mp-weixin` 生产包约 **0.62MB**，主包低于微信 2MB 限制，暂不需要分包。
- 首页“今日计划”和“推荐”采用并行请求，减少首屏串行等待。
- 菜谱支持有序烹饪步骤，最多 20 步，也可不填步骤、只保存食材；新增/编辑时可添加下一步和删除步骤，详情按顺序展示。
- 菜谱封面图片走 `lazy-load`，无图时直接渲染首字占位，不内置预置菜谱图片。
- 高频操作按钮使用原生 `view` + `tap`，TDesign 只保留复杂控件，减少自定义组件层级与事件开销。
- 共享页面（今天 / 今晚菜单 / 采购清单 / 冰箱）每 10 秒静默轮询一次，页面隐藏或退出即停止，不新增依赖。
- 不引入新的运行时依赖；动画只保留按钮按压和轻量淡入。

## 接口一览

基地址：`http://127.0.0.1:8080/api/v1`，除登录/健康检查外均需 `Authorization: Bearer <JWT>`。

| # | 方法 | 路径 | 说明 |
| --- | --- | --- | --- |
| 1 | POST | `/auth/login` | 微信/mock 登录 |
| 2 | GET | `/users/me` | 当前用户与空间摘要 |
| 3 | POST | `/spaces` | 创建双人空间 |
| 4 | GET | `/spaces/current` | 当前空间与成员 |
| 5 | POST | `/spaces/join` | 邀请码加入 |
| 6 | GET | `/ingredients` | 当前空间食材列表 |
| 7 | GET | `/recipes` | 菜谱列表（分类/搜索/分页） |
| 8 | GET | `/recipes/{id}` | 菜谱详情与配方 |
| 9 | GET | `/recipes/recommend` | 随机推荐（排除最近已完成） |
| 10 | POST | `/meal-plans` | 创建草稿 |
| 11 | GET | `/meal-plans` | 计划列表 / 历史 |
| 12 | GET | `/meal-plans/{id}` | 计划详情 |
| 13 | PUT | `/meal-plans/{id}` | 修改草稿（乐观锁） |
| 14 | POST | `/meal-plans/{id}/confirm` | 确认菜单 |
| 15 | POST | `/meal-plans/{id}/reopen` | 撤回为草稿 |
| 16 | POST | `/meal-plans/{id}/complete` | 完成晚餐 |
| 17 | DELETE | `/meal-plans/{id}?version=` | 删除草稿或已确认菜单（级联清单） |
| 18 | POST | `/meal-plans/{id}/shopping-list` | 生成/重新生成清单 |
| 19 | GET | `/shopping-lists/{id}` | 清单详情 |
| 20 | PATCH | `/shopping-lists/{id}/items/{itemId}` | 更新清单项 |
| 21 | POST | `/recipes` | 新增菜谱 |
| 22 | PUT | `/recipes/{id}` | 编辑菜谱 |
| 23 | PATCH | `/recipes/{id}/status` | 停用/启用菜谱 |
| 24 | DELETE | `/recipes/{id}` | 删除菜谱（被计划引用时返回 40903） |
| 25 | GET | `/recipe-categories` | 分类列表 |
| 26 | POST | `/recipe-categories` | 新增分类 |
| 27 | DELETE | `/recipe-categories/{id}` | 删除分类 |
| 28 | POST | `/ingredients` | 新增食材 |
| 29 | PUT | `/ingredients/{id}` | 编辑食材（被引用后单位不可改） |
| 30 | DELETE | `/ingredients/{id}` | 删除食材（被菜谱/清单/冰箱引用时返回 40903） |
| 31 | GET | `/fridge` | 冰箱概览、临期统计和可用菜谱推荐 |
| 32 | POST | `/fridge/items` | 存入食材（可同时新增食材，默认冷藏） |
| 33 | PUT | `/fridge/items/{id}` | 调整数量/保质期/分类/冷藏冷冻区 |
| 34 | DELETE | `/fridge/items/{id}` | 从冰箱取出 |
| 35 | POST | `/uploads/recipe-cover` | 上传菜品封面（multipart，本地磁盘卷） |
| 36 | POST | `/spaces/leave` | 退出空间（最后一人退出则删除空间与数据） |
| 37 | DELETE | `/spaces/members/{userId}` | 创建者移除成员（邀请码立即轮换） |

统一响应：

```json
{ "code": 0, "message": "ok", "data": {}, "requestId": "...", "timestamp": "2026-10-24 20:00:00" }
```

错误码与字段口径见 [docs/04-api.md](docs/04-api.md)。前端对 `40101` 自动重新登录一次，`40904` 刷新详情，`40905` 打开已有计划。

## 关键业务规则

- 数量：`配方数量 × 用餐人数 ÷ 菜谱基准人数`；按标准食材 ID 合并。
- 计数单位（个/根/颗/把/袋/盒/片/块/条）向上取整；克/毫升 HALF_UP 保留 2 位。
- 常备调料默认 `SKIPPED/PANTRY`，已有食材 `SKIPPED/OWNED`；恢复购买回到 `PENDING`。
- 清单生成幂等：`UNIQUE(plan_id)` + `UNIQUE(list_id, ingredient_id)` + 计划行锁；手动重新生成保留已购/已有/备注。
- 确认菜单时可以携带 `generateShoppingList` 选择是否同时生成清单；关闭则保留旧清单为 stale，可在计划页稍后手动生成。
- 撤回修改会删除已有采购清单；重新确认并选择生成时，按最新菜单重新生成，旧清单的购买状态不保留。
- 菜谱被计划引用时不可物理删除，只能停用；未被引用时删除会级联删除配方。
- 分类按空间隔离，名称 1–8 个字；分类下还有菜品时不可删除，且至少保留一个分类。
- 菜谱分类由 `recipe(space_id, category_id)` → `recipe_category(space_id, id)` 外键兜底。
- 食材名称在同一空间内唯一；被菜谱配方、采购清单或冰箱引用时不可删除，被引用后不可修改单位。
- 新空间创建时自动生成 21 种默认食材。
- 冰箱库存按空间隔离，分冷藏 / 冷冻两个存放区；存入食材时可直接输入新食材名称，不存在则创建，存在则复用。
- 计划 `version` 乐观锁；清单 `plan_version` 与计划 `version` 不一致且计划为 `CONFIRMED` 时 `stale=true`。
- 所有空间数据按登录用户 `space_id` 过滤，客户端不传 `spaceId`；跨空间统一 `40401`。
- 退出空间：还有另一名成员时只删除自己的成员关系；创建者退出会把对方提升为创建者；最后一名成员退出时，空间与全部数据（食材、菜谱、计划、清单、冰箱、积分）一起删除，不可恢复。
- 移除成员：仅空间创建者可移除对方，且不能移除自己；被移除者立即失去访问权限，邀请码自动轮换，旧码失效。

固定验收用例（2 人，番茄炒蛋 + 番茄牛腩）：清单 8 项；番茄 700 克、鸡蛋 3 个、牛腩 500 克、姜 10 克；食用油 25 毫升、盐 6 克、白糖 5 克、生抽 15 毫升（后 4 项常备跳过）。3 人时番茄 1050 克、鸡蛋 5 个。

## 截图（H5 预览，仅用于布局冒烟）

> 目标端是微信小程序；以下截图来自同一套 uni-app 代码的 H5 预览（390×844），用于快速检查布局与交互，不代表首版承诺 H5。

| 首页 | 选菜 |
| --- | --- |
| ![首页](docs/screenshots/home.png) | ![选菜](docs/screenshots/recipes.png) |

| 菜单 | 采购清单 |
| --- | --- |
| ![菜单](docs/screenshots/plan.png) | ![采购清单](docs/screenshots/shopping.png) |

| 菜谱详情 | 空间 |
| --- | --- |
| ![菜谱详情](docs/screenshots/recipe-detail.png) | ![空间](docs/screenshots/space.png) |

## 常见问题

### `npm : 无法将“npm”项识别为 cmdlet...`

Node 没有加入 PATH。先确认：

```powershell
node -v
npm.cmd -v
```

如果找不到，把 Node 安装目录（例如 `D:\DevOps\nodejs`）加入当前用户 PATH 后**重新打开终端**：

```powershell
$nodeDir = "D:\DevOps\nodejs"
$userPath = [Environment]::GetEnvironmentVariable("Path", "User")
if (($userPath -split ';') -notcontains $nodeDir) {
    [Environment]::SetEnvironmentVariable("Path", "$nodeDir;$userPath", "User")
}
```

### `npm.ps1，因为在此系统上禁止运行脚本`

PowerShell 执行策略拦截了 `npm.ps1`。两种处理任选其一：

```powershell
# 方式一：改用 npm.cmd（推荐，不修改系统策略）
npm.cmd install
npm.cmd run dev:mp-weixin

# 方式二：允许当前用户运行本地脚本
Set-ExecutionPolicy -Scope CurrentUser RemoteSigned
```

### `npm install` 报找不到 `package.json`

前端工程在 `frontend/` 子目录，命令必须在其中执行：

```powershell
cd frontend
npm.cmd install
```

## 已知限制与偏差

1. **Node 版本**：依赖锁定的 uni-app 发布版要求 Node ≥22.12.0；设计文档写的 Node 20 不再满足。
2. **H5 预览工具**：为视觉冒烟增加了 `@dcloudio/uni-h5` 与 local profile 下的 CORS 配置；H5 不是首版支持端。
3. **图片**：不内置菜谱图片；支持在添加/编辑菜品时拍照或从相册上传封面，图片缺失时前端显示菜名首字。
4. **TDesign 组件**：实际使用 `t-button`、`t-tag`、`t-cell`、`t-dialog`、`t-search`、`t-stepper`、`t-textarea`、`t-date-time-picker`；分类切换使用自定义 chip（避免 `t-tabs` 在 uni-app 下的面板限制），清单勾选使用自定义圆形勾选（避免 `t-checkbox` block 布局在窄屏下遮挡文字）。
5. **真机未完整验收**：已配置 AppID，但真机扫码需要小程序体验成员权限，提审尚未执行；本地 mock 登录仅 `local` profile 生效，生产启动强制校验。
6. **单账号演示**：开发环境默认 mock `user-a`；双人流程已由后端 E2E 覆盖（A/B 两个 mock 账号），前端双账号需改 `VITE_MOCK_CODE` 或用真实微信账号。
7. 多空间、菜品步骤编辑的批量操作、订阅消息等仍不在当前范围；退出空间与移除成员已支持。菜谱支持从食材库/冰箱选择、直接新增食材和上传封面。

## 架构图与 ER 图

验收用图示由 `scripts/gen_diagrams.py` 生成（PNG @2x + SVG），说明与表清单见 [docs/08-diagrams.md](docs/08-diagrams.md)：

- [系统架构图](docs/diagrams/architecture.png)（[SVG](docs/diagrams/architecture.svg)）
- [软件架构图（分层与包依赖）](docs/diagrams/software-architecture.png)（[SVG](docs/diagrams/software-architecture.svg)）
- [ER 图 · 核心业务域（13 张表）](docs/diagrams/er-core.png)（[SVG](docs/diagrams/er-core.svg)）
- [ER 图 · 激励域（11 张表）](docs/diagrams/er-wallet.png)（[SVG](docs/diagrams/er-wallet.svg)）

重新生成：`python scripts/gen_diagrams.py`。

交付文档（按验收目录组织）：

- [产品需求文档（PRD）](docs/delivery/01-产品设计/产品需求文档.md)
- [功能清单（xlsx）](docs/delivery/01-产品设计/功能清单.xlsx)
- [业务流程图](docs/delivery/01-产品设计/业务流程图.png)
- [系统架构设计（图示文档）](docs/delivery/03-系统设计/系统架构设计.md)
- [部署说明](DEPLOYMENT.md)
- [环境配置说明](docs/delivery/环境配置说明.md)

## 交付说明

分阶段验收矩阵、测试命令与实测结果、与设计文档的逐项对照见 [docs/06-delivery.md](docs/06-delivery.md)。

## License

MIT License，详见 [LICENSE](LICENSE)。
