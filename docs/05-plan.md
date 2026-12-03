# 开发计划 · 「今晚吃什么」MVP

> 历史计划文档。数据库最终初始化以 `db/init.sql` 为准。

> 版本：v1.0　　日期：2026-10-23　　状态：**P0–P5 已实现**
>
> **变更（2026-10-30）：已移除预置菜谱和 `is_preset`，所有菜谱都属于空间；本文涉及预置菜谱的历史设计仅作背景，以 [06-delivery.md](06-delivery.md) 和当前代码为准。**
>
> **当前进度：首版 MVP 已落地；后端 10 个自动化测试、138 项接口 E2E 检查通过；前端 `mp-weixin` 构建通过。验收记录见 [06-delivery.md](06-delivery.md)。**

## 1. 交付原则

1. 一次只交付一个可独立验收的模块，不做“半成品大礼包”。
2. 每阶段结束提供：变更文件清单、启动命令、**实际执行过的测试及输出**、未执行项、手工验收步骤。
3. 数据库字段、Entity、DTO、接口文档同步修改，不允许多套命名。
4. 不引入 MVP 之外的依赖；新增依赖必须说明理由。
5. 测试未跑就写“未执行”，不伪造通过结果。
6. 每阶段可回滚：DDL 与代码分开提交，种子数据幂等。

## 2. 阶段总览

| 阶段 | 模块 | 预估 | 依赖 | 演示形态 |
| --- | --- | --- | --- | --- |
| P0 | 后端骨架 + 数据库 + 前端脚手架 | 1–1.5 人日 | 无 | 健康检查、表与种子数据、TDesign 冒烟页 |
| P1 | 登录 + 双人空间 | 1.5 人日 | P0 | 两个账号创建/加入空间，第三个人失败 |
| P2 | 食材 + 菜谱 | 1.5 人日 | P1 | 选菜页浏览分类、查看配方 |
| P3 | 晚餐计划 | 2 人日 | P2 | 建菜单→确认→撤回→完成 |
| P4 | 采购清单 | 2.5 人日 | P3 | 生成合并清单、勾选、改菜单后保留状态 |
| P5 | 历史/推荐 + 联调 | 1.5–2 人日 | P4 | 真机完整主流程 + 历史 |

合计 **10–11 人日**，不含小程序备案、审核、UI 设计、图片拍摄。

### 2.1 环境准备

| 项 | 要求 |
| --- | --- |
| JDK | 17（`java -version` 确认） |
| Maven | 3.9+ |
| Node.js | 20 LTS（`node -v`） |
| npm | 10+；前后端统一用 npm，提交 `package-lock.json` |
| MySQL | 8.0.30+，本地库 `dinner_plan` / 测试库 `dinner_plan_test` |
| 微信开发者工具 | 最新稳定版；本地调试勾选「不校验合法域名」 |
| 前端方式 | uni-app CLI（Vue 3 + Vite），不需要 HBuilderX |
| 小程序 AppID | 真机/提审必需；没有则 P1 用 mock 登录 |
| 环境变量 | `DB_USER`、`DB_PASSWORD`；真机再加 `WX_APP_ID`、`WX_APP_SECRET`；生产 `APP_JWT_SECRET` |

```powershell
# Windows PowerShell 初始化数据库（cmd 负责 < 重定向）
cmd /c "mysql -u root -p < db\schema.sql"
cmd /c "mysql -u root -p < db\seed.sql"
mysql -u root -p -e "USE dinner_plan; SHOW TABLES;"
```

测试库 `dinner_plan_test` 在 P1 前创建，可复制开发库结构：

```powershell
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS dinner_plan_test DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
cmd /c "mysqldump -u root -p --no-data dinner_plan | mysql -u root -p dinner_plan_test"
```

> 下文验收命令以 bash 风格书写；Windows PowerShell 可改用 Git Bash、`curl.exe` 单行 JSON，或直接运行 `api-test/*.http`。

> 前端每个阶段交付前都要跑一次 `cd frontend && npm run build:mp-weixin`，并在开发者工具导入 `frontend/dist/dev/mp-weixin` 做页面验收。

## 3. 工程目录（P0 最终形态）

```text
<workspace 根目录>/
├─ pom.xml
├─ db/
│  ├─ schema.sql
│  └─ seed.sql
├─ docs/                          # 本阶段 5 份文档
├─ api-test/
│  └─ main-flow.http
├─ src/
│  ├─ main/java/com/dinnerplan/
│  │  ├─ DinnerPlanApplication.java
│  │  ├─ common/{api,error,constant,util}/
│  │  ├─ config/
│  │  ├─ auth/
│  │  ├─ user/
│  │  ├─ space/
│  │  ├─ ingredient/
│  │  ├─ recipe/
│  │  ├─ mealplan/
│  │  └─ shopping/
│  ├─ main/resources/
│  │  ├─ application.yml
│  │  ├─ application-local.yml
│  │  ├─ application-prod.yml
│  │  └─ mapper/*.xml
│  └─ test/java/com/dinnerplan/
└─ frontend/                       # uni-app + TDesign
   ├─ package.json
   ├─ package-lock.json
   ├─ vite.config.js
   ├─ .gitignore
   ├─ src/
   │  ├─ main.js
   │  ├─ App.vue
   │  ├─ pages.json
   │  ├─ manifest.json
   │  ├─ uni.scss
   │  ├─ config.js
   │  ├─ styles/theme.css
   │  ├─ utils/
   │  ├─ store/
   │  ├─ components/
   │  ├─ static/
   │  │  ├─ tabbar/
   │  │  └─ recipes/               # 内置菜谱图（P2）
   │  └─ pages/
   └─ dist/                        # 编译产物，gitignore
```

## 4. 分阶段计划

### P0 后端骨架 + 数据库 + 前端脚手架（1–1.5 人日）

**目标**：后端能启动连库，数据库就绪；`frontend/` 能用 uni-app 编译到微信小程序，并成功渲染 TDesign 组件。

**后端交付物**

| 路径 | 内容 |
| --- | --- |
| `pom.xml` | Spring Boot 3.3.x、Java 17、MyBatis-Plus 3.5.7、MySQL、JWT、Validation、Lombok |
| `src/main/java/com/dinnerplan/DinnerPlanApplication.java` | 启动类 |
| `common/api/ApiResponse.java`、`PageResult.java` | 统一响应与分页 |
| `common/error/ErrorCode.java`、`BizException.java`、`GlobalExceptionHandler.java` | 错误码与全局异常 |
| `config/MybatisPlusConfig.java` | 分页插件 |
| `config/JacksonConfig.java` | 日期/时区/BigDecimal 序列化 |
| `config/WebMvcConfig.java` | 拦截器注册（P1 接入鉴权） |
| `health/HealthController.java` | `GET /v1/health`，含 DB `SELECT 1` |
| `src/main/resources/application.yml`、`application-local.yml`、`application-prod.yml` | 配置与环境变量 |
| `db/schema.sql` | 10 张表完整 DDL（见数据库文档第 6 节） |
| `db/seed.sql` | 约 20 种食材、10 道预置菜谱，幂等 |
| `api-test/main-flow.http` | 健康检查；P1 加登录 |
| `src/test/java/.../DinnerPlanApplicationTests.java` | 上下文启动 + 健康检查 |

**前端交付物**

| 路径 | 内容 |
| --- | --- |
| `frontend/package.json`、`vite.config.js`、`.gitignore` | uni-app Vue3/Vite 工程、`@tdesign/uniapp`、忽略 `dist/` |
| `frontend/src/main.js`、`App.vue`、`pages.json`、`manifest.json`、`uni.scss` | 应用入口、路由、easycom、主题引入 |
| `frontend/src/config.js`、`styles/theme.css` | API baseUrl、TDesign 主题变量 |
| `frontend/src/pages/home/index.vue` | TDesign 冒烟页：`t-button` / `t-cell` / `t-tag` / `t-dialog` / `t-checkbox` |
| `frontend/src/static/tabbar/` | 占位图标（P1 正式） |

**验收标准**

1. `mvn clean test` 能编译通过；`contextLoads` 通过（需本地 MySQL）。
2. `mvn spring-boot:run "-Dspring-boot.run.profiles=local"` 启动无报错。
3. `GET http://127.0.0.1:8080/api/v1/health` 返回 `code=0`，`data.db="UP"`。
4. `schema.sql` 在空库执行成功，`SHOW TABLES` 得到 10 张表。
5. `seed.sql` 执行两次不报错、不产生重复（`ingredient`、`recipe` 数量不变）。
6. 访问不存在的路由返回统一 JSON（非 HTML 错误页）。
7. `cd frontend && npm install && npm run dev:mp-weixin` 编译成功；开发者工具导入 `frontend/dist/dev/mp-weixin`，冒烟页正常显示中文、TDesign 按钮/单元格/标签/弹窗/复选框、主题色。
8. `npm run build:mp-weixin` 成功；控制台无「组件未找到」、无 TDesign 模板报错。

**测试步骤**

```powershell
cmd /c "mysql -u root -p < db\schema.sql"
cmd /c "mysql -u root -p < db\seed.sql"
mysql -u root -p -e "USE dinner_plan; SHOW TABLES; SELECT COUNT(*) FROM ingredient; SELECT COUNT(*) FROM recipe;"

mvn spring-boot:run "-Dspring-boot.run.profiles=local"
# 后端保持运行，另开终端：
curl.exe -s http://127.0.0.1:8080/api/v1/health

cd frontend
npm install
npm run dev:mp-weixin
# dev 进程保持运行，开发者工具导入 frontend\dist\dev\mp-weixin
# 另开终端做生产构建：
npm run build:mp-weixin
```

预期：10 张表；食材 ≥20；菜谱 =10；健康检查 `db=UP`；前端两套构建均通过，TDesign 冒烟页无报错。

> 若本机没有 MySQL，可自行用 Docker 或本机安装启动一个开发库；这不属于应用运行依赖。

> **P0 风险点**：`@tdesign/uniapp` 1.x 与当前 uni-app 编译器可能存在版本差异。若冒烟失败，先锁定 uni-app/TDesign 版本并最小化复现；不要在生产代码里混用原生 `tdesign-miniprogram`。

---

### P1 登录 + 双人空间（1.5 人日）

**目标**：两个微信账号能进入同一空间，第三人进不来，跨空间数据不可见。

**后端交付物**

| 路径 | 内容 |
| --- | --- |
| `auth/AuthController.java`、`AuthService.java` | 登录 |
| `auth/JwtService.java` | 签发/校验 HS256 JWT |
| `auth/WxApiClient.java` | `code2Session`，超时 3s/5s，mock 分支 |
| `auth/AuthInterceptor.java`、`UserContext.java`、`LoginUser.java` | 鉴权与当前用户 |
| `user/AppUser.java`、`AppUserMapper.java`、`UserController.java`、`UserService.java` | 用户 |
| `space/CoupleSpace.java`、`CoupleSpaceMember.java`、Mapper、`SpaceService.java`、`SpaceController.java` | 空间 |
| `space/dto/` | CreateSpaceRequest、JoinSpaceRequest、SpaceVO 等 |
| `common/util/InviteCodeGenerator.java` | 6 位邀请码（32 字符集，安全随机） |
| `src/test/java/.../auth/`、`space/` | 单测 + 并发加入测试 |

**前端交付物**

| 路径 | 内容 |
| --- | --- |
| `frontend/src/main.js`、`App.vue` | 启动登录、TDesign 主题引入 |
| `frontend/src/pages.json` | 页面路由、原生 tabBar（首页/选菜/我们）、easycom |
| `frontend/src/manifest.json` | 微信小程序 AppID 与构建配置 |
| `frontend/src/config.js` | dev/prod baseUrl |
| `frontend/src/utils/request.js` | `uni.request`、token、统一错误、401 重登录 |
| `frontend/src/utils/auth.js` | `uni.login` 封装 |
| `frontend/src/store/user.js` | `reactive` 保存 user/space/token |
| `frontend/src/pages/space/index.vue` | 创建空间 / 输入邀请码 / 成员与邀请码（TDesign） |
| `frontend/src/pages/home/index.vue` | 在 P0 冒烟页上补登录/空间入口（P3 完善） |
| `frontend/src/pages/recipes/index.vue` | 临时占位（P2 完善，保证 tabBar 可编译） |
| `frontend/src/static/tabbar/` | tabBar 图标 |

**验收标准**

1. `mock:user-a` 与 `mock:user-b` 登录各生成 1 个用户；重复登录不新增。
2. A 创建空间，返回 6 位邀请码；`GET /spaces/current` 成员数 1。
3. B 用邀请码加入成功；A 再查成员数 2、成员列表 2 人。
4. C 加入返回 `40901`；B 再次创建/加入返回 `40902`。
5. 无 token 调 `/users/me` 返回 401/`40101`。
6. 无空间用户调 `/spaces/current` 返回 404/`40403`。
7. 前端「我们」页可完成创建/加入，并正确展示邀请码与两位成员；TDesign `t-button`/`t-cell`/`t-dialog` 正常。
8. 并发测试：两个线程同时抢最后空位，只成功 1 个，成员数不超过 2。

**测试步骤**

```bash
# 1) 登录 A、B、C（记录 token 与 spaceId）
curl -s -X POST http://127.0.0.1:8080/api/v1/auth/login \
  -H "Content-Type: application/json" -d '{"code":"mock:user-a","nickname":"A"}'

# 2) A 创建空间
curl -s -X POST http://127.0.0.1:8080/api/v1/spaces \
  -H "Authorization: Bearer $TOKEN_A" -H "Content-Type: application/json" \
  -d '{"name":"我们的小家"}'

# 3) B 加入
curl -s -X POST http://127.0.0.1:8080/api/v1/spaces/join \
  -H "Authorization: Bearer $TOKEN_B" -H "Content-Type: application/json" \
  -d '{"inviteCode":"<上一步邀请码>"}'

# 4) C 加入，预期 40901
curl -s -X POST http://127.0.0.1:8080/api/v1/spaces/join \
  -H "Authorization: Bearer $TOKEN_C" -H "Content-Type: application/json" \
  -d '{"inviteCode":"<同一邀请码>"}'
```

自动化：`SpaceServiceTest#join_shouldFail_whenFull`、`SpaceConcurrencyTest#onlyTwoMembersUnderConcurrentJoin`。

**风险**：没有 AppID 时只能 mock；真机登录必须在 P1 前确认。

---

### P2 食材 + 菜谱（1.5 人日）

**目标**：能浏览食材与菜谱，拿到配方；为选菜页提供数据。

**后端交付物**

| 路径 | 内容 |
| --- | --- |
| `ingredient/Ingredient.java`、Mapper、Controller、Service | 字典查询 |
| `recipe/Recipe.java`、`RecipeIngredient.java`、Mapper、Controller、Service | 列表/详情 |
| `mapper/RecipeMapper.xml` | 详情联表、食材数量聚合 |
| `recipe/dto/`、`vo/` | RecipeCardVO、RecipeDetailVO、RecipeIngredientVO |
| `db/seed.sql` 定稿 | 20+ 食材、10 道菜谱与图片路径对齐 |
| `src/test/java/.../recipe/RecipeVisibilityTest.java` | 预置/自建可见性 |

**前端交付物**

| 路径 | 内容 |
| --- | --- |
| `frontend/src/pages/recipes/index.vue` | 分类 tab、搜索、菜谱卡片（TDesign `t-search`/`t-tabs`/`t-image`） |
| `frontend/src/pages/recipe-detail/index.vue` | 配方、时长、加入菜单（本地暂存） |
| `frontend/src/components/dish-card/` | 复用菜品卡片 |
| `frontend/src/static/recipes/` | 已移除：不内置菜谱图片 |
| `frontend/src/utils/constants.js` | 分类/状态中文映射 |

**验收标准**

1. `GET /ingredients` 返回 ≥20 条，按 `sort` 排序，常备标记正确。
2. `GET /recipes?category=HOME` 只返回家常菜；`keyword=番茄` 命中名称。
3. 详情返回配方数量与单位；`ingredientCount` 与配方条数一致。
4. 预置菜谱两个空间都能看到；测试插入的另一空间自建菜谱对 A 不可见。
5. 禁用菜谱不出现在列表，详情返回 `40401`。
6. 前端选菜页可切换分类、进入详情、勾选加入菜单（本地暂存，刷新页面保留）。

**测试步骤**

```bash
curl -s "http://127.0.0.1:8080/api/v1/recipes?category=HOME&page=1&size=10" \
  -H "Authorization: Bearer $TOKEN_A"
curl -s "http://127.0.0.1:8080/api/v1/recipes/1" -H "Authorization: Bearer $TOKEN_A"
```

自动化：`RecipeVisibilityTest#presetVisibleToAllSpaces`、`#customRecipeHiddenFromOtherSpace`、`#disabledRecipeNotListed`。

---

### P3 晚餐计划（2 人日）

**目标**：菜单可建、可改、可确认、可撤回、可完成；并发修改不丢数据。

**后端交付物**

| 路径 | 内容 |
| --- | --- |
| `mealplan/MealPlan.java`、`MealPlanItem.java`、Mapper、Service、Controller | 计划聚合 |
| `mealplan/dto/` | CreateMealPlanRequest、UpdateMealPlanRequest、VersionRequest |
| `mealplan/vo/` | MealPlanDetailVO、MealPlanSummaryVO、MealPlanItemVO |
| `mealplan/MealPlanStateMachine.java`（或 Service 内显式判断） | 状态流转 |
| `src/test/java/.../mealplan/` | 状态机、乐观锁、重复日期、权限 |
| `api-test/meal-plan.http` | 建/改/确认/撤回/完成/删除 |

**前端交付物**

| 路径 | 内容 |
| --- | --- |
| `frontend/src/pages/plan/index.vue` | 日期、人数、菜品增删排序、备注、保存/确认/撤回/完成（TDesign `t-date-time-picker`/`t-stepper`/`t-textarea`/`t-dialog`） |
| `frontend/src/pages/home/index.vue` | 今日计划卡片（无推荐，P5 补） |
| `frontend/src/utils/format.js` | 日期、总时长、状态文案 |

**验收标准**

1. 创建计划返回 `DRAFT`、`version=0`，菜品顺序与请求一致。
2. 同一天再创建返回 `40905` 且带已有 `planId`。
3. `PUT` 修改后 version+1；用旧 version 再改返回 `40904` 且 `data.version` 为最新。
4. 确认后 `PUT` 返回 `40903`；撤回后可改；完成后不可改/不可撤回/不可删除。
5. 删除草稿后计划与菜品记录消失；已确认计划删除返回 `40903`。
6. 用测试中构造的另一空间用户 token 访问 A 的计划 ID 返回 `40401`。
7. 前端完成“选菜 → 建计划 → 改人数 → 确认 → 撤回 → 加菜 → 再确认”。

**测试步骤**

```bash
# 创建
curl -s -X POST http://127.0.0.1:8080/api/v1/meal-plans \
  -H "Authorization: Bearer $TOKEN_A" -H "Content-Type: application/json" \
  -d '{"planDate":"2026-10-23","servings":2,"items":[{"recipeId":1},{"recipeId":2}]}'

# 确认（version 取详情返回）
curl -s -X POST http://127.0.0.1:8080/api/v1/meal-plans/$PLAN_ID/confirm \
  -H "Authorization: Bearer $TOKEN_A" -H "Content-Type: application/json" \
  -d '{"version":0}'

# 冲突：用旧 version 再修改，预期 40904
curl -s -X PUT http://127.0.0.1:8080/api/v1/meal-plans/$PLAN_ID \
  -H "Authorization: Bearer $TOKEN_A" -H "Content-Type: application/json" \
  -d '{"servings":3,"items":[{"recipeId":1}],"version":0}'
```

自动化：`MealPlanServiceTest#confirm_fromDraft`、`#update_conflict_returns40904`、`#duplicateDate_returns40905`、`#crossSpace_returns40401`。

---

### P4 采购清单（2.5 人日，核心）

**目标**：正确合并、幂等生成、保留状态、并发安全；这是本项目最容易出错的部分。

**后端交付物**

| 路径 | 内容 |
| --- | --- |
| `shopping/QuantityAggregator.java` | 纯计算：缩放、合并、按单位取整 |
| `shopping/ShoppingList.java`、`ShoppingListItem.java`、Mapper | 清单持久化 |
| `shopping/ShoppingListService.java` | 事务、行锁、upsert、清理、状态重算 |
| `shopping/ShoppingController.java` | 生成、详情、更新项 |
| `mapper/ShoppingMapper.xml` | 详情/汇总/过期判断 |
| `src/test/java/.../shopping/QuantityAggregatorTest.java` | 固定用例 + 边界 |
| `src/test/java/.../shopping/ShoppingIdempotencyTest.java` | 重复/并发生成 |
| `src/test/java/.../shopping/ShoppingStatusPreserveTest.java` | 改菜单保留状态 |
| `api-test/shopping.http` | 清单接口 |

**前端交付物**

| 路径 | 内容 |
| --- | --- |
| `frontend/src/pages/shopping/index.vue` | 分组（待购/已购/不买）、勾选、已有、常备恢复、汇总、过期提示（TDesign `t-checkbox`/`t-cell`/`t-tag`/`t-dialog`） |
| `frontend/src/components/empty-state/` | 空态复用 |

**验收标准（必须逐条演示）**

> 除 #4→#5、#10 为连续操作外，其余场景都从固定初始计划（番茄炒蛋 + 番茄牛腩，2 人）重新生成清单开始。

| # | 场景 | 预期 |
| --- | --- | --- |
| 1 | 2 人计划，番茄炒蛋 + 番茄牛腩，生成 | 8 项；番茄 700 克、鸡蛋 3 个、盐 6 克；4 项常备 `SKIPPED/PANTRY` |
| 2 | 连续调用生成 3 次 | 清单 1 条、清单项 8 条，数量不变 |
| 3 | 两个线程各调用 5 次 | 无重复项、无 500；清单 1 条 |
| 4 | 标记番茄已购、姜已有 | 汇总 pending=2；番茄 `PURCHASED`、姜 `SKIPPED/OWNED` |
| 5 | 接 #4：撤回、加蒜蓉西兰花、重新确认、再生成 | 番茄仍已购且数量不变；姜仍已有；新增西兰花、蒜为待购；清单 10 项 |
| 6 | 从初始计划删除番茄牛腩后再生成 | 牛腩消失；番茄数量变为 300；其余项状态不变 |
| 7 | 从初始计划把人数改 3 再生成 | 鸡蛋 4.5 → 5；番茄 1050；数量正确、已有状态不变 |
| 8 | 未确认草稿生成 | `40903` |
| 9 | 将全部待购项标记已购 | 清单自动 `DONE`；把任一项改回待购恢复 `ACTIVE` |
| 10 | 撤回 → 改菜 → 重新确认，但**未重新生成**时看详情 | `shoppingList.stale = true`；重新生成后变 false |
| 11 | 已完成计划的清单编辑 | `40903` |
| 12 | 另一空间 token 访问 A 的清单 | `40401` |

**测试步骤**

```bash
curl -s -X POST http://127.0.0.1:8080/api/v1/meal-plans/$PLAN_ID/shopping-list \
  -H "Authorization: Bearer $TOKEN_A"

curl -s http://127.0.0.1:8080/api/v1/shopping-lists/$LIST_ID \
  -H "Authorization: Bearer $TOKEN_B"

curl -s -X PATCH http://127.0.0.1:8080/api/v1/shopping-lists/$LIST_ID/items/$ITEM_ID \
  -H "Authorization: Bearer $TOKEN_B" -H "Content-Type: application/json" \
  -d '{"status":"PURCHASED"}'
```

自动化重点：

- `QuantityAggregatorTest`：2 人/3 人、计数单位向上取整、计量单位 HALF_UP、同食材跨菜谱求和、常备标记。
- `ShoppingIdempotencyTest`：同事务内调用 3 次；`ExecutorService` 并发 10 次；断言 `COUNT(*)`。
- `ShoppingStatusPreserveTest`：已购/已有/备注在重新生成后保持。

---

### P5 历史 + 推荐 + 联调（1.5–2 人日）

**目标**：补齐历史与推荐，真机跑通完整闭环，处理空态/错误态。

**交付物**

| 路径 | 内容 |
| --- | --- |
| `mealplan` 列表过滤增强 | status/from/to、recipeNames 聚合 |
| `recipe` 推荐 | 排除最近 7 天、随机、补足 |
| `frontend/src/pages/history/index.vue` | 历史列表 + 详情跳转（TDesign `t-cell`/`t-tag`） |
| `frontend/src/pages/home/index.vue` 完善 | 今日计划、推荐、入口 |
| `frontend/src/utils/feedback.js` | 统一轻提示/确认弹窗 |
| 全局错误/空态 | 401、403/404、网络失败、加载中 |
| `api-test/regression.http` | 全流程回归 |
| `README.md` | 启动、配置、测试、验收步骤 |

**验收标准**

1. 完成 3 份计划，历史按日期倒序；分页正确；其他空间不可见。
2. 推荐排除最近 7 天已完成菜品；候选不足时返回较少数量、不报错。
3. 首页展示今日计划（无则引导选菜）与 3 个推荐。
4. 真机（或开发者工具）完整跑通 S1 全流程（见需求文档第 10 节）。
5. 断网/500/401 均有友好提示，不白屏。
6. 完成后清单只读，历史详情能看到菜品与清单状态。
7. 全部首版接口回归通过；日志无 token/openid 泄露。

**测试步骤**

按 `docs/01-requirements.md` 第 10 节 S1–S3 手工执行，并附截图/录屏；接口回归用 `api-test/regression.http`。交付前先跑 `npm run build:mp-weixin`。

## 5. 每阶段完成定义（DoD）

一个阶段只有同时满足以下条件才算完成：

- [ ] 后端 `mvn clean test` 与前端 `npm run build:mp-weixin` 均通过，无新增未使用依赖。
- [ ] 本阶段列出的自动化测试**实际执行**，结果如实记录。
- [ ] 手工验收步骤逐条通过（附命令/截图）。
- [ ] 数据库、Entity、DTO、API 文档字段一致。
- [ ] 错误码、状态值未超出文档定义。
- [ ] 启动方式与配置变更已写入 README。
- [ ] 前端无「TDesign 组件未找到」告警，主题与事件行为正常。
- [ ] 未执行项明确列出（例如真机、微信审核）。

## 6. 测试数据约定

| 账号 | mock code | openid | 用途 |
| --- | --- | --- | --- |
| A | `mock:user-a` | `mock_user-a` | 空间创建者 |
| B | `mock:user-b` | `mock_user-b` | 空间成员 |
| C | `mock:user-c` | `mock_user-c` | 空间已满验证 |
| D | `mock:user-d` | `mock_user-d` | 无空间/权限验证 |

- 计划固定用例日期：`2026-10-23`。
- 菜谱固定用例：`1 番茄炒蛋`、`2 番茄牛腩`、`3 蒜蓉西兰花`。
- 跨空间用例由集成测试直接插入第二空间用户（如 `E`/`F`），不复用 A–D 的 mock 账号。
- 集成测试库：`dinner_plan_test`，每个测试类事务回滚；种子数据由测试前置脚本写入。
- mock 登录只在 `local` profile 生效；`prod` 下 `mock-enabled=true` 启动即失败。

## 7. 风险与应对

| 风险 | 概率 | 影响 | 应对 |
| --- | --- | --- | --- |
| 无 AppID / 无备案域名 | 中 | 无法真机联调、无法提审 | P1 前确认；先用 mock + 开发者工具；并行准备备案 |
| TDesign UniApp 组件差异/版本不兼容 | 中 | 页面返工、样式错位 | P0 冒烟；锁定 uni-app 与 `@tdesign/uniapp` 版本；局部回退基础组件 |
| uni-app 编译事件/样式差异 | 中 | 事件取参错误、覆盖失效 | 统一按适配版文档：事件无 `.detail`、`scoped`、`t-class` |
| 两人并发写导致覆盖 | 中 | 菜单丢失 | 乐观锁 + 40904 + 前端刷新；P3 专项测试 |
| 清单并发生成重复 | 中 | 重复采购项 | 行锁 + 唯一键；P4 并发测试 |
| 数量取整不符合预期 | 中 | 用户不信任 | 固定规则 + UI 显示单位；预留手动调整（后续版本） |
| 菜谱图片缺失/版权 | 中 | 页面难看/提审风险 | 先用自制占位图，P5 替换 |
| 微信审核类目 | 低 | 上线延迟 | 按生活服务/工具准备说明，避免“社区”属性 |
| 范围蔓延（多空间、上传、推送、多端） | 高 | 延期 | 以本文档“不做”清单为准，变更走确认 |

## 8. 里程碑与确认点

| 确认点 | 时点 | 你需要确认的内容 |
| --- | --- | --- |
| M0 | 现在 | 本方案、A1–A13 假设、是否进入 P0 |
| M1 | P0 完成 | 后端可启动、表结构无误、种子菜谱可接受、TDesign 冒烟通过 |
| M2 | P1 完成 | 登录方式、空间交互、邀请码体验 |
| M3 | P2 完成 | 菜谱分类/图片/配方口径 |
| M4 | P3 完成 | 菜单状态与交互 |
| M5 | P4 完成 | 合并规则、取整、状态保留是否符合预期 |
| M6 | P5 完成 | 真机全流程、提审准备 |

## 9. 后续 Backlog（不在本期）

1. 自建菜谱、邀请码刷新、昵称头像修改、批量勾选（均为可选接口）。
2. 多空间/退出空间、周计划、午餐。
3. 单位换算（g/kg、ml/L）、价格与预算。
4. 图片上传、菜谱分享、订阅消息提醒。
5. 历史快照（菜名/食材名）、统计（最常吃、重复率）。
6. 接入大模型做推荐/生成菜谱（需单独评估成本与合规）。

## 10. 当前状态声明

- 已交付：5 份设计文档、完整后端源码与测试、`db/schema.sql`、`db/seed.sql`、uni-app + TDesign 前端 7 个页面、接口 E2E 脚本、README 与交付说明。
- 已执行：`mvn clean test`（10/10 通过）、`scripts/smoke_test.py`（138/138 通过）、`npm run dev:mp-weixin` 与 `npm run build:mp-weixin`（均编译成功）。
- 未执行：真实 AppID 登录、微信真机预览、HTTPS 域名联调、提审。
- 下一步：替换 AppID / 域名 / 菜谱图片后，按 [06-delivery.md](06-delivery.md) 的真机清单完成上线前验收。
