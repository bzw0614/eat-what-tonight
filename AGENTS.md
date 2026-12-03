# AGENTS.md

> 本文件是「今晚吃什么」仓库的工程规范与 AI/开发者协作边界。
> 所有代码、数据库、文档和提交都必须遵守本文件。
> 最后更新：2026-11-07。

---

## 1. 项目定位

「今晚吃什么」是面向两人的晚餐计划小程序：

- 一个空间最多两个人
- 用户自己维护食材、菜谱分类和菜谱
- 从菜谱选菜、定菜单、生成采购清单
- 冰箱管理现有食材、临期提醒和菜谱推荐

### 当前技术栈

| 层 | 选型 |
| --- | --- |
| 后端 | Java 17、Spring Boot 3.3.5、MyBatis-Plus 3.5.7 |
| 数据库 | MySQL 8.0.30+ |
| 缓存/限流 | Redis 7（可选，故障自动回源） |
| 鉴权 | JWT HS256，7 天有效 |
| 前端 | uni-app Vue 3 + Vite、TDesign UniApp、微信小程序 |
| 测试 | JUnit 5、Python 标准库 E2E |

### 当前非目标

不要在未确认的情况下引入：

- 微服务、API Gateway
- Kafka、RabbitMQ
- RocketMQ 仅限通知/异步事件，不得把积分、卡券核心事务异步化
- Elasticsearch
- Nacos / Apollo
- Seata、ShardingSphere
- 多空间（一个用户同时属于多个空间并切换）
- 冰箱批次表
- 食材图片、多图上传、图片裁剪
- 新的运行时前端依赖

目前项目是单体 + 单 MySQL + 可选 Redis，不要为了“架构感”增加中间件。

---

## 2. 目录与职责

```text
.
├─ src/main/java/com/dinnerplan/      后端，按业务功能分包
│  ├─ auth/ user/ space/
│  ├─ ingredient/ recipe/ mealplan/ shopping/ fridge/
│  ├─ common/ config/ health/
│  └─ 每个功能：controller / service / mapper / dto / vo / model
├─ src/main/resources/
│  ├─ mapper/                          复杂 SQL
│  ├─ application.yml                  本地/基础配置，禁止提交
│  └─ application-test.yml             测试配置，可提交
├─ db/
│  └─ init.sql                         最终初始化：22 张表和默认积分/卡券数据
├─ frontend/src/
│  ├─ pages/                           11 个页面
│  ├─ components/                      复用组件
│  ├─ utils/                           请求、常量、选择、反馈
│  ├─ store/                           用户与空间状态
│  └─ styles/theme.css
├─ scripts/
│  ├─ smoke_test.py                    真实 HTTP E2E
│  └─ gen_assets.py                    tabBar 图标生成
└─ docs/                               设计、API、交付文档
```

### 后端分层规则

- 新代码必须放到对应业务功能包内。
- 新功能按 `controller / service / mapper / dto / vo / model` 分层。
- 数据库实体统一放 `model`，不要放 `entity`。
- 复杂 SQL 放 `src/main/resources/mapper/*.xml`。
- 简单单表查询可用 MyBatis-Plus Wrapper。
- 跨功能优先调用对方 `Service`，不要继续扩散跨功能 Mapper 依赖。
- `common` 只放真正通用的能力，不要塞业务逻辑。

---

## 3. 数据模型边界

### 必须保持的约束

- `ingredient` 是空间级数据：
  - `UNIQUE(space_id, name)`
  - 新空间创建时由 `IngredientDefaults` 初始化 21 种默认食材
- `recipe.category_id` 指向 `recipe_category.id`
  - 通过 `(space_id, category_id)` 复合外键保证分类属于同一空间
- `fridge_item` 一种食材在当前 MVP 中只有一行：
  - `UNIQUE(space_id, ingredient_id)`
  - `zone` 为 `REFRIGERATED` / `FROZEN`
  - 同一食材只能移动存放区，不能同时在冷藏和冷冻各有一行
- `meal_plan` 使用 `version` 乐观锁
- `shopping_list` 使用 `plan_version` 判断 stale
- 所有空间数据必须通过当前登录用户的 `space_id` 过滤
- 跨空间访问统一返回 `40401`

### 数据库修改规则

1. 新装环境只执行 `db/init.sql`。
2. 已有环境不要执行 `db/init.sql`；结构变更必须新增独立迁移脚本并先备份。
3. 迁移文件不要硬编码 `USE dinner_plan`，由命令行 `-D` 指定数据库。
4. 迁移必须可重复说明执行顺序，并在 `README.md` 记录。
5. 不允许执行：
   - `DROP DATABASE`
   - `TRUNCATE`
   - 无 `WHERE` 的 `DELETE`
   - 未经确认修改云端 RDS 结构或数据
6. 破坏性数据测试必须使用隔离空间或 `dinner_plan_test`，不能清空用户数据。
7. 修改字段必须同步：
   - `db/init.sql`
   - 迁移文件（如已有环境需要变更）
   - Java `model`
   - DTO / VO
   - Mapper XML / Service
   - 文档
   - smoke 或单元测试

### 当前初始化方式

```powershell
mysql -u root -p < db\init.sql
```

`init.sql` 包含 22 张表、积分规则、连续奖励和 8 种默认卡券。已有数据库禁止重复执行。

---

## 4. 后端编码规范

### 基本风格

- Java 17
- 4 空格缩进
- 构造器注入，统一使用 Lombok `@RequiredArgsConstructor`
- 禁止字段注入 `@Autowired`
- 禁止无意义 `Optional` 包装
- 对外 DTO 使用 `jakarta.validation` 注解
- 用户可见错误信息使用中文
- JSON 字段使用 camelCase

### Service

- 多表写入、状态变更必须加：
  ```java
  @Transactional(rollbackFor = Exception.class)
  ```
- 所有查询必须带 `space_id` 条件，除非是全局表。
- 资源不存在和跨空间统一抛 `BizException(ErrorCode.NOT_FOUND)`，返回 `40401`。
- 参数错误使用 `40001`。
- 不允许把数据库实体直接作为 API 响应，必须转换为 VO。

### 缓存

- Redis 只做加速，不是事实源。
- 缓存失败必须回源，不允许阻断业务。
- 写操作后使用 `deleteAfterCommit`，避免事务回滚产生脏缓存。
- 不缓存：
  - 晚餐计划
  - 采购清单
  - 清单勾选状态
- 新增缓存必须定义：
  - key 命名
  - TTL
  - 失效点
  - Redis 故障行为

### 限流

- Redis 固定窗口 + Lua
- Redis 故障时放行
- 新增限流必须使用已注册错误码 `42901`
- 不允许为了限流阻断登录主流程

### 错误码

只允许使用 `ErrorCode` 中已存在的错误码。

当前关键错误码：

```text
40001 参数错误
40101 未登录/过期
40102 微信登录失败
40401 不存在或无权访问
40402 邀请码无效
40403 未加入空间
40901 空间已满
40902 已在空间
40903 当前状态不允许
40904 版本冲突
40905 计划日期已存在
42901 请求过于频繁
50000 服务器内部错误
```

新增错误码必须同时更新：

- `ErrorCode.java`
- `docs/04-api.md`
- 前端处理逻辑（如需要）

---

## 5. 前端编码规范

### 技术约束

- Vue 3 `<script setup>`
- uni-app + TDesign UniApp
- 目标平台 `mp-weixin`
- H5 只用于本地视觉检查
- 不新增运行时依赖，除非明确批准
- 生产包目标：**小于 1MB**，当前约 0.62MB

### 请求与数据

- 所有请求走 `frontend/src/utils/request.js`
- 禁止页面内直接 `uni.request`
- 统一用 `handleError` / `toast` 处理错误
- 选择状态走 `utils/selection.js`
- 常量统一放 `utils/constants.js`，不要在页面重复硬编码分类/单位/存放区

### UI

- 尺寸使用 `rpx`
- 页面统一使用全局 `.page` / `.page-hero` / `.card` 样式
- 遵守暖米色 + 深绿的现有视觉系统
- 不为单个页面引入第二套设计语言
- 新增交互必须考虑：
  - 空状态
  - 加载状态
  - 错误状态
  - 小屏高度
  - 底部 TabBar 遮挡

### 页面

当前 11 个页面：

```text
今天 / 选菜 / 冰箱 / 我们 / 菜谱详情 /
添加菜品 / 分类管理 / 今晚菜单 / 采购清单 / 最近晚餐 / 爱的小金库
```

不要恢复独立食材管理页；食材通过冰箱页维护。

---

## 6. 测试与验收

### 后端

当前仓库不保留 `src/test` 测试类。发布前至少执行：

```powershell
mvn clean package -DskipTests
```

如后续恢复测试，测试 profile 不应依赖 Redis，且不得通过删除/跳过测试来“修复”失败。

### E2E

先启动后端：

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```

再运行：

```powershell
python scripts/smoke_test.py
```

要求：

- 当前 260 项全部通过
- 不允许硬编码历史食材 ID
- 食材通过名称映射 ID
- 新增接口、错误码、跨空间规则必须补 smoke

### 前端

```powershell
cd frontend
npm.cmd run build:mp-weixin
```

UI 改动还必须：

- 运行 `npm.cmd run dev:h5`
- 在 390×844 视口检查
- 至少检查 375×667 小屏
- 确认 TabBar 不遮挡操作按钮
- 确认空状态和长列表正常

### Definition of Done

一个改动完成必须同时满足：

- [ ] 代码已实现
- [ ] 后端打包通过
- [ ] smoke 通过
- [ ] 前端生产构建通过
- [ ] 数据库初始化/迁移同步
- [ ] 文档同步
- [ ] 没有提交任何密钥
- [ ] 没有破坏跨空间隔离
- [ ] 没有引入未批准依赖

---

## 7. 配置与密钥边界

### 禁止提交

```text
src/main/resources/application.yml
src/main/resources/application-my.yml
config/application-local.yml
config/application-my.yml
.env
任何包含真实数据库密码、JWT secret、微信 AppSecret 的文件
```

### 允许提交

```text
src/main/resources/application-test.yml
application-local.yml 中的非敏感默认值
.env.example
```

### 规则

- 生产配置通过环境变量注入：
  - `DB_URL`
  - `DB_USER`
  - `DB_PASSWORD`
  - `APP_JWT_SECRET`
  - `WX_APP_ID`
  - `WX_APP_SECRET`
  - `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD`
  - `APP_UPLOAD_DIR` / `APP_UPLOAD_PUBLIC_PREFIX`
- 不打印、复制、提交云端 RDS 地址和密码。
- 发现疑似密钥泄露时先停止提交，提示用户轮换。
- 不修改用户本地的 `application.yml` 敏感值。

---

## 8. Git 与提交

- 只提交用户要求提交的内容。
- 不自动 `git push`。
- 不执行 `git reset --hard`、`git checkout .` 或覆盖用户未提交改动。
- 不修改共享历史。
- 一个提交只做一类改动。
- 提交信息使用中文 Conventional Commits：

```text
feat(fridge): ...
feat(recipe): ...
fix(space): ...
refactor(db): ...
test/docs: ...
```

- 提交前检查：
  ```powershell
  git status --short
  git diff --cached
  ```
- `application.yml` 等敏感配置保持未提交。

---

## 9. AI/开发者操作边界

### 必须先确认

- 删除或覆盖用户数据
- 对云端数据库执行写操作
- 破坏性迁移
- 修改公开 API 契约
- 新增运行时依赖
- 大规模重构
- 提交/推送代码
- 修改部署配置

### 可以直接做

- 读取代码和文档
- 新增测试
- 修复明确的 bug
- 在不破坏契约的前提下优化 UI
- 新增向后兼容的迁移
- 更新文档
- 运行构建和测试

### 操作要求

1. 修改前先读目标文件，禁止凭记忆覆盖。
2. 中文文件禁止用 PowerShell `Set-Content` 整体重写，使用编辑工具，避免编码损坏。
3. 修改后必须实际运行相关验证，不能只说“应该可以”。
4. 发现配置、数据或 API 风险时先说明，再决定是否继续。
5. 不把临时截图、调试脚本、日志或 token 提交到仓库。
6. 测试数据使用隔离空间，不污染真实空间。
7. 不把 `spaceId` 作为客户端参数；始终由后端从登录用户解析。

---

## 10. 已知约束与设计决策

- 一个空间最多 2 人。
- 退出空间：成员退出只删除自己的成员关系；创建者退出会把剩余成员提升为创建者；最后一名成员退出时删除空间及全部数据（`SpacePurgeService` 按依赖顺序清理，避免 RESTRICT 外键阻塞）。
- 移除成员：仅创建者可移除对方且不能移除自己；移除后立即清缓存并轮换邀请码，旧码失效。
- 不预置菜谱；新空间只初始化 21 种默认食材。
- 菜谱分类是空间级，菜谱只引用当前空间的分类。
- 冰箱当前一种食材一行库存，不支持批次。
- 冰箱 `zone` 表示当前存放区，同一食材只能在冷藏或冷冻一处。
- 菜谱配方引用食材库，不要求食材当前在冰箱有库存。
- 菜品封面支持拍照/相册上传，存储为本地磁盘卷，Nginx 提供 `/uploads/` 静态访问。
- 上传图片会重新编码为 JPEG，数据库只保存 `/uploads/recipes/{spaceId}/...` 相对路径。
- 上传文件目录由 `APP_UPLOAD_DIR` 控制，Docker 中挂载到 `/data/uploads`。
- 添加菜品支持从食材库多选，也支持快速新增食材。
- 冰箱数量编辑使用“增加/减少本次变化量”，由前端计算最终绝对数量后提交。
- 选菜页分类栏固定，菜谱列表独立滚动。
- 撤回已确认菜单会删除已有采购清单，重新确认时再按需生成。
- 菜谱支持有序烹饪步骤，最多 20 步；编辑不传 `steps` 时保留原步骤。
- 已确认菜单可以物理删除并级联删除采购清单；已完成菜单归档不可删除。
- 确认菜单时可选择是否同时生成采购清单；关闭后计划页仍可手动生成。
- 采购清单生成幂等，失败必须回滚。
- 积分/卡券使用 MySQL 账本作为事实源；Redis bitmap 仅保存已确认连续劳动。
- 微信订阅消息只用于劳动确认、卡券接受/结算通知；用户拒绝授权时保留站内通知。
- 食材图片、多图上传、图片裁剪、多空间暂不做。

---

## 11. 常用命令

### 后端

```powershell
mvn clean test
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```

### 前端

```powershell
cd frontend
npm.cmd install
npm.cmd run dev:mp-weixin
npm.cmd run build:mp-weixin
npm.cmd run dev:h5
```

### 数据库

```powershell
mysql -u root -p < db\init.sql
```

### 健康检查

```powershell
curl.exe -s http://127.0.0.1:8080/api/v1/health
```

---

## 12. 提交前检查清单

```text
[ ] 改动范围清晰，没有顺手重构无关代码
[ ] 已读相关文件和现有实现
[ ] 数据库 init.sql 与迁移同步
[ ] 后端打包通过
[ ] smoke 通过
[ ] 前端生产构建通过
[ ] 视觉改动检查 390×844 和 375×667
[ ] 文档与错误码同步
[ ] 没提交 application.yml / 密钥
[ ] git status 只剩预期文件
```

如果规范与用户当次明确要求冲突，以用户当次要求为准，并在最终说明中注明偏离原因。
