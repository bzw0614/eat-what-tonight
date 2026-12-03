package com.dinnerplan.common.constant;




/**
 * 业务校验常量，集中维护，避免魔法数字散落。
 *
 * <p>这些值同时约束接口参数、Service 校验与前端交互，修改时需同步检查：
 * DTO 上的 Bean Validation、数据库 CHECK 约束、前端页面限制和接口文档。</p>
 */
public final class Limits {

    /** 工具类，禁止实例化。 */
    private Limits() {
    }

    /** 每个双人空间最多成员数（数据库 member_count 与加入逻辑同步限制）。 */
    public static final int MAX_SPACE_MEMBERS = 2;

    /** 一份晚餐计划至少包含的菜品数。 */
    public static final int MIN_PLAN_ITEMS = 1;

    /** 一份晚餐计划最多包含的菜品数。 */
    public static final int MAX_PLAN_ITEMS = 12;

    /** 用餐人数下限。 */
    public static final int MIN_SERVINGS = 1;

    /** 用餐人数上限（与数据库 CHECK 约束一致）。 */
    public static final int MAX_SERVINGS = 4;

    /** 创建计划时未指定用餐人数时的默认值。 */
    public static final int DEFAULT_SERVINGS = 2;

    /** 计划备注最大长度（与数据库 VARCHAR(200) 一致）。 */
    public static final int MAX_REMARK_LENGTH = 200;

    /** 自建菜谱名称最大长度（与数据库 VARCHAR(64) 一致）。 */
    public static final int MAX_RECIPE_NAME_LENGTH = 64;

    /** 自建菜谱简介最大长度（与数据库 VARCHAR(500) 一致）。 */
    public static final int MAX_RECIPE_DESCRIPTION_LENGTH = 500;

    /** 菜谱图片地址最大长度（与数据库 VARCHAR(512) 一致）。 */
    public static final int MAX_RECIPE_IMAGE_URL_LENGTH = 512;

    /** 一份自建菜谱最少包含的食材数。 */
    public static final int MIN_RECIPE_INGREDIENTS = 1;

    /** 一份自建菜谱最多包含的食材数。 */
    public static final int MAX_RECIPE_INGREDIENTS = 20;

    /** 一份自建菜谱最多包含的烹饪步骤数。 */
    public static final int MAX_RECIPE_STEPS = 20;

    /** 单个烹饪步骤的最大长度（与数据库 VARCHAR(500) 一致）。 */
    public static final int MAX_RECIPE_STEP_LENGTH = 500;

    /** 烹饪时长下限（分钟）。 */
    public static final int MIN_COOK_MINUTES = 1;

    /** 烹饪时长上限（分钟）。 */
    public static final int MAX_COOK_MINUTES = 240;

    /** 分页页码默认值，page 从 1 开始。 */
    public static final int DEFAULT_PAGE = 1;

    /** 分页每页条数默认值。 */
    public static final int DEFAULT_PAGE_SIZE = 10;

    /** 分页每页条数上限，超过时按该值截断。 */
    public static final int MAX_PAGE_SIZE = 50;

    /** 随机推荐数量下限。 */
    public static final int RECOMMEND_MIN = 1;

    /** 随机推荐数量上限。 */
    public static final int RECOMMEND_MAX = 5;

    /** 随机推荐默认数量。 */
    public static final int RECOMMEND_DEFAULT = 3;
}
