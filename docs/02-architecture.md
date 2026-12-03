# 技术架构 · 「今晚吃什么」MVP

> 版本：v1.0　　日期：2026-10-23　　状态：已实现（设计基线）
>
> **变更（2026-10-30）：已移除预置菜谱和 `is_preset`，所有菜谱都属于空间；本文涉及预置菜谱的历史设计仅作背景，以 [06-delivery.md](06-delivery.md) 和当前代码为准。**

## 1. 技术选型

| 层 | 选型 | 版本 | 说明 |
| --- | --- | --- | --- |
| 客户端框架 | uni-app | Vue 3 / Vite | CLI 创建，编译目标仅 `mp-weixin` |
| 客户端语言 | JavaScript | ES2020 | Vue 3 `<script setup>`，不引入 TypeScript |
| UI 组件 | TDesign UniApp | 1.x（`@tdesign/uniapp`） | TDesign Miniprogram 的 uni-app 适配版，easycom 引入 |
| 小程序基础库 | 微信基础库 | 3.x | 只适配微信小程序，不承诺 H5/App |
| 运行时 | Java | 17 (LTS) | Spring Boot 3 最低要求 17 |
| 框架 | Spring Boot | 3.3.x | Web + Validation |
| ORM | MyBatis-Plus | 3.5.7（`mybatis-plus-spring-boot3-starter`） | 单表 CRUD + 分页；复杂查询写 XML |
| 数据库 | MySQL | 8.0.30+ | InnoDB、utf8mb4、CHECK 约束 |
| 鉴权 | JWT (HS256) | jjwt 0.12.6 | 无状态，不引入 Redis/Session |
| 后端构建 | Maven | 3.9+ | 单模块 |
| 前端构建 | npm + Node.js | Node 20 LTS / npm 10 | `npm run dev:mp-weixin` / `build:mp-weixin` |
| 微信接口 | Spring `RestClient` | 随 Boot | 不额外引入 HTTP 客户端 |
| 测试 | JUnit 5 + MockMvc | 随 Boot | 单元 + 接口集成 |
| 视觉风格 | 暖米白 + 鼠尾草绿 |  |  |

### 1.1 明确不引入

Redis、RabbitMQ/Kafka、Nacos、Spring Cloud、XXL-Job、Elasticsearch、MinIO、Swagger/springdoc、MapStruct、Hutool、Lombok 之外的代码生成器；前端除 TDesign UniApp 外的 UI 组件库、Pinia、axios、Taro、uView、Vant；首版不做 H5/App 多端适配。

### 1.2 依赖清单（P0 即固定）

后端：

```xml
spring-boot-starter-web
spring-boot-starter-validation
mybatis-plus-spring-boot3-starter
mysql-connector-j            <!-- runtime -->
lombok                       <!-- provided -->
jjwt-api / jjwt-impl / jjwt-jackson  <!-- 0.12.6 -->
spring-boot-starter-test     <!-- test -->
```

前端：

```text
由 uni-app Vue 3 + Vite 官方模板生成，固定增加：
- @tdesign/uniapp ^1.0.0
- vue ^3.5
- @dcloudio/* 全部使用模板生成时的同一版本
```

> uni-app 相关包必须使用同一版本；P0 用官方 Vue3/Vite 模板生成后锁定 `package-lock.json`。

> 说明：
> 1. JWT 是登录态的唯一实现方式；若你希望零第三方安全库，可改为「随机 token + `user_token` 表」，但会多一张表与一次查询。默认采用 JWT。
> 2. **TDesign 使用官方 uni-app 适配包 `@tdesign/uniapp`，不直接依赖原生 `tdesign-miniprogram`**。原生包是 WXML 自定义组件，放进 uni-app 需要 `wxcomponents`、事件与样式隔离适配，维护成本高；官方适配版 props、样式、插槽与 TDesign Miniprogram 对齐，事件参数按适配版简化，微信小程序端受支持。
> 3. 参考：[TDesign UniApp 文档](https://tdesign.tencent.com/uniapp/overview)、[@tdesign/uniapp](https://www.npmjs.com/package/@tdesign/uniapp)、[tdesign-miniprogram 仓库](https://github.com/Tencent/tdesign-miniprogram)。

## 2. 总体架构

```mermaid
flowchart LR
  MP[uni-app Vue 3<br/>TDesign UniApp] -->|HTTPS + JSON<br/>Authorization: Bearer| NG[Nginx / TLS]
  NG --> APP[Spring Boot 3<br/>单体应用]
  APP --> C[Controller<br/>校验 / 响应]
  C --> S[Service<br/>用例 / 事务 / 权限]
  S --> D[Domain<br/>数量合并 / 状态机]
  S --> M[MyBatis-Plus Mapper]
  M --> DB[(MySQL 8<br/>dinner_plan)]
  APP -->|code2Session| WX[微信开放接口]
```

**部署形态**：1 个 Spring Boot 进程 + 1 个 MySQL 实例 + Nginx。无状态应用，可单机；后续要扩容时 JWT 天然支持多实例（但本期不做）。

## 3. 后端工程结构

> 工程根目录即当前 workspace 根目录；P0 直接在根下创建以下内容，不再套一层 `dinner-plan/`。

```text
<workspace 根目录>/
├─ pom.xml
├─ db/
│  ├─ schema.sql                 # 10 张表 DDL
│  └─ seed.sql                   # 食材 + 预置菜谱
├─ docs/                         # 本阶段 5 份文档
├─ api-test/
│  └─ main-flow.http
├─ src/main/java/com/dinnerplan/
│  ├─ DinnerPlanApplication.java
│  ├─ common/
│  │  ├─ api/        ApiResponse, PageResult
│  │  ├─ error/      ErrorCode, BizException, GlobalExceptionHandler
│  │  ├─ constant/   Limits, UnitType
│  │  └─ util/       InviteCodeGenerator, DateTimeUtils
│  ├─ config/        MybatisPlusConfig, JacksonConfig, WebMvcConfig,
│  │                 JwtProperties, WxProperties
│  ├─ health/        HealthController（公开）
│  ├─ auth/          AuthController, AuthService, JwtService,
│  │                 WxApiClient, AuthInterceptor, UserContext, LoginUser
│  ├─ user/          AppUser, AppUserMapper, UserController, UserService
│  ├─ space/         CoupleSpace, CoupleSpaceMember, 两个 Mapper,
│  │                 SpaceController, SpaceService, dto/
│  ├─ ingredient/    Ingredient, IngredientMapper, IngredientController, ...
│  ├─ recipe/        Recipe, RecipeIngredient, Mapper, Controller, Service,
│  │                 dto/, vo/
│  ├─ mealplan/      MealPlan, MealPlanItem, Mapper, Controller, Service,
│  │                 dto/, vo/
│  └─ shopping/      ShoppingList, ShoppingListItem, Mapper, Controller,
│                    ShoppingListService, QuantityAggregator, dto/, vo/
├─ src/main/resources/
│  ├─ application.yml
│  ├─ application-local.yml
│  ├─ application-prod.yml
│  └─ mapper/        RecipeMapper.xml, MealPlanMapper.xml, ShoppingMapper.xml
├─ src/test/java/com/dinnerplan/...
└─ frontend/          # uni-app + TDesign，见第 10 节
```

> 当前后端按业务功能分包；每个功能内部统一使用 `controller / service / mapper / dto / vo / model` 子包，数据库实体统一放在 `model`。

### 3.1 分层职责

| 层 | 职责 | 禁止 |
| --- | --- | --- |
| Controller | 接参、Bean Validation、调用 Service、包 `ApiResponse` | 写业务、直接调 Mapper、拼 SQL |
| Service | 用例编排、空间权限、事务边界、状态流转 | 返回 Entity 给 Controller |
| Domain | 纯计算：数量缩放/合并/取整、邀请码、状态判断 | 依赖 Spring/DB |
| Mapper | 数据访问；单表用 `BaseMapper`，联表用 XML | 在 SQL 中做权限判断以外的业务 |
| DTO/VO | 请求/响应模型，字段与接口文档一一对应 | 暴露 Entity、`openid`、`session_key` |

`QuantityAggregator` 设计为无状态纯类，输入 `MealPlan + List<RecipeWithIngredients>`，输出 `Map<ingredientId, MergedIngredient>`，便于单元测试覆盖所有取整/合并场景。

## 4. 关键链路

### 4.1 登录

```mermaid
sequenceDiagram
  participant MP as uni-app
  participant API as AuthController
  participant WX as 微信 code2Session
  participant DB as MySQL
  MP->>MP: uni.login() 取 code
  MP->>API: POST /v1/auth/login {code}
  API->>WX: appid + secret + code
  WX-->>API: openid / session_key
  API->>DB: select by openid, 无则 insert
  API->>DB: 查询成员关系得 spaceId
  API-->>MP: JWT + user + spaceId
  MP->>MP: storage 保存 token
```

- `session_key` 只在内存中使用/丢弃，不落库、不返回。
- `openid` 不返回前端。
- JWT payload 仅 `sub=userId`、`iat`、`exp`。

### 4.2 生成采购清单

```mermaid
sequenceDiagram
  participant MP as uni-app
  participant S as ShoppingListService
  participant DB as MySQL
  MP->>S: POST /v1/meal-plans/{id}/shopping-list
  S->>DB: SELECT meal_plan ... FOR UPDATE
  S->>S: 校验 space_id / status=CONFIRMED
  S->>DB: 查计划菜品 + 配方 + 食材
  S->>S: QuantityAggregator 合并/缩放/取整
  S->>DB: upsert shopping_list (unique plan_id)
  S->>DB: upsert items (unique list_id+ingredient_id)
  S->>DB: 删除已不需要的 items
  S->>DB: 重算清单汇总与状态
  S-->>MP: 清单详情
```

## 5. 鉴权设计

| 项 | 方案 |
| --- | --- |
| 登录凭证 | 微信 `code`（5 分钟有效、一次性） |
| 会话 | JWT HS256，`sub = userId`，有效期 7 天 |
| 传输 | `Authorization: Bearer <token>` |
| 校验 | `AuthInterceptor` 解析并验签，写入 `UserContext`（ThreadLocal） |
| 清理 | `afterCompletion` 必须 `UserContext.clear()`，避免线程池串号 |
| 放行 | `/v1/auth/login`、`/v1/health`、`/error` |
| 登出 | 前端删除本地 token；服务端无状态，不提供登出接口 |
| 401 | 返回 `40101`；前端清 token 后重新 `uni.login` 并重试一次 |
| 密钥 | `APP_JWT_SECRET` 环境变量，≥ 32 字节；生产无默认值，启动校验 |

**安全边界**：JWT 只证明「是谁」，不证明「属于哪个空间」。空间归属每次请求由数据库成员关系推导，避免 token 中的空间信息过期或被篡改。

## 6. 数据权限设计

1. Controller 不接收 `spaceId`；所有空间参数由 `SpaceService.requireSpaceId(userId)` 得到。
2. 所有空间数据查询显式带 `space_id = ?`；按 ID 查询使用 `WHERE id = ? AND space_id = ?`。
3. 跨空间访问统一返回 `40401`（不暴露资源是否存在）。
4. 预置菜谱 `space_id IS NULL` 对所有空间成员可读；自建菜谱仅本空间可见。
5. 写操作使用「条件更新」：`WHERE id=? AND space_id=? AND status=? AND version=?`，受影响行数为 0 时再判断具体原因。
6. **不使用** MyBatis-Plus 多租户拦截器：预置数据、字典表与空间数据混合，隐式拼接 SQL 难以审计；MVP 表少，显式条件更可控。

空间解析 SQL（每次请求一次，`uk_csm_user` 命中）：

```sql
SELECT m.space_id, m.member_role
FROM couple_space_member m
WHERE m.user_id = ?;
```

## 7. 事务、并发与幂等

### 7.1 事务边界

| 用例 | 事务内容 |
| --- | --- |
| 创建空间 | insert space → insert member → 更新 member_count |
| 加入空间 | 条件更新 member_count → insert member（唯一键兜底） |
| 创建计划 | insert plan → insert items（唯一键兜底） |
| 修改计划 | 条件更新 plan（version）→ delete items → insert items |
| 确认/撤回/完成 | 条件更新 plan 状态 + 时间戳；完成时同时更新清单为 DONE |
| 生成清单 | 锁计划 → 计算 → upsert list → upsert items → 删除多余项 |
| 勾选清单项 | 更新 item → 重算 list 状态 |

`@Transactional(rollbackFor = Exception.class)`，禁止在事务内调用外部微信接口。

### 7.2 并发控制

| 场景 | 手段 |
| --- | --- |
| 两人同时加入最后空位 | `UPDATE couple_space SET member_count=member_count+1 WHERE id=? AND member_count<2` + `UNIQUE(user_id)` |
| 两人同时改计划 | 乐观锁 `version`；失败返回 40904 并带最新 version |
| 两人同时生成清单 | `SELECT ... FOR UPDATE` 锁计划行，串行化；唯一键兜底 |
| 两人同时勾选同一项 | 最后写入生效（清单项无 version） |
| 同一天创建两份计划 | `UNIQUE(space_id, plan_date)` |

> 事务隔离级别使用 MySQL 默认 `REPEATABLE READ`；所有并发正确性依赖行锁 + 唯一键，不依赖应用层「先查后写」。

### 7.3 幂等策略

| 操作 | 幂等方式 |
| --- | --- |
| 生成清单 | `UNIQUE(shopping_list.plan_id)` + upsert；重复调用结果一致 |
| 清单项 | `UNIQUE(list_id, ingredient_id)` + upsert，只更新数量/单位，不覆盖状态 |
| 创建计划 | 自然键 `(space_id, plan_date)` 唯一；重复创建返回 40905 + 已有 planId |
| 登录 | `openid` 唯一，重复登录复用用户 |
| 微信回调 | 本期无回调 |

**不做** HTTP `Idempotency-Key` 头：MVP 客户端只有小程序，数据库唯一键已能覆盖重试与双击。

### 7.4 清单过期（stale）

- `shopping_list.plan_version` 记录生成时的计划 version。
- 仅当计划 `status = CONFIRMED` 且 `plan_version <> plan.version` 时，`stale = true`。
- 计划完成（COMPLETED）或撤回（DRAFT）期间不提示过期；重新确认后自然触发。

## 8. 错误处理与响应

### 8.1 统一响应

```json
{
  "code": 0,
  "message": "ok",
  "data": {},
  "requestId": "b1f0c2...",
  "timestamp": "2026-10-23 20:00:00"
}
```

- 成功 HTTP 200，`code = 0`（创建资源也返回 200，不细分 201）。
- 失败使用语义化 HTTP 状态 + 业务 `code`；`data` 可携带上下文（如最新 version、已有 planId）。
- 字段始终输出，`null` 不省略，避免前端 `undefined` 分支。

### 8.2 异常链路

- `BizException(ErrorCode, message, data)` → `GlobalExceptionHandler` 映射 HTTP 状态。
- `MethodArgumentNotValidException` → 40001，`data` 为字段错误列表。
- `DuplicateKeyException` → 按约束名映射 40905 / 40902 / 40901，兜底 40903。
- 其他异常 → 50000，记录 error 日志与 requestId，不返回堆栈。
- 404 未匹配路由也走统一 JSON：配置 `spring.mvc.throw-exception-if-no-handler-found=true` 与 `spring.web.resources.add-mappings=false`，并处理 `NoHandlerFoundException`。

### 8.3 日志

- `RequestIdFilter`：读取 `X-Request-Id`，没有则生成 UUID；写入 MDC 与响应头。
- 关键日志：登录失败原因（不含 code）、生成清单（planId、itemCount、耗时）、状态流转（planId、from、to）。
- 开发环境打印 SQL；生产关闭 `StdOutImpl`，仅慢查询/错误。
- 禁止打印 token、openid、session_key、微信 secret。

## 9. 配置

`application.yml` 关键项：

```yaml
server:
  port: 8080
  servlet:
    context-path: /api

spring:
  application:
    name: dinner-plan
  datasource:
    url: jdbc:mysql://127.0.0.1:3306/dinner_plan?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
    username: ${DB_USER:dinner}
    password: ${DB_PASSWORD:dinner}
  jackson:
    time-zone: Asia/Shanghai
    date-format: yyyy-MM-dd HH:mm:ss

mybatis-plus:
  configuration:
    map-underscore-to-camel-case: true
  global-config:
    db-config:
      id-type: auto

app:
  jwt:
    secret: ${APP_JWT_SECRET}          # 生产必须注入，无默认值
    expire-seconds: 604800
  wx:
    app-id: ${WX_APP_ID:}
    app-secret: ${WX_APP_SECRET:}
    mock-enabled: false
```

`application.yml` **不设置默认 active profile**，避免生产误用本地配置；本地启动显式 `--spring.profiles.active=local`。`application-local.yml` 提供本地覆盖：

```yaml
spring:
  datasource:
    username: ${DB_USER:root}
    password: ${DB_PASSWORD:root}
mybatis-plus:
  configuration:
    log-impl: org.apache.ibatis.logging.stdout.StdOutImpl
app:
  jwt:
    secret: local-dev-secret-at-least-32-bytes-long
  wx:
    mock-enabled: true
```

生产必须通过环境变量提供 `APP_JWT_SECRET`、`DB_USER`、`DB_PASSWORD`、`WX_APP_ID`、`WX_APP_SECRET`，且 `mock-enabled=false`；启动时校验，生产 profile 下 `mock-enabled=true` 直接拒绝启动。

`JacksonConfig` 需显式注册 `JavaTimeModule` 并设置：

- `LocalDate` → `yyyy-MM-dd`
- `LocalDateTime` → `yyyy-MM-dd HH:mm:ss`
- `BigDecimal` → `WRITE_BIGDECIMAL_AS_PLAIN`（避免科学计数法）
- 时区 `Asia/Shanghai`

`spring.jackson.date-format` 对 `LocalDateTime` 不生效，不能只靠 YAML。

### 9.1 前端配置

`frontend/src/config.js`：

```js
const BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://127.0.0.1:8080/api/v1'
export default { BASE_URL }
```

- `frontend/.env.development`：`VITE_API_BASE_URL=http://127.0.0.1:8080/api/v1`
- `frontend/.env.production`：`VITE_API_BASE_URL=https://<域名>/api/v1`
- `frontend/src/manifest.json`：填小程序 AppID（本地 mock 可留空，用测试号/开发者工具）。
- `frontend/src/pages.json`：页面路由、原生 tabBar、TDesign easycom。

## 10. 前端结构（uni-app + TDesign）

```text
frontend/
├─ package.json
├─ vite.config.js
├─ src/
│  ├─ main.js                 # 引入 TDesign 主题、挂载应用
│  ├─ App.vue                 # 全局样式/启动登录
│  ├─ pages.json              # 路由、tabBar、easycom
│  ├─ manifest.json           # appid、mp-weixin 配置
│  ├─ uni.scss
│  ├─ config.js               # API baseUrl（dev/prod）
│  ├─ styles/theme.css        # TDesign CSS 变量覆盖
│  ├─ utils/
│  │  ├─ request.js           # uni.request 封装、token、401 重登录
│  │  ├─ auth.js              # uni.login + 登录态
│  │  ├─ format.js            # 日期、数量、状态文案
│  │  ├─ feedback.js          # 轻提示/确认弹窗
│  │  └─ constants.js         # 枚举中文映射
│  ├─ store/
│  │  └─ user.js              # reactive 单例：user / space / token
│  ├─ components/
│  │  ├─ dish-card/
│  │  └─ empty-state/
│  ├─ static/
│  │  ├─ tabbar/              # 原生 tabBar 图标
│  │  └─ recipes/             # 菜谱图，DB 存 /static/recipes/xxx.jpg
│  └─ pages/
│     ├─ home/index.vue       # tab1 今日晚餐
│     ├─ recipes/index.vue    # tab2 选菜
│     ├─ space/index.vue      # tab3 我们（空间/邀请/历史入口）
│     ├─ recipe-detail/index.vue
│     ├─ plan/index.vue       # 菜单确认与编辑
│     ├─ shopping/index.vue   # 采购清单
│     └─ history/index.vue
└─ dist/                      # 编译产物，加入 .gitignore
```

- 开发：`npm run dev:mp-weixin` → 微信开发者工具导入 `frontend/dist/dev/mp-weixin`。
- 构建：`npm run build:mp-weixin` → `frontend/dist/build/mp-weixin`。
- H5/App 端不在首版验收范围；代码不刻意使用 DOM/浏览器 API，但不承诺多端兼容。

### 10.1 页面职责

| 页面 | 主要接口 | TDesign 组件（建议） | 说明 |
| --- | --- | --- | --- |
| home | `GET /meal-plans?from&to`、`GET /recipes/recommend` | `t-cell` `t-tag` `t-button` `t-skeleton` `t-empty` | 今日计划卡片、随机推荐、去选菜 |
| recipes | `GET /recipes`、`GET /ingredients` | `t-search` `t-tabs` `t-tab-panel` `t-image` `t-tag` | 分类 tab、搜索、加入菜单（本地暂存） |
| recipe-detail | `GET /recipes/{id}` | `t-tag` `t-cell` `t-divider` `t-button` | 配方、时长、加入菜单 |
| plan | `POST/PUT /meal-plans`、`confirm`、`reopen`、`complete` | `t-date-time-picker` `t-stepper` `t-textarea` `t-dialog` `t-button` | 人数、菜品排序删除、备注、状态操作 |
| shopping | `POST /meal-plans/{id}/shopping-list`、`GET /shopping-lists/{id}`、`PATCH item` | `t-checkbox` `t-cell` `t-tag` `t-empty` `t-dialog` | 分组、勾选、已有、重新生成提示 |
| space | `GET /users/me`、`POST /spaces`、`POST /spaces/join`、`GET /spaces/current` | `t-cell` `t-button` `t-dialog` | 创建/加入/邀请码/成员 |
| history | `GET /meal-plans?status=COMPLETED` | `t-cell` `t-tag` `t-empty` | 历史列表 |

### 10.2 前端约定

- Vue 3 `<script setup>` + JavaScript；页面生命周期用 `onLoad` / `onShow`，不直接操作 DOM。
- **不引入 Pinia**：`store/user.js` 用 `reactive` 暴露 `user`、`space`、`token` 与登录/登出方法；页面 `onShow` 重新拉取数据。
- **网络**：`utils/request.js` 封装 `uni.request`，统一 baseUrl、token、10s 超时、错误 toast；`40101` 时清 token，调用一次 `uni.login` 后重试原请求（并发请求用单例 Promise 防重复登录）。
- **存储**：`uni.setStorageSync` / `uni.getStorageSync`；选菜页已选菜品先本地暂存，进入 plan 页再提交。
- **导航**：tabBar 使用 `pages.json` 原生 tabBar；详情/清单用 `uni.navigateTo`，参数通过 URL query + `onLoad(options)`。
- **TDesign 引入**：`main.js` 引入 `@tdesign/uniapp/theme.css`；`pages.json` 配 easycom：

```json
{
  "easycom": {
    "autoscan": true,
    "custom": {
      "^t-(.*)": "@tdesign/uniapp/$1/$1.vue"
    }
  }
}
```

- **主题**：`styles/theme.css` 中通过 CSS 变量覆盖 `--td-brand-color` 等；不直接改组件源码。
- **TDesign 事件差异**：`@tdesign/uniapp` 的事件参数**不再包一层 `detail`**。例如原生 TDesign 的 `e.detail.value`，在 uni-app 中取 `e.value`；页面事件处理需按适配版文档写。
- **样式**：页面/组件样式使用 `scoped`；覆盖 TDesign 内部节点用 `t-class`，不要用 `::v-deep` 硬穿；外部样式类在 uni-app 下不等同原生 `externalClasses`。
- **反馈**：轻提示统一封装 `utils/feedback.js`（内部用 `uni.showToast` 保证稳定）；确认弹窗/选择层用 TDesign `t-dialog` / `t-popup`。
- 开发环境在微信开发者工具勾选「不校验合法域名」；真机必须 HTTPS 且域名已备案。

### 10.3 为什么用 `@tdesign/uniapp` 而不是直接装 `tdesign-miniprogram`

1. `tdesign-miniprogram` 是**原生微信小程序自定义组件**（WXML/WXSS/JS）。uni-app 虽可通过 `wxcomponents` 引入原生组件，但要处理组件注册、事件、样式隔离、`externalClasses` 等差异，后续升级容易踩坑。
2. `@tdesign/uniapp` 是 TDesign 官方仓库维护的 uni-app 适配版，组件 props、CSS 变量、插槽与 TDesign Miniprogram 对齐，支持 Vue 2/3 和微信小程序；本方案固定用 Vue 3 + `@tdesign/uniapp` 1.x。事件参数按适配版简化（无 `detail` 层），以适配版文档为准。
3. 适配版有自己的版本节奏，**不保证与 `tdesign-miniprogram` 版本号一致**；以 `@tdesign/uniapp` 文档为准，不混用两套组件。
4. **P0 必须做组件冒烟**：至少验证 `t-button`、`t-cell`、`t-tag`、`t-dialog`、`t-checkbox` 在微信开发者工具中正常渲染、事件可触发、主题色生效。若某个组件阻塞，优先用 uni-app 基础组件替代该页局部，而不是引入第二套 UI 库。

> 参考：[TDesign UniApp 文档](https://tdesign.tencent.com/uniapp/overview) · [@tdesign/uniapp](https://www.npmjs.com/package/@tdesign/uniapp)

## 11. 部署与环境

| 环境 | 用途 | 说明 |
| --- | --- | --- |
| local | 本机开发 | MySQL 本机；mock 登录可开；开发者工具导入 `frontend/dist/dev/mp-weixin`，不校验域名 |
| prod | 小程序体验版/正式版 | 后端 HTTPS 域名、备案；前端 `build:mp-weixin` 后由开发者工具上传 |

- 后端构建：`mvn clean package -DskipTests` → `java -jar target/dinner-plan-*.jar --spring.profiles.active=prod`。
- 前端开发：`cd frontend && npm install && npm run dev:mp-weixin`；开发者工具导入 `frontend/dist/dev/mp-weixin`。
- 前端构建：`cd frontend && npm ci && npm run build:mp-weixin`；产物 `frontend/dist/build/mp-weixin`，用微信开发者工具上传。
- `frontend/src/manifest.json` 填小程序 AppID；`pages.json` 配页面与原生 tabBar。
- 进程托管：systemd（或你现有的进程管理）；JVM `-Xms256m -Xmx512m` 起步。
- Nginx：TLS 终止，反向代理 `127.0.0.1:8080`，保留 `X-Request-Id`。
- 数据库：同机或内网；每日 `mysqldump`，保留 7 天；上线前执行 `schema.sql`、`seed.sql`。
- 微信要求：request 域名必须是 HTTPS、不能带端口、需 ICP 备案；审核类目按「生活服务/工具」准备。

## 12. 测试策略

| 层 | 方式 | 覆盖重点 |
| --- | --- | --- |
| 单元 | JUnit 5，无 Spring | 数量缩放/合并/取整、邀请码、状态流转判断、stale 计算 |
| 集成 | `@SpringBootTest` + MockMvc，独立 MySQL 库 `dinner_plan_test` | 登录、空间上限、权限、计划 CRUD、清单幂等 |
| 接口手测 | curl / `.http` 文件 | 每阶段验收脚本 |
| 前端构建 | `npm run build:mp-weixin` | 编译通过、无缺失 TDesign 组件、无模板语法错误 |
| 前端手测 | 微信开发者工具 + 真机 | TDesign 渲染/事件、主流程、空态、错误提示、并发刷新 |

- 集成测试使用真实 MySQL（事务回滚 + 每类测试独立种子），**不用 H2**：DDL 的 CHECK、`ON DUPLICATE KEY`、排序规则与 MySQL 行为差异大。
- 前端 TDesign 冒烟在 P0 完成；后续每阶段至少跑一次 `build:mp-weixin`，避免只在开发模式可用。
- 每次交付会附「实际执行了哪些测试、结果如何」；未执行的明确标注，不伪造通过。

## 13. 技术风险

| 风险 | 影响 | 缓解 |
| --- | --- | --- |
| 无 AppID / 无 HTTPS 域名 | 无法真机联调、无法提审 | P1 前确认；本地 mock + 开发者工具 |
| 生产误开 mock 登录 | 严重安全问题 | 启动时校验 profile 与开关，生产为 true 直接失败 |
| MySQL 版本低于 8.0.30 | CHECK/排序规则不兼容 | P0 启动时校验版本，文档写明 |
| TDesign UniApp 1.x 组件差异/缺陷 | 某页面组件不可用或样式错位 | P0 冒烟 5 个核心组件；锁定版本；局部回退 uni-app 基础组件，不混用第二套 UI 库 |
| uni-app 编译差异（事件/样式隔离） | 事件参数取错、样式覆盖失败 | 统一按 `@tdesign/uniapp` 文档：事件无 `.detail`、样式 `scoped`、覆盖用 `t-class` |
| 两人并发写计划 | 覆盖丢失 | 乐观锁 + 40904 + 前端刷新 |
| 邀请码被枚举 | 陌生人加入空间 | 6 位 32 进制 ≈ 10.7 亿组合；后续可加过期/刷新 |
| 清单数量取整争议 | 用户觉得买少了 | 计数单位向上取整，规则在文档与 UI 提示 |
| 菜谱图片版权 | 提审/合规风险 | 使用自制图或明确授权图 |
