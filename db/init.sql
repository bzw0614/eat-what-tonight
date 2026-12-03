-- =============================================================
-- 今晚吃什么 · 最终初始化脚本
-- 适用：MySQL 8.0.30+，空库执行一次
-- 包含：22 张表 + 积分/连续奖励/卡券默认数据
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
  `nickname`      VARCHAR(32)     DEFAULT NULL COMMENT '昵称',
  `avatar_url`    VARCHAR(512)    DEFAULT NULL COMMENT '头像 URL',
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
  `created_at`   DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`   DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_couple_space_invite_code` (`invite_code`),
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
  UNIQUE KEY `uk_csm_user` (`user_id`),
  KEY `idx_csm_space` (`space_id`),
  CONSTRAINT `fk_csm_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_csm_user`  FOREIGN KEY (`user_id`)  REFERENCES `app_user` (`id`)     ON DELETE RESTRICT,
  CONSTRAINT `chk_csm_member_role` CHECK (`member_role` IN ('CREATOR', 'MEMBER'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='空间成员';

-- 4. 空间食材
CREATE TABLE `ingredient` (
  `id`         BIGINT UNSIGNED  NOT NULL AUTO_INCREMENT COMMENT '主键',
  `space_id`   BIGINT UNSIGNED  NOT NULL COMMENT '所属空间',
  `name`       VARCHAR(32)      NOT NULL COMMENT '食材名称',
  `category`   VARCHAR(16)      NOT NULL COMMENT '分类',
  `unit`       VARCHAR(8)       NOT NULL COMMENT '固定单位',
  `is_pantry`  TINYINT(1)       NOT NULL DEFAULT 0 COMMENT '是否常备调料',
  `status`     VARCHAR(16)      NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED',
  `sort`       INT              NOT NULL DEFAULT 0 COMMENT '排序',
  `created_at` DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ingredient_space_name` (`space_id`, `name`),
  KEY `idx_ingredient_space_category_status` (`space_id`, `category`, `status`),
  CONSTRAINT `fk_ingredient_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_ingredient_status` CHECK (`status` IN ('ENABLED', 'DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='空间食材';

-- 4.1 冰箱库存（空间私有）
-- MVP 约束：一个空间一种食材一行，只记录一个参考保质期；多批次需要拆分批次表。
CREATE TABLE `fridge_item` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `space_id`      BIGINT UNSIGNED NOT NULL COMMENT '空间 ID',
  `ingredient_id` BIGINT UNSIGNED NOT NULL COMMENT '食材 ID',
  `zone`          VARCHAR(16)     NOT NULL DEFAULT 'REFRIGERATED' COMMENT 'REFRIGERATED / FROZEN',
  `quantity`      DECIMAL(10,2)   NOT NULL COMMENT '现有数量',
  `expiry_date`   DATE            NULL COMMENT '保质期，可空',
  `created_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fridge_space_ingredient` (`space_id`, `ingredient_id`),
  KEY `idx_fridge_space_expiry` (`space_id`, `expiry_date`),
  KEY `idx_fridge_space_zone` (`space_id`, `zone`),
  CONSTRAINT `fk_fridge_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_fridge_ingredient` FOREIGN KEY (`ingredient_id`) REFERENCES `ingredient` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `chk_fridge_quantity` CHECK (`quantity` > 0),
  CONSTRAINT `chk_fridge_zone` CHECK (`zone` IN ('REFRIGERATED', 'FROZEN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='空间冰箱库存';

-- 5. 菜谱（全部属于某个空间）
CREATE TABLE `recipe` (
  `id`            BIGINT UNSIGNED  NOT NULL AUTO_INCREMENT COMMENT '主键',
  `space_id`      BIGINT UNSIGNED  NOT NULL COMMENT '所属空间',
  `name`          VARCHAR(64)      NOT NULL COMMENT '菜名',
  `category_id`   BIGINT UNSIGNED  NOT NULL COMMENT '菜谱分类 ID',
  `image_url`     VARCHAR(512)     DEFAULT NULL COMMENT '图片 URL / static 包内路径',
  `cook_minutes`  SMALLINT UNSIGNED NOT NULL DEFAULT 30 COMMENT '烹饪分钟',
  `base_servings` TINYINT UNSIGNED NOT NULL DEFAULT 2 COMMENT '配方基准人数',
  `description`   VARCHAR(500)     DEFAULT NULL COMMENT '简介',
  `status`        VARCHAR(16)      NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED',
  `created_at`    DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`    DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_recipe_space_status` (`space_id`, `status`),
  KEY `idx_recipe_space_category` (`space_id`, `category_id`),
  CONSTRAINT `fk_recipe_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_recipe_base_servings` CHECK (`base_servings` BETWEEN 1 AND 4),
  CONSTRAINT `chk_recipe_cook_minutes` CHECK (`cook_minutes` BETWEEN 1 AND 240),
  CONSTRAINT `chk_recipe_status` CHECK (`status` IN ('ENABLED', 'DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='菜谱';

-- 5.1 空间菜谱分类
CREATE TABLE `recipe_category` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `space_id`   BIGINT UNSIGNED NOT NULL COMMENT '所属空间',
  `name`       VARCHAR(16)     NOT NULL COMMENT '分类名称',
  `sort`       INT             NOT NULL DEFAULT 0 COMMENT '排序',
  `created_at` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recipe_category_space_name` (`space_id`, `name`),
  UNIQUE KEY `uk_recipe_category_space_id` (`space_id`, `id`),
  KEY `idx_recipe_category_space_sort` (`space_id`, `sort`),
  CONSTRAINT `fk_recipe_category_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='空间菜谱分类';

-- 分类引用完整性：菜谱分类必须存在于同一空间
ALTER TABLE `recipe`
  ADD CONSTRAINT `fk_recipe_category`
  FOREIGN KEY (`space_id`, `category_id`)
  REFERENCES `recipe_category` (`space_id`, `id`)
  ON UPDATE CASCADE
  ON DELETE RESTRICT;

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

-- 6.1 菜谱烹饪步骤
CREATE TABLE `recipe_step` (
  `id`         BIGINT UNSIGNED  NOT NULL AUTO_INCREMENT COMMENT '主键',
  `recipe_id`  BIGINT UNSIGNED  NOT NULL COMMENT '菜谱 ID',
  `step_no`    SMALLINT UNSIGNED NOT NULL COMMENT '步骤序号，从 1 开始',
  `content`    VARCHAR(500)     NOT NULL COMMENT '步骤内容',
  `created_at` DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recipe_step_no` (`recipe_id`, `step_no`),
  KEY `idx_recipe_step_recipe` (`recipe_id`),
  CONSTRAINT `fk_recipe_step_recipe` FOREIGN KEY (`recipe_id`) REFERENCES `recipe` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_recipe_step_no` CHECK (`step_no` >= 1),
  CONSTRAINT `chk_recipe_step_content` CHECK (CHAR_LENGTH(TRIM(`content`)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='菜谱烹饪步骤';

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
  `created_at`   DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`   DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_meal_plan_space_date` (`space_id`, `plan_date`),
  KEY `idx_meal_plan_space_status_date` (`space_id`, `status`, `plan_date`),
  CONSTRAINT `fk_meal_plan_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_meal_plan_servings` CHECK (`servings` BETWEEN 1 AND 4),
  CONSTRAINT `chk_meal_plan_status` CHECK (`status` IN ('DRAFT', 'CONFIRMED', 'COMPLETED'))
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
  `created_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shopping_list_plan` (`plan_id`),
  KEY `idx_shopping_list_space_status` (`space_id`, `status`),
  CONSTRAINT `fk_shopping_list_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_shopping_list_plan`  FOREIGN KEY (`plan_id`)  REFERENCES `meal_plan` (`id`)     ON DELETE CASCADE,
  CONSTRAINT `chk_shopping_list_status` CHECK (`status` IN ('ACTIVE', 'DONE'))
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
  CONSTRAINT `chk_sli_status` CHECK (`status` IN ('PENDING', 'PURCHASED', 'SKIPPED')),
  CONSTRAINT `chk_sli_skip_reason` CHECK (
    (`status` = 'SKIPPED' AND `skip_reason` IS NOT NULL AND `skip_reason` IN ('PANTRY', 'OWNED'))
    OR (`status` <> 'SKIPPED' AND `skip_reason` IS NULL)
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='采购清单项';

-- 积分、每日劳动、卡券、通知
CREATE TABLE IF NOT EXISTS `daily_chore` (
  `id`                   BIGINT UNSIGNED  NOT NULL AUTO_INCREMENT COMMENT '主键',
  `space_id`             BIGINT UNSIGNED  NOT NULL COMMENT '空间 ID',
  `user_id`              BIGINT UNSIGNED  NOT NULL COMMENT '劳动用户',
  `action_type`          VARCHAR(16)      NOT NULL COMMENT 'COOK / WASH',
  `action_date`          DATE             NOT NULL COMMENT '劳动日期',
  `status`               VARCHAR(24)      NOT NULL DEFAULT 'PENDING_CONFIRMATION',
  `base_points`          INT UNSIGNED     NOT NULL DEFAULT 0,
  `bonus_points`         INT UNSIGNED     NOT NULL DEFAULT 0,
  `total_points`         INT UNSIGNED     NOT NULL DEFAULT 0,
  `streak_days`          INT UNSIGNED     NOT NULL DEFAULT 0,
  `confirmer_user_id`    BIGINT UNSIGNED  DEFAULT NULL,
  `confirm_available_at` DATETIME         NOT NULL,
  `confirm_deadline`     DATETIME         NOT NULL,
  `confirmed_at`         DATETIME         DEFAULT NULL,
  `reject_reason`        VARCHAR(200)     DEFAULT NULL,
  `created_at`           DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`           DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP
                         ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chore_space_date_action` (`space_id`, `action_date`, `action_type`),
  KEY `idx_chore_user_date` (`space_id`, `user_id`, `action_date`),
  KEY `idx_chore_pending` (`status`, `confirm_available_at`),
  CONSTRAINT `fk_chore_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_chore_user` FOREIGN KEY (`user_id`) REFERENCES `app_user` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_chore_confirmer` FOREIGN KEY (`confirmer_user_id`) REFERENCES `app_user` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_chore_action` CHECK (`action_type` IN ('COOK', 'WASH')),
  CONSTRAINT `chk_chore_status` CHECK (`status` IN ('PENDING_CONFIRMATION', 'CONFIRMED', 'REJECTED', 'EXPIRED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='每日做饭/刷碗记录';

CREATE TABLE IF NOT EXISTS `point_account` (
  `user_id`      BIGINT UNSIGNED NOT NULL,
  `space_id`     BIGINT UNSIGNED NOT NULL,
  `balance`      INT             NOT NULL DEFAULT 0,
  `total_earned` BIGINT UNSIGNED NOT NULL DEFAULT 0,
  `total_spent`  BIGINT UNSIGNED NOT NULL DEFAULT 0,
  `version`      INT UNSIGNED    NOT NULL DEFAULT 0,
  `created_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`user_id`),
  KEY `idx_point_account_space` (`space_id`),
  CONSTRAINT `fk_point_account_user` FOREIGN KEY (`user_id`) REFERENCES `app_user` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_point_account_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_point_balance` CHECK (`balance` >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户积分账户';

CREATE TABLE IF NOT EXISTS `point_transaction` (
  `id`                   BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `space_id`             BIGINT UNSIGNED NOT NULL,
  `user_id`              BIGINT UNSIGNED NOT NULL,
  `entry_type`           VARCHAR(32)     NOT NULL,
  `amount`               INT             NOT NULL,
  `balance_after`        INT             NOT NULL,
  `biz_type`             VARCHAR(32)     NOT NULL,
  `biz_id`               BIGINT UNSIGNED DEFAULT NULL,
  `group_no`             CHAR(36)        DEFAULT NULL,
  `counterparty_user_id` BIGINT UNSIGNED DEFAULT NULL,
  `remark`               VARCHAR(200)    DEFAULT NULL,
  `created_at`           DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_point_tx_idempotent` (`user_id`, `biz_type`, `biz_id`, `entry_type`),
  KEY `idx_point_tx_user_time` (`space_id`, `user_id`, `created_at`),
  KEY `idx_point_tx_group` (`group_no`),
  CONSTRAINT `fk_point_tx_user` FOREIGN KEY (`user_id`) REFERENCES `app_user` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_point_tx_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `chk_point_tx_amount` CHECK (`amount` <> 0),
  CONSTRAINT `chk_point_tx_balance` CHECK (`balance_after` >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='积分流水，只追加不修改';

CREATE TABLE IF NOT EXISTS `point_rule` (
  `action_type`              VARCHAR(16)  NOT NULL,
  `base_points`              INT UNSIGNED NOT NULL,
  `long_streak_after_days`   INT UNSIGNED NOT NULL DEFAULT 30,
  `long_streak_extra_points` INT UNSIGNED NOT NULL DEFAULT 5,
  `updated_at`               DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`action_type`),
  CONSTRAINT `chk_point_rule_action` CHECK (`action_type` IN ('COOK', 'WASH'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='做饭/刷碗基础积分规则';

CREATE TABLE IF NOT EXISTS `point_streak_bonus` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `action_type`  VARCHAR(16)      NOT NULL,
  `streak_day`   INT UNSIGNED     NOT NULL,
  `bonus_points` INT UNSIGNED     NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_streak_bonus` (`action_type`, `streak_day`),
  CONSTRAINT `chk_streak_action` CHECK (`action_type` IN ('COOK', 'WASH')),
  CONSTRAINT `chk_streak_day` CHECK (`streak_day` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='连续天数里程碑奖励';

CREATE TABLE IF NOT EXISTS `coupon_type` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `code`         VARCHAR(32)     NOT NULL,
  `name`         VARCHAR(32)     NOT NULL,
  `description`  VARCHAR(200)    DEFAULT NULL,
  `points_price` INT UNSIGNED    NOT NULL,
  `sort`         INT             NOT NULL DEFAULT 0,
  `status`       VARCHAR(16)     NOT NULL DEFAULT 'ENABLED',
  `created_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_coupon_type_code` (`code`),
  CONSTRAINT `chk_coupon_type_price` CHECK (`points_price` > 0),
  CONSTRAINT `chk_coupon_type_status` CHECK (`status` IN ('ENABLED', 'DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='兑换商城卡券类型';

CREATE TABLE IF NOT EXISTS `user_coupon` (
  `id`                          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `space_id`                    BIGINT UNSIGNED NOT NULL,
  `owner_user_id`               BIGINT UNSIGNED NOT NULL,
  `coupon_type_id`              BIGINT UNSIGNED NOT NULL,
  `points_cost`                 INT UNSIGNED    NOT NULL COMMENT '兑换时价格快照',
  `status`                      VARCHAR(24)     NOT NULL DEFAULT 'UNUSED',
  `request_no`                  VARCHAR(64)     NOT NULL COMMENT '兑换/使用幂等号',
  `counterparty_user_id`        BIGINT UNSIGNED DEFAULT NULL,
  `reject_reason`               VARCHAR(200)    DEFAULT NULL,
  `redeemed_at`                 DATETIME        NOT NULL,
  `used_at`                     DATETIME        DEFAULT NULL,
  `accepted_at`                 DATETIME        DEFAULT NULL,
  `accepted_by_user_id`         BIGINT UNSIGNED DEFAULT NULL,
  `completion_due_at`           DATETIME        DEFAULT NULL,
  `completion_confirm_deadline` DATETIME        DEFAULT NULL,
  `completion_result`           VARCHAR(16)     DEFAULT NULL,
  `completed_at`                DATETIME        DEFAULT NULL,
  `settled_at`                  DATETIME        DEFAULT NULL,
  `settlement_group_no`         CHAR(36)        DEFAULT NULL,
  `version`                     INT UNSIGNED    NOT NULL DEFAULT 0,
  `created_at`                  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`                  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_coupon_request` (`space_id`, `request_no`),
  KEY `idx_user_coupon_owner_status` (`space_id`, `owner_user_id`, `status`),
  KEY `idx_user_coupon_pending` (`status`, `completion_due_at`),
  CONSTRAINT `fk_user_coupon_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_user_coupon_owner` FOREIGN KEY (`owner_user_id`) REFERENCES `app_user` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_user_coupon_type` FOREIGN KEY (`coupon_type_id`) REFERENCES `coupon_type` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_user_coupon_counterparty` FOREIGN KEY (`counterparty_user_id`) REFERENCES `app_user` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_user_coupon_acceptor` FOREIGN KEY (`accepted_by_user_id`) REFERENCES `app_user` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_user_coupon_status` CHECK (`status` IN ('UNUSED', 'PENDING_ACCEPT', 'REJECTED', 'PENDING_COMPLETION', 'COMPLETED', 'FAILED', 'EXPIRED', 'CANCELLED')),
  CONSTRAINT `chk_user_coupon_result` CHECK (`completion_result` IS NULL OR `completion_result` IN ('DONE', 'NOT_DONE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户持有的卡券';

CREATE TABLE IF NOT EXISTS `notification` (
  `id`                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `space_id`          BIGINT UNSIGNED NOT NULL,
  `recipient_user_id` BIGINT UNSIGNED NOT NULL,
  `type`              VARCHAR(32)     NOT NULL,
  `title`             VARCHAR(64)     NOT NULL,
  `content`           VARCHAR(500)    DEFAULT NULL,
  `biz_type`          VARCHAR(32)     NOT NULL,
  `biz_id`            BIGINT UNSIGNED NOT NULL,
  `status`            VARCHAR(16)     NOT NULL DEFAULT 'PENDING',
  `scheduled_at`      DATETIME        NOT NULL,
  `sent_at`           DATETIME        DEFAULT NULL,
  `read_at`           DATETIME        DEFAULT NULL,
  `created_at`        DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_notification_due` (`status`, `scheduled_at`),
  KEY `idx_notification_recipient` (`recipient_user_id`, `status`, `created_at`),
  CONSTRAINT `fk_notification_space` FOREIGN KEY (`space_id`) REFERENCES `couple_space` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_notification_user` FOREIGN KEY (`recipient_user_id`) REFERENCES `app_user` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_notification_status` CHECK (`status` IN ('PENDING', 'SENT', 'READ', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='站内通知和定时提醒';

INSERT INTO `point_rule`
  (`action_type`, `base_points`, `long_streak_after_days`, `long_streak_extra_points`)
VALUES
  ('WASH', 10, 30, 5),
  ('COOK', 15, 30, 5)
ON DUPLICATE KEY UPDATE
  `base_points` = VALUES(`base_points`),
  `long_streak_after_days` = VALUES(`long_streak_after_days`),
  `long_streak_extra_points` = VALUES(`long_streak_extra_points`);

INSERT INTO `point_streak_bonus`
  (`action_type`, `streak_day`, `bonus_points`)
VALUES
  ('WASH', 3, 20), ('WASH', 7, 30), ('WASH', 15, 50), ('WASH', 30, 100),
  ('COOK', 3, 20), ('COOK', 7, 30), ('COOK', 15, 50), ('COOK', 30, 100)
ON DUPLICATE KEY UPDATE
  `bonus_points` = VALUES(`bonus_points`);

INSERT INTO `coupon_type`
  (`code`, `name`, `description`, `points_price`, `sort`, `status`)
VALUES
  ('HUG',         '抱抱券',     '兑换一次专属拥抱', 10, 10, 'ENABLED'),
  ('WASH',        '洗碗券',     '指定对方洗碗', 30, 20, 'ENABLED'),
  ('WASH_EXEMPT', '免洗金牌',   '本次洗碗豁免，另一方负责', 50, 30, 'ENABLED'),
  ('MILK_TEA',    '奶茶投喂券', '让对方给自己点一杯奶茶', 80, 40, 'ENABLED'),
  ('TAKEOUT',     '外卖券',     '可点一次外卖', 100, 50, 'ENABLED'),
  ('EAT_OUT',     '出去吃券',   '对方请客', 200, 60, 'ENABLED'),
  ('DATE',        '约会券',     '双方一起出去约会', 300, 70, 'ENABLED'),
  ('WISH',        '心愿实现券', '提出一个双方都能接受的心愿，由对方帮忙实现', 500, 80, 'ENABLED')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `description` = VALUES(`description`),
  `points_price` = VALUES(`points_price`),
  `sort` = VALUES(`sort`),
  `status` = VALUES(`status`);

-- 积分、每日劳动、卡券、通知字段注释
ALTER TABLE `coupon_type`
  MODIFY COLUMN `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  MODIFY COLUMN `code`         VARCHAR(32)     NOT NULL COMMENT '卡券唯一编码，如 WASH / HUG',
  MODIFY COLUMN `name`         VARCHAR(32)     NOT NULL COMMENT '卡券名称',
  MODIFY COLUMN `description`  VARCHAR(200)    DEFAULT NULL COMMENT '卡券使用说明',
  MODIFY COLUMN `points_price` INT UNSIGNED    NOT NULL COMMENT '兑换所需积分',
  MODIFY COLUMN `sort`         INT             NOT NULL DEFAULT 0 COMMENT '商城排序，越小越靠前',
  MODIFY COLUMN `status`       VARCHAR(16)     NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED / DISABLED',
  MODIFY COLUMN `created_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  MODIFY COLUMN `updated_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间';

ALTER TABLE `daily_chore`
  MODIFY COLUMN `status`               VARCHAR(24) NOT NULL DEFAULT 'PENDING_CONFIRMATION' COMMENT '状态：PENDING_CONFIRMATION / CONFIRMED / REJECTED / EXPIRED / CANCELLED',
  MODIFY COLUMN `base_points`          INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '基础积分，做饭 15，刷碗 10',
  MODIFY COLUMN `bonus_points`         INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '连续天数里程碑奖励',
  MODIFY COLUMN `total_points`         INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '确认后最终入账积分',
  MODIFY COLUMN `streak_days`          INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '确认时记录的连续天数',
  MODIFY COLUMN `confirmer_user_id`    BIGINT UNSIGNED DEFAULT NULL COMMENT '确认人用户 ID',
  MODIFY COLUMN `confirm_available_at` DATETIME NOT NULL COMMENT '允许对方确认的开始时间',
  MODIFY COLUMN `confirm_deadline`     DATETIME NOT NULL COMMENT '对方确认截止时间',
  MODIFY COLUMN `confirmed_at`         DATETIME DEFAULT NULL COMMENT '对方确认时间',
  MODIFY COLUMN `reject_reason`        VARCHAR(200) DEFAULT NULL COMMENT '拒绝原因',
  MODIFY COLUMN `created_at`           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  MODIFY COLUMN `updated_at`           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间';

ALTER TABLE `notification`
  MODIFY COLUMN `id`                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  MODIFY COLUMN `space_id`          BIGINT UNSIGNED NOT NULL COMMENT '空间 ID',
  MODIFY COLUMN `recipient_user_id` BIGINT UNSIGNED NOT NULL COMMENT '接收人用户 ID',
  MODIFY COLUMN `type`              VARCHAR(32) NOT NULL COMMENT '通知类型',
  MODIFY COLUMN `title`             VARCHAR(64) NOT NULL COMMENT '通知标题',
  MODIFY COLUMN `content`           VARCHAR(500) DEFAULT NULL COMMENT '通知正文',
  MODIFY COLUMN `biz_type`          VARCHAR(32) NOT NULL COMMENT '业务类型：DAILY_CHORE / USER_COUPON',
  MODIFY COLUMN `biz_id`            BIGINT UNSIGNED NOT NULL COMMENT '业务对象 ID',
  MODIFY COLUMN `status`            VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING / SENT / READ / CANCELLED',
  MODIFY COLUMN `scheduled_at`      DATETIME NOT NULL COMMENT '计划发送时间',
  MODIFY COLUMN `sent_at`           DATETIME DEFAULT NULL COMMENT '实际发送时间',
  MODIFY COLUMN `read_at`           DATETIME DEFAULT NULL COMMENT '阅读时间',
  MODIFY COLUMN `created_at`        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间';

ALTER TABLE `point_account`
  MODIFY COLUMN `user_id`      BIGINT UNSIGNED NOT NULL COMMENT '用户 ID',
  MODIFY COLUMN `space_id`     BIGINT UNSIGNED NOT NULL COMMENT '空间 ID',
  MODIFY COLUMN `balance`      INT NOT NULL DEFAULT 0 COMMENT '可用积分余额',
  MODIFY COLUMN `total_earned` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '累计获得积分',
  MODIFY COLUMN `total_spent`  BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '累计消耗积分',
  MODIFY COLUMN `version`      INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
  MODIFY COLUMN `created_at`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  MODIFY COLUMN `updated_at`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间';

ALTER TABLE `point_rule`
  MODIFY COLUMN `action_type`              VARCHAR(16) NOT NULL COMMENT '劳动类型：COOK / WASH',
  MODIFY COLUMN `base_points`              INT UNSIGNED NOT NULL COMMENT '每次劳动基础积分',
  MODIFY COLUMN `long_streak_after_days`   INT UNSIGNED NOT NULL DEFAULT 30 COMMENT '从第几天开始长期连续奖励',
  MODIFY COLUMN `long_streak_extra_points` INT UNSIGNED NOT NULL DEFAULT 5 COMMENT '长期连续每天额外积分',
  MODIFY COLUMN `updated_at`               DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间';

ALTER TABLE `point_streak_bonus`
  MODIFY COLUMN `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  MODIFY COLUMN `action_type`  VARCHAR(16) NOT NULL COMMENT '劳动类型：COOK / WASH',
  MODIFY COLUMN `streak_day`   INT UNSIGNED NOT NULL COMMENT '连续天数里程碑',
  MODIFY COLUMN `bonus_points` INT UNSIGNED NOT NULL COMMENT '达到该天数的额外奖励积分';

ALTER TABLE `point_transaction`
  MODIFY COLUMN `id`                   BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  MODIFY COLUMN `space_id`             BIGINT UNSIGNED NOT NULL COMMENT '空间 ID',
  MODIFY COLUMN `user_id`              BIGINT UNSIGNED NOT NULL COMMENT '积分所属用户 ID',
  MODIFY COLUMN `entry_type`           VARCHAR(32) NOT NULL COMMENT '流水类型，如 CHORE_BASE / COUPON_REDEEM',
  MODIFY COLUMN `amount`               INT NOT NULL COMMENT '积分变化，正数收入，负数支出',
  MODIFY COLUMN `balance_after`        INT NOT NULL COMMENT '本次变化后的余额',
  MODIFY COLUMN `biz_type`             VARCHAR(32) NOT NULL COMMENT '业务类型：DAILY_CHORE / USER_COUPON',
  MODIFY COLUMN `biz_id`               BIGINT UNSIGNED DEFAULT NULL COMMENT '业务对象 ID',
  MODIFY COLUMN `group_no`             CHAR(36) DEFAULT NULL COMMENT '同一结算分组的编号',
  MODIFY COLUMN `counterparty_user_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '对方用户 ID',
  MODIFY COLUMN `remark`               VARCHAR(200) DEFAULT NULL COMMENT '流水备注',
  MODIFY COLUMN `created_at`           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间';

ALTER TABLE `user_coupon`
  MODIFY COLUMN `id`                          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  MODIFY COLUMN `space_id`                    BIGINT UNSIGNED NOT NULL COMMENT '空间 ID',
  MODIFY COLUMN `owner_user_id`               BIGINT UNSIGNED NOT NULL COMMENT '卡券拥有者用户 ID',
  MODIFY COLUMN `coupon_type_id`              BIGINT UNSIGNED NOT NULL COMMENT '卡券类型 ID',
  MODIFY COLUMN `status`                      VARCHAR(24) NOT NULL DEFAULT 'UNUSED' COMMENT '状态：UNUSED / PENDING_ACCEPT / PENDING_COMPLETION / COMPLETED / FAILED / REJECTED / EXPIRED / CANCELLED',
  MODIFY COLUMN `counterparty_user_id`        BIGINT UNSIGNED DEFAULT NULL COMMENT '执行人用户 ID',
  MODIFY COLUMN `reject_reason`               VARCHAR(200) DEFAULT NULL COMMENT '拒绝原因',
  MODIFY COLUMN `redeemed_at`                 DATETIME NOT NULL COMMENT '兑换时间',
  MODIFY COLUMN `used_at`                     DATETIME DEFAULT NULL COMMENT '使用时间',
  MODIFY COLUMN `accepted_at`                 DATETIME DEFAULT NULL COMMENT '执行人接受时间',
  MODIFY COLUMN `accepted_by_user_id`         BIGINT UNSIGNED DEFAULT NULL COMMENT '执行人用户 ID',
  MODIFY COLUMN `completion_due_at`           DATETIME DEFAULT NULL COMMENT '接受后三天，提醒使用方确认',
  MODIFY COLUMN `completion_confirm_deadline` DATETIME DEFAULT NULL COMMENT '使用方确认完成截止时间',
  MODIFY COLUMN `completion_result`           VARCHAR(16) DEFAULT NULL COMMENT '完成结果：DONE / NOT_DONE',
  MODIFY COLUMN `completed_at`                DATETIME DEFAULT NULL COMMENT '确认完成时间',
  MODIFY COLUMN `settled_at`                  DATETIME DEFAULT NULL COMMENT '积分结算时间',
  MODIFY COLUMN `settlement_group_no`         CHAR(36) DEFAULT NULL COMMENT '结算流水分组编号',
  MODIFY COLUMN `version`                     INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
  MODIFY COLUMN `created_at`                  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  MODIFY COLUMN `updated_at`                  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间';

-- 微信订阅消息授权记录
CREATE TABLE IF NOT EXISTS `wechat_subscription` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '用户 ID',
  `template_id` VARCHAR(64)     NOT NULL COMMENT '微信订阅消息模板 ID',
  `accepted_at` DATETIME        NOT NULL COMMENT '用户授权时间',
  `used_at`     DATETIME        DEFAULT NULL COMMENT '已发送时间；为空表示还可发送',
  `created_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wechat_subscription_user_template` (`user_id`, `template_id`),
  KEY `idx_wechat_subscription_available` (`user_id`, `used_at`),
  CONSTRAINT `fk_wechat_subscription_user` FOREIGN KEY (`user_id`) REFERENCES `app_user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='微信订阅消息授权';
