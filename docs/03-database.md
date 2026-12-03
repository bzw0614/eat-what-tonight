# 数据库设计 · 「今晚吃什么」MVP

> 历史设计文档。数据库最终初始化以 `db/init.sql` 为准，文中的表数量、种子和迁移描述仅作背景。

> 版本：v1.0　　日期：2026-10-23　　状态：已实现（设计基线）
>
> **变更（2026-10-30）：已移除预置菜谱和 `is_preset`，所有菜谱都属于空间；新增 `recipe_category` 空间分类表。本文涉及预置菜谱的历史设计仅作背景，以 [06-delivery.md](06-delivery.md) 和当前代码为准。**
>
> **变更（2026-11-06）：第一批结构清理移除了 `app_user.unionid`、`app_user.last_login_at`、`couple_space.created_by`、`meal_plan.created_by`、`shopping_list.version` 和冗余索引 `uk_csm_space_user`，并补充状态/烹饪时长 CHECK。字段级说明以 `db/schema.sql` 为准。**
>
> **第二批：食材被引用后禁止修改单位；冰箱暂不引入批次表，继续保留“一个空间一种食材一行、一个参考保质期”的 MVP 约束。**
>
> **第三批：`ingredient` 改为空间级（每个空间创建时初始化 21 种默认食材）；`recipe.category` 字符串改为 `category_id`，并通过 `(space_id, category_id)` 复合外键保证分类属于同一空间。**
>
> **冰箱存放区：`fridge_item.zone` 取 `REFRIGERATED` / `FROZEN`，默认冷藏；一种食材在当前 MVP 中仍只有一行库存，可在冷藏和冷冻之间移动。**
>
> 目标数据库：MySQL 8.0.30+ / InnoDB / utf8mb4。DDL 为设计稿，P0 落地为 `db/schema.sql`，种子数据为 `db/seed.sql`。

## 1. 设计原则

1. **空间是数据边界**：`couple_space` 是租户根；计划、清单、自建菜谱都带 `space_id`，其余字典表全局共享。
2. **聚合关系明确**：`meal_plan` 是计划聚合根，`shopping_list` 是计划的派生物，一份计划最多一份清单。
3. **数据库兜底一致性**：成员上限、同天唯一计划、同计划唯一清单、同清单唯一食材，全部有唯一键/CHECK/FK 兜底。
4. **不做软删除**：仅草稿可删，物理删除；历史只增不改。避免 `deleted` 污染所有唯一键。
5. **单位固定**：`ingredient.unit` 决定该食材的唯一计量单位，配方只存数量，从根上消除单位换算。
6. **状态单一事实来源**：清单项用 `status + skip_reason` 表达待购/已购/常备/已有，不再额外存 `is_owned` 布尔。
7. **快照最小化**：清单项冗余 `unit`、`is_pantry`，保证食材字典后续调整不影响历史清单；菜名/食材名不快照（见 11 节）。

## 2. ER 图

```mermaid
erDiagram
    APP_USER ||--o| COUPLE_SPACE_MEMBER : "0..1 个空间"
    COUPLE_SPACE ||--o{ COUPLE_SPACE_MEMBER : "最多 2 人"
    COUPLE_SPACE ||--o{ MEAL_PLAN : "拥有"
    COUPLE_SPACE ||--o{ RECIPE : "自建菜谱"
    RECIPE ||--o{ RECIPE_INGREDIENT : "配方"
    INGREDIENT ||--o{ RECIPE_INGREDIENT : "被引用"
    MEAL_PLAN ||--o{ MEAL_PLAN_ITEM : "包含菜品"
    RECIPE ||--o{ MEAL_PLAN_ITEM : "被选中"
    MEAL_PLAN ||--o| SHOPPING_LIST : "派生 0..1"
    SHOPPING_LIST ||--o{ SHOPPING_LIST_ITEM : "包含"
    INGREDIENT ||--o{ SHOPPING_LIST_ITEM : "合并后需求"

    APP_USER {
        bigint id PK
        varchar openid UK
        varchar nickname
    }
    COUPLE_SPACE {
        bigint id PK
        char invite_code UK
        tinyint member_count
    }
    COUPLE_SPACE_MEMBER {
        bigint id PK
        bigint space_id FK
        bigint user_id FK "UK"
        varchar member_role
    }
    INGREDIENT {
        bigint id PK
        varchar name UK
        varchar category
        varchar unit
        tinyint is_pantry
    }
    RECIPE {
        bigint id PK
        bigint space_id FK "NULL=预置"
        varchar name
        smallint cook_minutes
        tinyint base_servings
        tinyint is_preset
    }
    RECIPE_INGREDIENT {
        bigint id PK
        bigint recipe_id FK
        bigint ingredient_id FK
        decimal quantity
    }
    MEAL_PLAN {
        bigint id PK
        bigint space_id FK
        date plan_date
        tinyint servings
        varchar status
        int version
    }
    MEAL_PLAN_ITEM {
        bigint id PK
        bigint plan_id FK
        bigint recipe_id FK
    }
    SHOPPING_LIST {
        bigint id PK
        bigint plan_id FK "UK"
        varchar status
        int plan_version
    }
    SHOPPING_LIST_ITEM {
        bigint id PK
        bigint list_id FK
        bigint ingredient_id FK
        decimal required_qty
        varchar status
        varchar skip_reason
    }
```

## 3. 表清单

| # | 表 | 说明 | 预估量级（单空间/年） |
| --- | --- | --- | --- |
| 1 | `app_user` | 用户 | 全局 2 |
| 2 | `couple_space` | 双人空间 | 1 |
| 3 | `couple_space_member` | 空间成员（≤2） | 2 |
| 4 | `ingredient` | 标准食材字典 | 全局 ~100 |
| 5 | `recipe` | 菜谱（预置/自建） | 全局 ~50 + 自建少量 |
| 6 | `recipe_ingredient` | 菜谱配方 | 每菜谱 5–15 |
| 7 | `meal_plan` | 晚餐计划 | ~365 |
| 8 | `meal_plan_item` | 计划菜品 | ~1500 |
| 9 | `shopping_list` | 采购清单 | ~365 |
| 10 | `shopping_list_item` | 清单项 | ~4000 |

数据量极小，无需分库分表、分区、归档。

## 4. 枚举字典

| 枚举 | 取值 | 说明 |
| --- | --- | --- |
| `member_role` | `CREATOR` / `MEMBER` | 创建者 / 成员 |
| `ingredient.category` | `VEGETABLE` `MEAT` `SEAFOOD` `EGG_DAIRY` `STAPLE` `SEASONING` `OTHER` | 蔬菜/肉类/水产/蛋奶/主食/调味/其他 |
| `ingredient.unit` | `克` `毫升` `个` `根` `颗` `把` `袋` `盒` `片` `块` `条` | 固定单位；前 2 个为计量单位，其余为计数单位 |
| `ingredient.status` | `ENABLED` / `DISABLED` | 停用后不出现在选择列表 |
| `recipe.category` | `HOME` `MEAT` `VEGETABLE` `SOUP` `STAPLE` `COLD` `OTHER` | 家常菜/荤菜/素菜/汤羹/主食/凉菜/其他 |
| `recipe.status` | `ENABLED` / `DISABLED` | 停用后不可新增到计划 |
| `meal_plan.status` | `DRAFT` / `CONFIRMED` / `COMPLETED` | 草稿/已确认/已完成 |
| `shopping_list.status` | `ACTIVE` / `DONE` | 进行中/已完成 |
| `shopping_list_item.status` | `PENDING` / `PURCHASED` / `SKIPPED` | 待购/已购/不买 |
| `shopping_list_item.skip_reason` | `PANTRY` / `OWNED` | 常备不买 / 家里已有 |

单位与取整规则：`克`、`毫升` → HALF_UP 保留 2 位；其余计数单位 → 向上取整到整数（详见需求 BR-03）。

## 5. 字段设计

> 命名规则：数据库 `snake_case`；Java 属性与 JSON 字段为 `camelCase`，由 MyBatis-Plus 下划线转驼峰自动映射。
> **显式例外**：`is_pantry → pantry`、`is_preset → preset`（Java 字段加 `@TableField`）；其余无例外。
> JSON 字段名 = Java 属性名（Jackson 默认），所有响应/请求 DTO 必须遵守。
> XML 自定义查询不要依赖自动驼峰映射这两个字段，需显式 `AS pantry` / `AS preset` 或使用 `resultMap`。

### 5.1 `app_user` 用户

| 字段 | 类型 | 可空 | 默认 | Java 属性 | 说明 |
| --- | --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | id | 主键 |
| openid | VARCHAR(64) | 否 | - | openid | 微信 openid，唯一 |
| unionid | VARCHAR(64) | 是 | NULL | unionid | 预留，不返回前端 |
| nickname | VARCHAR(32) | 是 | NULL | nickname | 昵称 |
| avatar_url | VARCHAR(512) | 是 | NULL | avatarUrl | 头像 URL |
| last_login_at | DATETIME | 是 | NULL | lastLoginAt | 最近登录时间 |
| created_at | DATETIME | 否 | CURRENT_TIMESTAMP | createdAt | 创建时间 |
| updated_at | DATETIME | 否 | CURRENT_TIMESTAMP | updatedAt | 更新时间 |

约束：`UNIQUE(openid)`。

### 5.2 `couple_space` 双人空间

| 字段 | 类型 | 可空 | 默认 | Java 属性 | 说明 |
| --- | --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | id | 主键 |
| name | VARCHAR(32) | 否 | 我们的小家 | name | 空间名 |
| invite_code | CHAR(6) | 否 | - | inviteCode | 邀请码，大写 |
| member_count | TINYINT UNSIGNED | 否 | 0 | memberCount | 成员数缓存，0–2 |
| created_by | BIGINT UNSIGNED | 否 | - | createdBy | 创建者用户 ID |
| created_at | DATETIME | 否 | CURRENT_TIMESTAMP | createdAt | 创建时间 |
| updated_at | DATETIME | 否 | CURRENT_TIMESTAMP | updatedAt | 更新时间 |

约束：`UNIQUE(invite_code)`；`CHECK(member_count BETWEEN 0 AND 2)`。

### 5.3 `couple_space_member` 空间成员

| 字段 | 类型 | 可空 | 默认 | Java 属性 | 说明 |
| --- | --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | id | 主键 |
| space_id | BIGINT UNSIGNED | 否 | - | spaceId | 空间 ID |
| user_id | BIGINT UNSIGNED | 否 | - | userId | 用户 ID |
| member_role | VARCHAR(16) | 否 | MEMBER | memberRole | CREATOR / MEMBER |
| joined_at | DATETIME | 否 | CURRENT_TIMESTAMP | joinedAt | 加入时间 |

约束：`UNIQUE(space_id, user_id)`；**`UNIQUE(user_id)` 保证一人一空间**；FK `space_id` 级联、`user_id` 限制。

### 5.4 `ingredient` 标准食材

| 字段 | 类型 | 可空 | 默认 | Java 属性 | 说明 |
| --- | --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | id | 主键 |
| name | VARCHAR(32) | 否 | - | name | 唯一名称 |
| category | VARCHAR(16) | 否 | - | category | 分类 |
| unit | VARCHAR(8) | 否 | - | unit | 固定单位 |
| is_pantry | TINYINT(1) | 否 | 0 | pantry | 是否常备调料 |
| status | VARCHAR(16) | 否 | ENABLED | status | 启用状态 |
| sort | INT | 否 | 0 | sort | 展示排序 |
| created_at | DATETIME | 否 | CURRENT_TIMESTAMP | createdAt | 创建时间 |
| updated_at | DATETIME | 否 | CURRENT_TIMESTAMP | updatedAt | 更新时间 |

约束：`UNIQUE(name)`。

### 5.5 `recipe` 菜谱

| 字段 | 类型 | 可空 | 默认 | Java 属性 | 说明 |
| --- | --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | id | 主键 |
| space_id | BIGINT UNSIGNED | 是 | NULL | spaceId | NULL=系统预置 |
| name | VARCHAR(64) | 否 | - | name | 菜名 |
| category | VARCHAR(16) | 否 | - | category | 分类 |
| image_url | VARCHAR(512) | 是 | NULL | imageUrl | 图片 URL 或 uni-app `static` 包内路径 |
| cook_minutes | SMALLINT UNSIGNED | 否 | 0 | cookMinutes | 烹饪分钟 |
| base_servings | TINYINT UNSIGNED | 否 | 2 | baseServings | 配方基准人数 |
| description | VARCHAR(500) | 是 | NULL | description | 简介/做法提示 |
| is_preset | TINYINT(1) | 否 | 0 | preset | 是否预置 |
| status | VARCHAR(16) | 否 | ENABLED | status | 启用状态 |
| created_at | DATETIME | 否 | CURRENT_TIMESTAMP | createdAt | 创建时间 |
| updated_at | DATETIME | 否 | CURRENT_TIMESTAMP | updatedAt | 更新时间 |

约束：`CHECK((is_preset=1 AND space_id IS NULL) OR (is_preset=0 AND space_id IS NOT NULL))`；`CHECK(base_servings BETWEEN 1 AND 4)`；FK `space_id` 级联。

### 5.6 `recipe_ingredient` 菜谱配方

| 字段 | 类型 | 可空 | 默认 | Java 属性 | 说明 |
| --- | --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | id | 主键 |
| recipe_id | BIGINT UNSIGNED | 否 | - | recipeId | 菜谱 ID |
| ingredient_id | BIGINT UNSIGNED | 否 | - | ingredientId | 标准食材 ID |
| quantity | DECIMAL(10,2) | 否 | - | quantity | 基准人数下的数量 |
| sort | INT | 否 | 0 | sort | 展示排序 |

约束：`UNIQUE(recipe_id, ingredient_id)`；`CHECK(quantity > 0)`；FK recipe 级联、ingredient 限制。

### 5.7 `meal_plan` 晚餐计划

| 字段 | 类型 | 可空 | 默认 | Java 属性 | 说明 |
| --- | --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | id | 主键 |
| space_id | BIGINT UNSIGNED | 否 | - | spaceId | 空间 ID |
| plan_date | DATE | 否 | - | planDate | 用餐日期 |
| servings | TINYINT UNSIGNED | 否 | 2 | servings | 用餐人数 1–4 |
| status | VARCHAR(16) | 否 | DRAFT | status | 计划状态 |
| remark | VARCHAR(200) | 是 | NULL | remark | 备注 |
| version | INT UNSIGNED | 否 | 0 | version | 乐观锁版本 |
| confirmed_at | DATETIME | 是 | NULL | confirmedAt | 确认时间 |
| completed_at | DATETIME | 是 | NULL | completedAt | 完成时间 |
| created_by | BIGINT UNSIGNED | 否 | - | createdBy | 创建人 |
| created_at | DATETIME | 否 | CURRENT_TIMESTAMP | createdAt | 创建时间 |
| updated_at | DATETIME | 否 | CURRENT_TIMESTAMP | updatedAt | 更新时间 |

约束：`UNIQUE(space_id, plan_date)`（A1 假设）；`CHECK(servings BETWEEN 1 AND 4)`；FK space 级联。

### 5.8 `meal_plan_item` 计划菜品

| 字段 | 类型 | 可空 | 默认 | Java 属性 | 说明 |
| --- | --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | id | 主键 |
| plan_id | BIGINT UNSIGNED | 否 | - | planId | 计划 ID |
| recipe_id | BIGINT UNSIGNED | 否 | - | recipeId | 菜谱 ID |
| sort | INT | 否 | 0 | sort | 展示顺序 |
| created_at | DATETIME | 否 | CURRENT_TIMESTAMP | createdAt | 创建时间 |

约束：`UNIQUE(plan_id, recipe_id)`；FK plan 级联、recipe 限制。

### 5.9 `shopping_list` 采购清单

| 字段 | 类型 | 可空 | 默认 | Java 属性 | 说明 |
| --- | --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | id | 主键 |
| space_id | BIGINT UNSIGNED | 否 | - | spaceId | 空间 ID（冗余，便于权限过滤） |
| plan_id | BIGINT UNSIGNED | 否 | - | planId | 计划 ID，唯一 |
| status | VARCHAR(16) | 否 | ACTIVE | status | ACTIVE / DONE |
| plan_version | INT UNSIGNED | 否 | - | planVersion | 生成时的计划 version |
| generated_at | DATETIME | 否 | - | generatedAt | 最近生成时间 |
| completed_at | DATETIME | 是 | NULL | completedAt | 全部买完/归档时间 |
| version | INT UNSIGNED | 否 | 0 | version | 清单版本（每次重新生成 +1） |
| created_at | DATETIME | 否 | CURRENT_TIMESTAMP | createdAt | 创建时间 |
| updated_at | DATETIME | 否 | CURRENT_TIMESTAMP | updatedAt | 更新时间 |

约束：`UNIQUE(plan_id)`；FK space 级联、plan 级联。

### 5.10 `shopping_list_item` 清单项

| 字段 | 类型 | 可空 | 默认 | Java 属性 | 说明 |
| --- | --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | id | 主键 |
| list_id | BIGINT UNSIGNED | 否 | - | listId | 清单 ID |
| ingredient_id | BIGINT UNSIGNED | 否 | - | ingredientId | 标准食材 ID |
| required_qty | DECIMAL(10,2) | 否 | - | requiredQty | 合并后数量 |
| unit | VARCHAR(8) | 否 | - | unit | 单位快照 |
| status | VARCHAR(16) | 否 | PENDING | status | PENDING / PURCHASED / SKIPPED |
| skip_reason | VARCHAR(16) | 是 | NULL | skipReason | PANTRY / OWNED |
| is_pantry | TINYINT(1) | 否 | 0 | pantry | 生成时是否常备 |
| note | VARCHAR(100) | 是 | NULL | note | 采购备注 |
| purchased_at | DATETIME | 是 | NULL | purchasedAt | 标记已购时间 |
| created_at | DATETIME | 否 | CURRENT_TIMESTAMP | createdAt | 创建时间 |
| updated_at | DATETIME | 否 | CURRENT_TIMESTAMP | updatedAt | 更新时间 |

约束：`UNIQUE(list_id, ingredient_id)`；`CHECK(required_qty > 0)`；`CHECK((status='SKIPPED' AND skip_reason IS NOT NULL AND skip_reason IN ('PANTRY','OWNED')) OR (status<>'SKIPPED' AND skip_reason IS NULL))`；FK list 级联、ingredient 限制。

## 6. 完整 DDL

```sql
-- =============================================================
-- 今晚吃什么 MVP · schema.sql
-- 适用：MySQL 8.0.30+，空库执行；生产执行前请备份
-- =============================================================
CREATE DATABASE IF NOT EXISTS `dinner_plan`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE `dinner_plan`;
SET NAMES utf8mb4;

-- 1. 用户
CREATE TABLE `app_user` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `openid`        VARCHAR(64)     NOT NULL COMMENT '微信 openid',
  `unionid`       VARCHAR(64)     DEFAULT NULL COMMENT '微信 unionid',
  `nickname`      VARCHAR(32)     DEFAULT NULL COMMENT '昵称',
  `avatar_url`    VARCHAR(512)    DEFAULT NULL COMMENT '头像 URL',
  `last_login_at` DATETIME        DEFAULT NULL COMMENT '最近登录时间',
  `created_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_app_user_openid` (`openid`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户';

-- 2. 双人空间
CREATE TABLE `couple_space` (
  `id`           BIGINT UNSIGNED  NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`         VARCHAR(32)      NOT NULL DEFAULT '我们的小家' COMMENT '空间名',
  `invite_code`  CHAR(6)          NOT NULL COMMENT '6 位邀请码（大写）',
  `member_count` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '成员数 0-2',
  `created_by`   BIGINT UNSIGNED  NOT NULL COMMENT '创建者用户 ID',
  `created_at`   DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`   DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_couple_space_invite_code` (`invite_code`),
  KEY `idx_couple_space_created_by` (`created_by`),
  CONSTRAINT `chk_couple_space_member_count` CHECK (`member_count` BETWEEN 0 AND 2)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='双人空间';

-- 3. 空间成员（一个用户最多一个空间）
CREATE TABLE `couple_space_member` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `space_id`    BIGINT UNSIGNED NOT NULL COMMENT '空间 ID',
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '用户 ID',
  `member_role` VARCHAR(16)     NOT NULL DEFAULT 'MEMBER' COMMENT 'CREATOR / MEMBER',
  `joined_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '加入时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_csm_space_user` (`space_id`, `user_id`),
  UNIQUE KEY `uk_csm_user` (`user_id`),
  CONSTRAINT `fk_csm_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_csm_user`  FOREIGN KEY (`user_id`)  REFERENCES `app_user` (`id`)     ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='空间成员';

-- 4. 标准食材
CREATE TABLE `ingredient` (
  `id`         BIGINT UNSIGNED  NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`       VARCHAR(32)      NOT NULL COMMENT '食材名称',
  `category`   VARCHAR(16)      NOT NULL COMMENT '分类',
  `unit`       VARCHAR(8)       NOT NULL COMMENT '固定单位',
  `is_pantry`  TINYINT(1)       NOT NULL DEFAULT 0 COMMENT '是否常备调料',
  `status`     VARCHAR(16)      NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED',
  `sort`       INT              NOT NULL DEFAULT 0 COMMENT '排序',
  `created_at` DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ingredient_name` (`name`),
  KEY `idx_ingredient_category_status` (`category`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='标准食材';

-- 5. 菜谱
CREATE TABLE `recipe` (
  `id`            BIGINT UNSIGNED  NOT NULL AUTO_INCREMENT COMMENT '主键',
  `space_id`      BIGINT UNSIGNED  DEFAULT NULL COMMENT 'NULL=系统预置',
  `name`          VARCHAR(64)      NOT NULL COMMENT '菜名',
  `category`      VARCHAR(16)      NOT NULL COMMENT '分类',
  `image_url`     VARCHAR(512)     DEFAULT NULL COMMENT '图片 URL / static 包内路径',
  `cook_minutes`  SMALLINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '烹饪分钟',
  `base_servings` TINYINT UNSIGNED NOT NULL DEFAULT 2 COMMENT '配方基准人数',
  `description`   VARCHAR(500)     DEFAULT NULL COMMENT '简介',
  `is_preset`     TINYINT(1)       NOT NULL DEFAULT 0 COMMENT '是否预置',
  `status`        VARCHAR(16)      NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED',
  `created_at`    DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`    DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_recipe_space_status` (`space_id`, `status`),
  KEY `idx_recipe_visibility` (`status`, `is_preset`, `category`),
  CONSTRAINT `fk_recipe_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_recipe_preset_space` CHECK (
    (`is_preset` = 1 AND `space_id` IS NULL) OR (`is_preset` = 0 AND `space_id` IS NOT NULL)
  ),
  CONSTRAINT `chk_recipe_base_servings` CHECK (`base_servings` BETWEEN 1 AND 4)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='菜谱';

-- 6. 菜谱配方
CREATE TABLE `recipe_ingredient` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `recipe_id`     BIGINT UNSIGNED NOT NULL COMMENT '菜谱 ID',
  `ingredient_id` BIGINT UNSIGNED NOT NULL COMMENT '标准食材 ID',
  `quantity`      DECIMAL(10,2)   NOT NULL COMMENT '基准人数下的数量',
  `sort`          INT             NOT NULL DEFAULT 0 COMMENT '排序',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ri_recipe_ingredient` (`recipe_id`, `ingredient_id`),
  KEY `idx_ri_ingredient` (`ingredient_id`),
  CONSTRAINT `fk_ri_recipe`     FOREIGN KEY (`recipe_id`)     REFERENCES `recipe` (`id`)     ON DELETE CASCADE,
  CONSTRAINT `fk_ri_ingredient` FOREIGN KEY (`ingredient_id`) REFERENCES `ingredient` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `chk_ri_quantity` CHECK (`quantity` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='菜谱配方';

-- 7. 晚餐计划
CREATE TABLE `meal_plan` (
  `id`           BIGINT UNSIGNED  NOT NULL AUTO_INCREMENT COMMENT '主键',
  `space_id`     BIGINT UNSIGNED  NOT NULL COMMENT '空间 ID',
  `plan_date`    DATE             NOT NULL COMMENT '用餐日期',
  `servings`     TINYINT UNSIGNED NOT NULL DEFAULT 2 COMMENT '用餐人数 1-4',
  `status`       VARCHAR(16)      NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT / CONFIRMED / COMPLETED',
  `remark`       VARCHAR(200)     DEFAULT NULL COMMENT '备注',
  `version`      INT UNSIGNED     NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  `confirmed_at` DATETIME         DEFAULT NULL COMMENT '确认时间',
  `completed_at` DATETIME         DEFAULT NULL COMMENT '完成时间',
  `created_by`   BIGINT UNSIGNED  NOT NULL COMMENT '创建人',
  `created_at`   DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`   DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_meal_plan_space_date` (`space_id`, `plan_date`),
  KEY `idx_meal_plan_space_status_date` (`space_id`, `status`, `plan_date`),
  CONSTRAINT `fk_meal_plan_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_meal_plan_servings` CHECK (`servings` BETWEEN 1 AND 4)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='晚餐计划';

-- 8. 计划菜品
CREATE TABLE `meal_plan_item` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `plan_id`    BIGINT UNSIGNED NOT NULL COMMENT '计划 ID',
  `recipe_id`  BIGINT UNSIGNED NOT NULL COMMENT '菜谱 ID',
  `sort`       INT             NOT NULL DEFAULT 0 COMMENT '排序',
  `created_at` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mpi_plan_recipe` (`plan_id`, `recipe_id`),
  KEY `idx_mpi_recipe` (`recipe_id`),
  CONSTRAINT `fk_mpi_plan`   FOREIGN KEY (`plan_id`)   REFERENCES `meal_plan` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_mpi_recipe` FOREIGN KEY (`recipe_id`) REFERENCES `recipe` (`id`)    ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='计划菜品';

-- 9. 采购清单（一个计划最多一份）
CREATE TABLE `shopping_list` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `space_id`     BIGINT UNSIGNED NOT NULL COMMENT '空间 ID',
  `plan_id`      BIGINT UNSIGNED NOT NULL COMMENT '计划 ID',
  `status`       VARCHAR(16)     NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / DONE',
  `plan_version` INT UNSIGNED    NOT NULL COMMENT '生成时的计划 version',
  `generated_at` DATETIME        NOT NULL COMMENT '最近生成时间',
  `completed_at` DATETIME        DEFAULT NULL COMMENT '完成时间',
  `version`      INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '清单版本，每次重新生成 +1',
  `created_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shopping_list_plan` (`plan_id`),
  KEY `idx_shopping_list_space_status` (`space_id`, `status`),
  CONSTRAINT `fk_shopping_list_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_shopping_list_plan`  FOREIGN KEY (`plan_id`)  REFERENCES `meal_plan` (`id`)     ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='采购清单';

-- 10. 清单项
CREATE TABLE `shopping_list_item` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `list_id`       BIGINT UNSIGNED NOT NULL COMMENT '清单 ID',
  `ingredient_id` BIGINT UNSIGNED NOT NULL COMMENT '标准食材 ID',
  `required_qty`  DECIMAL(10,2)   NOT NULL COMMENT '合并后数量',
  `unit`          VARCHAR(8)      NOT NULL COMMENT '单位快照',
  `status`        VARCHAR(16)     NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / PURCHASED / SKIPPED',
  `skip_reason`   VARCHAR(16)     DEFAULT NULL COMMENT 'PANTRY / OWNED',
  `is_pantry`     TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '生成时是否常备',
  `note`          VARCHAR(100)    DEFAULT NULL COMMENT '采购备注',
  `purchased_at`  DATETIME        DEFAULT NULL COMMENT '标记已购时间',
  `created_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sli_list_ingredient` (`list_id`, `ingredient_id`),
  KEY `idx_sli_ingredient` (`ingredient_id`),
  KEY `idx_sli_list_status` (`list_id`, `status`),
  CONSTRAINT `fk_sli_list`       FOREIGN KEY (`list_id`)       REFERENCES `shopping_list` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_sli_ingredient` FOREIGN KEY (`ingredient_id`) REFERENCES `ingredient` (`id`)    ON DELETE RESTRICT,
  CONSTRAINT `chk_sli_required_qty` CHECK (`required_qty` > 0),
  CONSTRAINT `chk_sli_skip_reason` CHECK (
    (`status` = 'SKIPPED' AND `skip_reason` IS NOT NULL AND `skip_reason` IN ('PANTRY', 'OWNED'))
    OR (`status` <> 'SKIPPED' AND `skip_reason` IS NULL)
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='采购清单项';
```

## 7. 索引与约束说明

| 约束/索引 | 作用 |
| --- | --- |
| `uk_csm_user(user_id)` | 一人一空间（A2），从数据库层阻止重复加入 |
| `chk_couple_space_member_count` | 成员数只允许 0–2 |
| `uk_meal_plan_space_date` | 同空间同天唯一计划（A1），并发重复创建兜底 |
| `uk_shopping_list_plan` | 一计划一清单，幂等核心 |
| `uk_sli_list_ingredient` | 一清单同食材唯一，合并幂等核心 |
| `uk_ri_recipe_ingredient` | 同一菜谱不重复配同一食材 |
| `uk_ingredient_name` | 标准食材名称唯一，保证合并口径唯一 |
| `chk_recipe_preset_space` | 预置菜谱必须无空间，自建必须有空间 |
| `chk_sli_skip_reason` | 不买必须有原因；非不买不允许有原因 |
| `idx_meal_plan_space_status_date` | 历史/今日计划列表 |
| `idx_recipe_visibility` | 菜谱列表（启用 + 预置 + 分类） |

**关于外键**：本期保留外键，用数据库保证引用完整性与级联删除（删草稿计划会级联删清单/清单项）；生产环境禁止手工删空间/菜谱。若后续分库或批量归档，可评估移除。

`shopping_list.space_id` 是查询冗余字段，必须等于所属计划的 `space_id`，由服务层写入时保证；未加 `(plan_id, space_id)` 复合外键，避免额外索引与维护成本。

## 8. 关键 SQL 设计

### 8.1 为什么在 Java 里合并，而不是 SQL `GROUP BY`

- 需要按单位类型取整（计数单位向上取整），SQL 里写要按 `unit` 分支，难维护；
- 需要保留/更新已有清单项状态，本质是「读—算—upsert」，不是单条聚合 SQL；
- 数据量 ≤ 8 道菜 × 15 种食材 = 120 行，Java 聚合无性能压力，且可用纯单元测试覆盖。

### 8.2 公式

```text
scale       = meal_plan.servings / recipe.base_servings      // 保留 4 位
lineQty     = recipe_ingredient.quantity × scale
mergedQty   = Σ lineQty (同一 ingredient_id)
finalQty    = 计数单位 ? CEILING(mergedQty) : HALF_UP(mergedQty, 2)
```

中间计算用 `BigDecimal`，禁止 `double`。

### 8.3 生成清单的事务伪代码

```text
BEGIN;
  SELECT * FROM meal_plan
   WHERE id = :planId AND space_id = :spaceId
   FOR UPDATE;                                   -- 行锁，串行化并发生成

  校验 status = 'CONFIRMED'，否则 40903
  读取 meal_plan_item JOIN recipe_ingredient JOIN ingredient
  merged = QuantityAggregator.aggregate(plan, recipes)

  INSERT INTO shopping_list
    (space_id, plan_id, status, plan_version, generated_at, version)
  VALUES (:spaceId, :planId, 'ACTIVE', :planVersion, NOW(), 0) AS new
  ON DUPLICATE KEY UPDATE
    plan_version = new.plan_version,
    generated_at = new.generated_at,
    status       = 'ACTIVE',
    completed_at = NULL,
    version      = shopping_list.version + 1;

  SELECT id FROM shopping_list WHERE plan_id = :planId;

  FOR EACH merged item:
    INSERT INTO shopping_list_item
      (list_id, ingredient_id, required_qty, unit, status, skip_reason, is_pantry)
    VALUES
      (:listId, :ingredientId, :qty, :unit,
       :isPantry ? 'SKIPPED' : 'PENDING',
       :isPantry ? 'PANTRY' : NULL,
       :isPantry) AS new
    ON DUPLICATE KEY UPDATE
      required_qty = new.required_qty,
      unit         = new.unit,
      is_pantry    = new.is_pantry;               -- 不覆盖 status/skip_reason/note/purchased_at

  DELETE FROM shopping_list_item
   WHERE list_id = :listId
     AND ingredient_id NOT IN (:mergedIds);

  重算：pendingCount、list.status、completed_at
COMMIT;
```

> 注意：`INSERT ... VALUES (...) AS new ON DUPLICATE KEY UPDATE` 需要 MySQL 8.0.19+；我们假设 8.0.30+。若使用 8.0.19 以下，改用 `VALUES(col)`（已废弃但可用）。

### 8.4 并发加入空间

```sql
-- 1) 原子占位，满员则影响行数 0
UPDATE couple_space
   SET member_count = member_count + 1
 WHERE id = :spaceId
   AND member_count < 2;

-- 2) 插入成员；uk_csm_user 防止一人多空间
INSERT INTO couple_space_member (space_id, user_id, member_role)
VALUES (:spaceId, :userId, 'MEMBER');
```

任一步失败整体回滚。

### 8.5 计划状态流转（条件更新 + 乐观锁）

```sql
UPDATE meal_plan
   SET status = 'CONFIRMED',
       confirmed_at = NOW(),
       version = version + 1
 WHERE id = :planId
   AND space_id = :spaceId
   AND status = 'DRAFT'
   AND version = :version;
```

影响行数 = 0 时，再查一次区分：不存在（40401）、状态不对（40903）、版本冲突（40904，返回最新 version）。

### 8.6 历史与推荐

```sql
-- 历史
SELECT id, plan_date, servings, status, created_at
  FROM meal_plan
 WHERE space_id = :spaceId
   AND status = 'COMPLETED'
   AND (:from IS NULL OR plan_date >= :from)
   AND (:to   IS NULL OR plan_date <= :to)
 ORDER BY plan_date DESC, id DESC
 LIMIT :offset, :size;

-- 推荐候选：最近 7 天已完成计划出现过的菜谱
SELECT DISTINCT mpi.recipe_id
  FROM meal_plan_item mpi
  JOIN meal_plan mp ON mp.id = mpi.plan_id
 WHERE mp.space_id = :spaceId
   AND mp.status = 'COMPLETED'
   AND mp.plan_date >= DATE_SUB(CURDATE(), INTERVAL 7 DAY);

-- 随机（菜谱量 < 100，可接受）
SELECT * FROM recipe
 WHERE status = 'ENABLED'
   AND (is_preset = 1 OR space_id = :spaceId)
   AND id NOT IN (:excludedIds)
 ORDER BY RAND()
 LIMIT :count;
```

### 8.7 清单过期判断

```text
stale = (plan.status == 'CONFIRMED')
        && (shoppingList.planVersion != plan.version)
```

## 9. 示例数据（节选）

> 完整种子数据在 P0 的 `db/seed.sql`：约 20 种食材、10 道预置菜谱。以下为固定验收用例所需最小集，仅用于空库演示；正式 `seed.sql` 会为 `recipe_ingredient` 写固定 ID 并使用 `ON DUPLICATE KEY UPDATE`，保证可重复执行。

```sql
INSERT INTO `ingredient` (`id`, `name`, `category`, `unit`, `is_pantry`, `status`, `sort`) VALUES
  (1, '番茄',   'VEGETABLE', '克',   0, 'ENABLED', 10),
  (2, '鸡蛋',   'EGG_DAIRY', '个',   0, 'ENABLED', 20),
  (3, '牛腩',   'MEAT',      '克',   0, 'ENABLED', 30),
  (4, '姜',     'SEASONING', '克',   0, 'ENABLED', 40),
  (5, '食用油', 'SEASONING', '毫升', 1, 'ENABLED', 50),
  (6, '盐',     'SEASONING', '克',   1, 'ENABLED', 60),
  (7, '白糖',   'SEASONING', '克',   1, 'ENABLED', 70),
  (8, '生抽',   'SEASONING', '毫升', 1, 'ENABLED', 80),
  (9, '西兰花', 'VEGETABLE', '克',   0, 'ENABLED', 90),
  (10, '蒜',    'SEASONING', '克',   0, 'ENABLED', 100);

INSERT INTO `recipe`
  (`id`, `space_id`, `name`, `category`, `image_url`, `cook_minutes`, `base_servings`, `description`, `is_preset`, `status`) VALUES
  (1, NULL, '番茄炒蛋', 'HOME', '/static/recipes/tomato-egg.jpg', 15, 2, '酸甜下饭，10 分钟出锅', 1, 'ENABLED'),
  (2, NULL, '番茄牛腩', 'HOME', '/static/recipes/tomato-beef.jpg', 90, 2, '周末慢炖，汤汁拌饭',   1, 'ENABLED'),
  (3, NULL, '蒜蓉西兰花', 'VEGETABLE', '/static/recipes/broccoli.jpg', 10, 2, '清爽快手', 1, 'ENABLED');

INSERT INTO `recipe_ingredient` (`recipe_id`, `ingredient_id`, `quantity`, `sort`) VALUES
  (1, 1, 300, 1), (1, 2, 3, 2), (1, 5, 15, 3), (1, 6, 3, 4), (1, 7, 5, 5),
  (2, 3, 500, 1), (2, 1, 400, 2), (2, 4, 10, 3), (2, 6, 3, 4), (2, 8, 15, 5), (2, 5, 10, 6),
  (3, 9, 400, 1), (3, 10, 15, 2), (3, 6, 2, 3), (3, 5, 10, 4);
```

计算校验（2 人）：番茄 700 克、鸡蛋 3 个、牛腩 500 克、姜 10 克、食用油 25 毫升、盐 6 克、白糖 5 克、生抽 15 毫升。常备 4 项默认 `SKIPPED/PANTRY`，其余 4 项 `PENDING`。

## 10. 数据初始化与运维

- 初始化顺序：`schema.sql` → `seed.sql`；`seed.sql` 可重复执行（固定 ID + `ON DUPLICATE KEY UPDATE`）。
- 本地重置：`DROP DATABASE dinner_plan;` 后重新执行，不做增量迁移工具（MVP 单环境）。
- 上线后如加字段，使用手工 `ALTER TABLE` 脚本并记录在 `db/migrations/`，不引入 Flyway。
- 备份：每日 `mysqldump --single-transaction`，保留 7 天。
- 健康检查 SQL：`SELECT 1`；业务一致性巡检（可选）：成员数缓存与实际成员数不一致的空间。

## 11. 已知限制

| 限制 | 影响 | 后续方案 |
| --- | --- | --- |
| 菜名/食材名未快照 | 改名后历史显示新名字 | 加 `recipe_name_snapshot` / `ingredient_name_snapshot` |
| 一人一空间唯一键 | 无法切换/退出空间 | 移除 `uk_csm_user`，增加当前空间概念 |
| 清单状态为应用维护 | 理论上可能与明细不一致 | 定时/查询时重算兜底 |
| `member_count` 冗余 | 极端故障可能不准 | 事务内维护；提供巡检 SQL |
| 日期无餐次维度 | 一天只能一份晚餐 | 增加 `meal_type` 并调整唯一键 |
