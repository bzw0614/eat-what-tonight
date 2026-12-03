# 交付说明 · 「今晚吃什么」MVP 第一版

> 日期：2026-10-24　　对应设计基线：v1.0（2026-10-23）
>
> 结论：**P0–P6 范围内的首版 MVP 已实现并可运行**。后端 35 个已验收接口、22 张表、11 个小程序页面均已完成；菜谱不再预置，全部由空间成员创建。241 项真实 HTTP 验收检查全部通过。微信真机、真实 AppID 与提审未执行（见“未完成项”）。

## 1. 阶段交付对照

| 阶段 | 设计目标 | 实际交付 | 状态 |
| --- | --- | --- | --- |
| P0 | 后端骨架 + 数据库 + 前端脚手架 | `pom.xml`、分层骨架、22 表 DDL、21 种食材种子（无预置菜谱）、uni-app + TDesign 工程、tabBar/主题 | ✅ |
| P1 | 登录 + 双人空间 | `POST /auth/login`、JWT 拦截器、`/users/me`、创建空间、邀请码加入、成员上限、并发抢位 | ✅ |
| P2 | 食材 + 菜谱 | 空间食材及新增/编辑/删除、空间级分类管理、菜谱列表/分类/搜索/分页、菜谱创建/编辑/停用/删除、封面拍照/相册上传、菜谱详情与配方、随机推荐（排除最近 7 天已完成） | ✅ |
| P3 | 晚餐计划 | 创建/修改/删除草稿、确认/撤回/完成、日期唯一、乐观锁 40904、状态机 40903、历史列表 | ✅ |
| P4 | 采购清单 | 数量缩放/合并/取整、常备跳过、幂等生成、手动重新生成状态保留、撤回确认自动重建、分组汇总、行锁并发 | ✅ |
| P5 | 历史/推荐 + 联调 | 历史分页、推荐补足、首页聚合、空间页、空态/错误提示、构建验证 | ✅（真机除外） |
| P6 | 冰箱 | 空间级库存、冷藏/冷冻分区、保质期/临期提醒、存入时直接新增食材、食材匹配菜谱推荐、tabBar 入口 | ✅ |

## 2. 代码落点

- 后端：`src/main/java/com/dinnerplan/` 按业务功能分包（`auth / user / space / ingredient / recipe / mealplan / shopping / health`），每个功能内部统一为 `controller / service / mapper / dto / vo / model`；数据库实体统一在 `model`，复杂 SQL 在 `src/main/resources/mapper/`。
- Redis：`common/cache/` 提供 cache-aside 封装，`common/ratelimit/` 提供登录/邀请码限流；Redis 不可用时自动回源或放行。
- 数据库：`db/init.sql`（22 表、默认积分规则/连续奖励/卡券、唯一键、CHECK、外键）。
- 前端：`frontend/src/pages/` 下 11 个页面，`components/` 4 个复用组件，`utils/request.js` 统一 401 重登录，`store/user.js` 无 Pinia 的 reactive 单例。
- 验收脚本：`scripts/smoke_test.py`；手工接口用例：`api-test/main-flow.http`。
- 图片生成：`scripts/gen_assets.py`（8 个 tabBar 图标）。

## 3. 实测记录

### 3.1 数据库与种子

执行：

```powershell
cmd /c "mysql -u root -p < db\init.sql"
```

结果：`information_schema.tables = 22`、`ingredient = 0`；创建空间后自动生成 21 种空间食材，新库不预置菜谱。

### 3.2 后端测试

```powershell
$env:DB_PASSWORD="123456"
mvn clean test
```

结果：当前仓库不保留自动化测试类；生产打包使用 `mvn clean package -DskipTests`，接口验收使用 smoke 脚本。

| 测试类 | 覆盖 |
| --- | --- |
| `QuantityAggregatorTest`（5 项） | 固定 2 人 8 项用例、3 人取整、非整数基准人数、跨菜谱合并、空配方 |
| `InviteCodeGeneratorTest`（4 项） | 6 位安全字符集、碰撞率、归一化、格式校验 |
| `DinnerPlanApplicationTests`（1 项） | `test` profile 上下文启动（真实 MySQL `dinner_plan_test`） |

### 3.3 接口端到端

```powershell
# 后端 local profile 已启动
python scripts/smoke_test.py
```

结果：**通过 241，失败 0**。覆盖重点：

- 登录、新用户不重复创建、无 token 40101、无空间 40403；
- 空间创建、邀请码小写加入、第三人 40901、重复加入/创建 40902、无效邀请码 40402；
- 食材 ≥20、新增/编辑/删除、重名 40001、被引用食材不可删除/不可改单位；
- 冰箱直接新增食材、存入/重复 40001/调整分类与保质期/冷藏冷冻区/取出、现有食材菜谱推荐；
- 菜品封面 multipart 上传、图片地址校验和删除菜谱后的文件清理；
- 菜谱步骤创建、按顺序返回、编辑替换，以及不传 steps 时保留原步骤；
- 计划 DRAFT/version=0、同日期 40905、非法参数 40001、不可见菜谱 40401、草稿生成 40903；
- 确认、修改非草稿 40903、跨版本 40904、删除已确认菜单、撤回删除采购清单；
- 确认菜单时关闭/开启采购清单生成，关闭后可手动生成；
- 固定清单 8 项及番茄 700 克/鸡蛋 3 个/牛腩 500 克/姜 10 克/油 25 毫升/盐 6 克/糖 5 克/生抽 15 毫升，4 项常备跳过；
- 连续生成 3 次仍为同一清单；并发生成 8 次只有 1 份清单、无重复项；
- 空间级分类默认 7 个、新增/删除、重名 40001、分类下有菜品不可删除、跨空间 40401；
- 空间级菜谱创建/编辑/停用/启用、删除未被引用菜品、被计划引用不可删除、预置菜谱已移除、跨空间 40401、重复食材/零数量 40001、菜谱加入计划并生成清单；
- 撤回修改后重新确认：旧清单被删除，按最新菜单自动重建，已购/已有状态重置；新增西兰花/蒜为待购；stale=false；
- 3 人番茄 1050 克、鸡蛋 4.5→5 个；
- 完成晚餐 → 清单 DONE 只读；历史 1 条；推荐排除最近已完成菜谱；
- 并发抢最后名额仅 1 人成功；
- 跨空间计划/清单读取与修改 40401；未知路由统一 JSON 40401。

### 3.4 前端构建与页面冒烟

```powershell
cd frontend
npm install
npm run dev:mp-weixin     # dist/dev/mp-weixin
npm run build:mp-weixin   # dist/build/mp-weixin
```

结果：两次编译均 `DONE Build complete`；生产包约 `0.62MB`。

页面覆盖：首页、选菜、冰箱、我们、菜谱详情、添加菜品、分类管理、今晚菜单、采购清单、最近晚餐。  
H5 390×844 视口逐页渲染验证；冰箱页验证存入、调整分类/数量/保质期、取出和菜谱推荐。

截图见 [screenshots/](screenshots/)。

## 4. 与设计文档的偏差

| 项 | 文档 | 实现 | 影响 |
| --- | --- | --- | --- |
| Node 版本 | Node 20 LTS | 依赖锁定的 uni-app 版本要求 Node ≥22.12.0 | 环境需升级 Node；不影响代码 |
| TDesign tabs / checkbox | 建议 `t-tabs`、`t-checkbox` | 分类 chip + 自定义圆形勾选 | 规避 uni-app 适配版在窄屏的布局问题；视觉与交互一致 |
| 菜谱图片 | 内置图/占位图 | Pillow 生成抽象占位图 | 提审前建议替换为实拍/授权图 |
| H5 | 首版不做 | 仅用于开发期视觉冒烟（`uni-h5` + local CORS） | 不作为交付端，不承诺兼容 |
| 前端双账号 | mock 可切换 | 默认 `mock:user-a`，可改 `.env.development` | 真机双人流程需真实微信账号；后端已覆盖双账号 |
| 撤回后确认 | 文档：保留状态，待手动重新生成 | 实现：确认时删除旧清单并按最新菜单自动重建，状态重置 | 按最新产品需求调整；手动重新生成仍保留状态 |
| 菜谱 | 文档设计含系统预置菜谱 | 已移除 `is_preset`，所有菜谱属于空间；分类改为空间级可管理；旧数据已迁移 | 新空间从空菜品库开始 |
| 未做 | — | 退出空间、多空间、上传、推送等 | 与文档“本期不做”一致 |

## 5. 未完成项 / 后续

1. 真实小程序 AppID 下的 `uni.login` + `code2Session` 真机联调。
2. 微信开发者工具真机预览、HTTPS 域名备案、提审类目与隐私协议。
3. 菜谱图片替换、视觉走查（当前为 H5 预览）。
4. 多设备双人实时刷新（当前依赖页面 `onShow` / 手动刷新，符合文档“刷新后可见”）。
5. 若需要严格防止清单勾选覆盖，可按文档后续项给清单项加 `version`。

## 6. 一键复验清单

```powershell
# 1. 数据库
cmd /c "mysql -u root -p < db\init.sql"

# 2. 后端
$env:DB_PASSWORD="123456"
mvn clean test
mvn spring-boot:run "-Dspring-boot.run.profiles=local"

# 3. 新终端：接口 E2E
python scripts/smoke_test.py

# 4. 前端
cd frontend
npm install
npm run build:mp-weixin
```
