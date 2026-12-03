# 架构图与 ER 图（验收用）

> 用途：验收时对照系统分层、部署形态与数据库关系。
> 生成方式：`python scripts/gen_diagrams.py`（脚本为唯一来源，改图请改脚本后重新生成）。
> 数据来源：表、字段、外键均以 `db/init.sql` 为准。

## 1. 系统架构图

![系统架构图](diagrams/architecture.png)

图示包含四层与两类外部依赖：

| 层 | 内容 | 图中位置 |
| --- | --- | --- |
| 客户端 | 微信小程序（uni-app 3 / Vue 3.4 / TDesign UniApp 1.0），11 个页面、4 个 tabBar | 左上 |
| 接入层 | Nginx 1.27：TLS 终止、`/api/` 反向代理、`/uploads/` 只读静态、80→443 跳转 | 左中 |
| 应用层 | Spring Boot 3.3.5 单体（Java 17），10 个业务模块 + 接入/支撑组件 | 左下 |
| 数据层 | MySQL 8（阿里云 RDS，22 张表）、Redis 7（可选）、本地磁盘卷 uploads | 底部 |
| 外部系统 | 微信开放接口：`code2Session` 登录、订阅消息 | 右上 |

右侧四个说明块分别给出：部署形态（Docker Compose + 外部 RDS）、关键机制（JWT 无状态、空间隔离、乐观锁、清单幂等、缓存降级）、边界与非目标、典型请求链路 6 步。

阅读要点：

1. 请求只从 Nginx 进入：小程序不直连 8080，Redis/MySQL 不暴露公网。
2. 鉴权在应用层完成：`AuthInterceptor` 验签后写入 `UserContext`，`space_id` 由数据库推导，客户端不传。
3. Redis 只是加速层：缓存/限流异常时回源 MySQL 并放行，不阻断登录与业务。
4. 图片走 `multipart → ImageIO 重编码 JPEG → 本地磁盘`，数据库只存 `/uploads/...` 相对路径，Nginx 直接读同一目录。
5. MySQL 是唯一事实源：积分流水、卡券状态、清单状态全部落库，Redis bitmap 只记录连续天数。

### 1.1 软件架构图（分层与依赖）

![软件架构图](diagrams/software-architecture.png)

与系统架构图互补：系统架构图回答「部署成什么形态、有哪些模块」，软件架构图回答「代码怎么分层、包之间允许什么依赖」：

- 后端：接口层（Controller + DTO/VO）→ 应用层（Service，事务边界）→ 领域层（纯计算）→ 数据访问层（Mapper + XML）→ 数据模型（Model），右侧为 `common` / `config` 横切能力。
- 前端：页面层（11 个页面）→ 组件层 → 工具层（`request.js`、`store/user.js` 等），通过 `HTTPS + Bearer JWT` 调用后端。
- 依赖规则：Controller 不得直连 Mapper；跨功能调用对方 Service；实体不直接作为响应；`common` 不放业务逻辑。

## 2. ER 图

数据库共 **22 张表、33 个外键**。为便于阅读，ER 图按业务域拆成两张：核心业务域 13 张、激励域 11 张，其中 `app_user`、`couple_space` 为两张图共享的父表（13 + 11 − 2 = 22）。

图中只画验收关注的主键（PK）、外键（FK）、唯一键（UK）和关键业务字段，完整列定义见 `db/init.sql`。

### 2.1 核心业务域

![ER 图 · 核心业务域](diagrams/er-core.png)

覆盖「用户 → 空间 → 食材 → 菜谱 → 计划 → 清单」主链路：

- `couple_space` 是空间级数据的根：本图中所有带 `space_id` 的表都指向它，且 `ON DELETE CASCADE`。
- `ingredient`、`recipe_category`、`recipe`、`meal_plan`、`shopping_list`、`fridge_item` 属于空间，均带 `space_id`。
- `recipe_ingredient`、`recipe_step`、`meal_plan_item`、`shopping_list_item` 是子表，不冗余 `space_id`，通过父表间接归属。
- `recipe` 的分类用 `(space_id, category_id)` 复合外键指向 `recipe_category(space_id, id)`，从数据库层保证「菜谱只能引用本空间分类」。
- `shopping_list` 与 `meal_plan` 一对一：`UNIQUE(plan_id)`。
- `fridge_item` 一种食材只有一行：`UNIQUE(space_id, ingredient_id)`，`zone` 表示冷藏/冷冻。

### 2.2 激励域

![ER 图 · 激励域](diagrams/er-wallet.png)

覆盖「劳动 → 积分账本 → 卡券 → 通知」：

- `daily_chore` 记录每日做饭/刷碗，`UNIQUE(space_id, action_date, action_type)`，同一空间同一天同一类劳动只有一条。
- `point_account` 以 `user_id` 为主键（一人一账户），带 `version` 乐观锁。
- `point_transaction` 只追加不修改，`UNIQUE(user_id, biz_type, biz_id, entry_type)` 保证同一业务只入账一次。
- `point_rule`、`point_streak_bonus` 是配置表，按 `action_type` 与劳动关联，不建外键。
- `user_coupon` 用 `UNIQUE(space_id, request_no)` 保证兑换幂等，`version` 控制状态流转。
- `point_transaction` 的 `space_id` / `user_id` 外键为 `RESTRICT`（账本不允许随空间/用户删除），这与业务表普遍使用 `CASCADE` 不同。
- `notification` 为站内通知与定时提醒，`wechat_subscription` 记录订阅消息授权（`used_at` 为空表示仍可发送）。

图中标注的「应用层关联（无外键）」是有意设计：积分账本的 `biz_id` / `group_no` 需要跨业务指向 `daily_chore`、`user_coupon`，若建外键会让账本写入依赖业务表的锁顺序，因此由 Service 保证一致性。

> 验收口径：激励域的表结构、迁移与接口代码已就位，但 `scripts/smoke_test.py` 的 260 项检查未覆盖 `/points`、`/coupons`、`/daily-actions`、`/notifications`，因此不计入 37 个已验收接口，按「脚手架」描述。

## 3. 关系核对表

| 父表 | 子表 | 外键 | 删除策略 |
| --- | --- | --- | --- |
| `couple_space` | `couple_space_member` / `ingredient` / `fridge_item` / `recipe_category` / `recipe` / `meal_plan` / `shopping_list` / `daily_chore` / `point_account` / `user_coupon` / `notification` | `space_id` | CASCADE |
| `app_user` | `couple_space_member` | `user_id` | RESTRICT |
| `app_user` | `daily_chore` / `point_account` / `notification` / `wechat_subscription` | `user_id` | CASCADE |
| `recipe_category` | `recipe` | `(space_id, category_id)` | RESTRICT |
| `recipe` | `recipe_ingredient` / `recipe_step` | `recipe_id` | CASCADE |
| `recipe` | `meal_plan_item` | `recipe_id` | RESTRICT |
| `ingredient` | `recipe_ingredient` / `fridge_item` / `shopping_list_item` | `ingredient_id` | RESTRICT |
| `meal_plan` | `meal_plan_item` / `shopping_list` | `plan_id` | CASCADE |
| `shopping_list` | `shopping_list_item` | `list_id` | CASCADE |
| `coupon_type` | `user_coupon` | `coupon_type_id` | RESTRICT |

> 完整 33 条外键与 ON DELETE / ON UPDATE 规则见 `db/init.sql`；`point_*`、`user_coupon` 的部分字段为应用层关联，已在图中单独说明。
> 本表未单列的：`point_transaction.space_id` / `user_id` 为 RESTRICT；`daily_chore.confirmer_user_id`、`user_coupon.counterparty_user_id` / `accepted_by_user_id` 为 SET NULL。

## 4. 产物与重新生成

| 文件 | 尺寸 | 用途 |
| --- | --- | --- |
| `docs/diagrams/architecture.png` | 1780×1300 @2x | 验收文档、汇报 |
| `docs/diagrams/architecture.svg` | 矢量 | 放大不失真，可二次编辑 |
| `docs/diagrams/software-architecture.png` | 1800×1060 @2x | 分层与包依赖 |
| `docs/diagrams/software-architecture.svg` | 矢量 | 同上 |
| `docs/diagrams/er-core.png` | 1780×1290 @2x | 核心业务域 ER |
| `docs/diagrams/er-wallet.png` | 1780×1035 @2x | 激励域 ER |

重新生成：

```powershell
python scripts/gen_diagrams.py
```

脚本只依赖 Pillow（仓库自带 Python 运行时已提供），字体使用系统 `Microsoft YaHei`；修改表结构或布局后重跑即可，PNG 与 SVG 同时更新。

## 5. 与实现的一致性

- 表数量、表名、字段名、外键策略均按 `db/init.sql` 手工核对；历史迁移已合并进 `init.sql`。
- 架构图中的版本号与 `pom.xml`、`frontend/package.json` 一致：Spring Boot 3.3.5、MyBatis-Plus 3.5.7、jjwt 0.12.6、Vue 3.4.21、Vite 5.2.8、TDesign UniApp 1.0.0。
- 部署形态与 `Dockerfile`、`docker-compose.yml`、`nginx/default.conf` 一致：`eclipse-temurin:17-jre`、nginx 1.27、redis 7、仅暴露 80/443。
- 若后续调整表结构或模块，请同步更新 `scripts/gen_diagrams.py` 并重新生成本页图片。
