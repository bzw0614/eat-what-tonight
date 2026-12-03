# REST API 清单 · 「今晚吃什么」MVP

> 版本：v1.0　　日期：2026-10-23　　状态：已实现（设计基线）
>
> 基地址：`http://127.0.0.1:8080/api/v1`（`server.servlet.context-path=/api` + Controller `/v1`）
> 生产：`https://<你的域名>/api/v1`

## 1. 通用约定

| 项 | 约定 |
| --- | --- |
| 协议 | HTTPS（本地 HTTP） |
| 编码 | UTF-8，`Content-Type: application/json` |
| 鉴权 | `Authorization: Bearer <JWT>`；除登录、健康检查外全部需要 |
| 字段命名 | JSON 一律 `camelCase`，与 Java DTO 属性同名 |
| 枚举 | 大写英文常量，如 `CONFIRMED`、`PENDING` |
| ID | JSON number（当前自增 ID 远小于 2^53；未来改雪花 ID 时统一改 string） |
| 数量 | JSON number，最多 2 位小数；前端只做展示，不做计算 |
| 日期 | `yyyy-MM-dd`，如 `2026-10-23` |
| 时间 | `yyyy-MM-dd HH:mm:ss`，服务端时区 `Asia/Shanghai` |
| 空值 | 字段始终返回，空值为 `null`，不省略 key |
| 分页 | `page` 从 1 开始，默认 1；`size` 默认 10，最大 50 |
| 幂等 | 生成清单可重复调用；创建计划以 `(空间, 日期)` 唯一 |
| 并发 | 计划写操作必须带 `version`；冲突返回 40904 + 最新 version |

### 1.1 统一响应

```json
{
  "code": 0,
  "message": "ok",
  "data": {},
  "requestId": "b1f0c2d3e4",
  "timestamp": "2026-10-23 20:00:00"
}
```

- 成功：HTTP 200，`code = 0`。
- 失败：语义化 HTTP 状态 + 非 0 `code`；`data` 可为 `null`、对象或字段错误数组。
- 分页 `data`：`{ "records": [], "total": 0, "page": 1, "size": 10 }`。

### 1.2 错误码

| code | HTTP | 含义 | data 示例 |
| --- | --- | --- | --- |
| 0 | 200 | 成功 | - |
| 40001 | 400 | 参数校验失败 | `[{"field":"servings","message":"必须在 1-4 之间"}]` |
| 40101 | 401 | 未登录或登录已过期 | `null` |
| 40102 | 401 | 微信登录失败（code 无效/微信接口异常） | `null` |
| 40401 | 404 | 资源不存在或无权访问 | `null` |
| 40402 | 404 | 邀请码无效 | `null` |
| 40403 | 404 | 尚未加入空间 | `null` |
| 40901 | 409 | 空间已满 | `{"maxMembers":2}` |
| 40902 | 409 | 已加入空间 / 不能重复加入 | `{"spaceId":10}` |
| 40903 | 409 | 当前状态不允许该操作 | `{"status":"CONFIRMED"}` |
| 40904 | 409 | 数据已被修改 | `{"version":3}` |
| 40905 | 409 | 该日期已有计划 | `{"planId":1001}` |
| 42901 | 429 | 请求过于频繁 | `null` |
| 50000 | 500 | 服务器内部错误 | `null` |

> 前端处理：`40101` 清 token 并重新登录一次；`40904` 提示并刷新详情；`40905` 直接跳转已有计划；其余 toast `message`。

## 2. 响应对象

### 2.1 用户与空间

```text
UserVO        { id, nickname, avatarUrl }
SpaceMemberVO { userId, nickname, avatarUrl, memberRole, joinedAt }
SpaceVO       { id, name, inviteCode, memberCount, maxMembers,
                myRole, createdAt, members: SpaceMemberVO[] }
UserMeVO      { id, nickname, avatarUrl, spaceId, spaceName, memberRole }
```

### 2.2 食材与菜谱

```text
IngredientVO { id, name, category, unit, pantry }
RecipeCardVO { id, name, category, imageUrl, cookMinutes,
               baseServings, status, ingredientCount }
RecipeIngredientVO { ingredientId, name, category, quantity, unit, pantry }
RecipeStepVO { id, stepNo, content }
RecipeDetailVO { id, name, category, imageUrl, cookMinutes, baseServings,
                 status, description, ingredients: RecipeIngredientVO[],
                 steps: RecipeStepVO[] }
```

### 2.3 晚餐计划

```text
MealPlanItemVO { id, recipeId, name, imageUrl, category,
                 cookMinutes, baseServings, sort }

MealPlanShoppingRefVO { id, status, stale, pendingCount, totalCount }

MealPlanDetailVO {
  id, planDate, servings, status, remark, version,
  totalCookMinutes,
  items: MealPlanItemVO[],
  shoppingList: MealPlanShoppingRefVO | null,
  confirmedAt, completedAt, createdAt, updatedAt
}

MealPlanSummaryVO {
  id, planDate, servings, status,
  recipeNames: string[],      // 最多 3 个
  recipeCount, totalCookMinutes, createdAt
}
```

### 2.4 采购清单

```text
ShoppingSummaryVO {
  totalCount, pendingCount, purchasedCount,
  skippedCount, pantrySkippedCount, ownedSkippedCount
}

ShoppingItemVO {
  id, ingredientId, name, category, requiredQty, unit,
  status, skipReason, pantry, note, purchasedAt
}

ShoppingListVO {
  id, planId, planDate, status, stale, editable, planVersion,
  generatedAt, completedAt, summary: ShoppingSummaryVO,
  items: ShoppingItemVO[]
}
```

计数口径：`pendingCount` = `status=PENDING`；`purchasedCount` = `PURCHASED`；`skippedCount` = `SKIPPED`；`pantrySkippedCount` / `ownedSkippedCount` 按 `skipReason=PANTRY / OWNED` 统计；`totalCount` = 全部清单项。

## 3. 接口总览（首版必须 20 个 + 菜谱管理 4 个 + 分类管理 3 个 + 食材管理 3 个 + 冰箱 4 个）

| # | 方法 | 路径 | 说明 | 权限 | 阶段 |
| --- | --- | --- | --- | --- | --- |
| 1 | POST | `/auth/login` | 微信登录 | 公开 | P1 |
| 2 | GET | `/users/me` | 当前用户与空间摘要 | 登录 | P1 |
| 3 | POST | `/spaces` | 创建空间 | 登录、无空间 | P1 |
| 4 | GET | `/spaces/current` | 当前空间详情 | 空间成员 | P1 |
| 5 | POST | `/spaces/join` | 邀请码加入 | 登录、无空间 | P1 |
| 6 | GET | `/ingredients` | 空间食材列表 | 空间成员 | P2 |
| 7 | GET | `/recipes` | 菜谱列表 | 空间成员 | P2 |
| 8 | GET | `/recipes/{id}` | 菜谱详情 | 空间成员 | P2 |
| 9 | GET | `/recipes/recommend` | 随机推荐 | 空间成员 | P5 |
| 10 | POST | `/meal-plans` | 创建计划（草稿） | 空间成员 | P3 |
| 11 | GET | `/meal-plans` | 计划列表 / 历史 | 空间成员 | P3 |
| 12 | GET | `/meal-plans/{id}` | 计划详情 | 空间成员 | P3 |
| 13 | PUT | `/meal-plans/{id}` | 修改草稿 | 空间成员 | P3 |
| 14 | POST | `/meal-plans/{id}/confirm` | 确认菜单 | 空间成员 | P3 |
| 15 | POST | `/meal-plans/{id}/reopen` | 撤回为草稿 | 空间成员 | P3 |
| 16 | POST | `/meal-plans/{id}/complete` | 完成晚餐 | 空间成员 | P3 |
| 17 | DELETE | `/meal-plans/{id}` | 删除草稿/已确认菜单 | 空间成员 | P3 |
| 18 | POST | `/meal-plans/{id}/shopping-list` | 生成/重新生成清单 | 空间成员 | P4 |
| 19 | GET | `/shopping-lists/{id}` | 清单详情 | 空间成员 | P4 |
| 20 | PATCH | `/shopping-lists/{id}/items/{itemId}` | 更新清单项 | 空间成员 | P4 |
| 21 | POST | `/recipes` | 新增菜谱 | 空间成员 | 菜谱 |
| 22 | PUT | `/recipes/{id}` | 编辑菜谱 | 空间成员 | 菜谱 |
| 23 | PATCH | `/recipes/{id}/status` | 停用/启用菜谱 | 空间成员 | 菜谱 |
| 24 | DELETE | `/recipes/{id}` | 删除菜谱 | 空间成员 | 菜谱 |
| 25 | GET | `/recipe-categories` | 分类列表 | 空间成员 | 分类 |
| 26 | POST | `/recipe-categories` | 新增分类 | 空间成员 | 分类 |
| 27 | DELETE | `/recipe-categories/{id}` | 删除分类 | 空间成员 | 分类 |
| 28 | POST | `/ingredients` | 新增食材 | 空间成员 | 食材 |
| 29 | PUT | `/ingredients/{id}` | 编辑食材 | 空间成员 | 食材 |
| 30 | DELETE | `/ingredients/{id}` | 删除食材 | 空间成员 | 食材 |
| 31 | GET | `/fridge` | 冰箱概览、临期统计、菜谱推荐 | 空间成员 | 冰箱 |
| 32 | POST | `/fridge/items` | 存入食材 | 空间成员 | 冰箱 |
| 33 | PUT | `/fridge/items/{id}` | 调整数量/保质期 | 空间成员 | 冰箱 |
| 34 | DELETE | `/fridge/items/{id}` | 从冰箱取出 | 空间成员 | 冰箱 |
| 35 | POST | `/uploads/recipe-cover` | 上传菜品封面 | 空间成员 | 上传 |
| 36 | POST | `/spaces/leave` | 退出空间 | 空间成员 | 空间 |
| 37 | DELETE | `/spaces/members/{userId}` | 移除成员 | 空间创建者 | 空间 |

“空间成员”指当前登录用户已加入某个空间；无空间访问业务数据接口统一返回 `40403`。所有资源按当前空间过滤，跨空间一律 `40401`。

## 4. 接口详情

### 4.1 登录

`POST /auth/login`　公开

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| code | string | 是 | `uni.login` 返回的 code；本地可用 `mock:user-a` |
| nickname | string | 否 | ≤32 字 |
| avatarUrl | string | 否 | ≤512 字 |

```json
// 请求
{ "code": "0a3...", "nickname": "小林" }

// 响应 data
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresIn": 604800,
  "user": { "id": 1, "nickname": "小林", "avatarUrl": null },
  "spaceId": 10
}
```

错误：`40001`、`40102`。首次登录自动建用户；重复登录复用已有用户。

### 4.2 当前用户

`GET /users/me`　登录

```json
{
  "id": 1,
  "nickname": "小林",
  "avatarUrl": null,
  "spaceId": 10,
  "spaceName": "我们的小家",
  "memberRole": "CREATOR"
}
```

无空间时 `spaceId/spaceName/memberRole` 均为 `null`。

### 4.3 创建空间

`POST /spaces`　登录、且当前无空间

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| name | string | 否 | 1–20 字，默认「我们的小家」 |

响应 `SpaceVO`：

```json
{
  "id": 10,
  "name": "我们的小家",
  "inviteCode": "K7M2QX",
  "memberCount": 1,
  "maxMembers": 2,
  "myRole": "CREATOR",
  "createdAt": "2026-10-23 20:00:00",
  "members": [
    { "userId": 1, "nickname": "小林", "avatarUrl": null,
      "memberRole": "CREATOR", "joinedAt": "2026-10-23 20:00:00" }
  ]
}
```

错误：`40902`（已在空间）。

### 4.4 当前空间详情

`GET /spaces/current`　空间成员

响应同上 `SpaceVO`，`members` 最多 2 条。错误：`40403`。

### 4.5 邀请码加入

`POST /spaces/join`　登录、且当前无空间

```json
{ "inviteCode": "k7m2qx" }
```

服务端统一转大写并去空格。响应 `SpaceVO`（`myRole = MEMBER`）。

错误：`40402` 邀请码无效、`40901` 空间已满、`40902` 已加入空间。

### 4.6 空间食材列表

`GET /ingredients?keyword=番茄&category=VEGETABLE`　空间成员

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| keyword | string | 否 | 名称模糊，≤32 字 |
| category | string | 否 | 见枚举字典 |

```json
[
  { "id": 1, "name": "番茄", "category": "VEGETABLE",
    "unit": "克", "pantry": false }
]
```

不分页（字典 ≤ 100 条）；仅返回 `ENABLED`，按 `sort, id` 排序。

### 4.7 菜谱列表

`GET /recipes?category=HOME&keyword=番茄&page=1&size=10`　空间成员

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| category | string | 否 | 分类 |
| keyword | string | 否 | 菜名模糊搜索 |
| page / size | int | 否 | 分页 |

响应 `PageResult<RecipeCardVO>`：

```json
{
  "records": [
    { "id": 1, "name": "番茄炒蛋", "category": "HOME",
      "imageUrl": null,
      "cookMinutes": 15, "baseServings": 2,
      "status": "ENABLED", "ingredientCount": 5 }
  ],
  "total": 1, "page": 1, "size": 10
}
```

可见性：只返回当前空间 `status=ENABLED` 的菜谱。

### 4.8 菜谱详情

`GET /recipes/{id}`　空间成员

```json
{
  "id": 1,
  "name": "番茄炒蛋",
  "category": "HOME",
  "imageUrl": null,
  "cookMinutes": 15,
  "baseServings": 2,
  "status": "ENABLED",
  "description": "酸甜下饭，10 分钟出锅",
  "ingredients": [
    { "ingredientId": 1, "name": "番茄", "category": "VEGETABLE",
      "quantity": 300.00, "unit": "克", "pantry": false },
    { "ingredientId": 2, "name": "鸡蛋", "category": "EGG_DAIRY",
      "quantity": 3.00, "unit": "个", "pantry": false }
  ]
}
```

`quantity` 是基准人数下的量。错误：`40401`。

### 4.9 随机推荐

`GET /recipes/recommend?count=3&recentDays=7`　空间成员

| 参数 | 类型 | 必填 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| count | int | 否 | 3 | 1–5 |
| recentDays | int | 否 | 7 | 0–30；0 表示不排除最近菜谱 |

响应 `RecipeCardVO[]`，随机排序、不重复；候选不足时返回较少数量。

### 4.10 创建晚餐计划

`POST /meal-plans`　空间成员

```json
{
  "planDate": "2026-10-23",
  "servings": 2,
  "remark": "少放辣",
  "items": [ { "recipeId": 1 }, { "recipeId": 2 } ]
}
```

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| planDate | string | 是 | `yyyy-MM-dd` |
| servings | int | 否 | 1–4，默认 2 |
| remark | string | 否 | ≤200 字 |
| items | array | 是 | 1–12 个，`recipeId` 不可重复 |

响应 `MealPlanDetailVO`（`status=DRAFT`、`version=0`、`shoppingList=null`）。

错误：`40905`（`data.planId` 为已有计划）、`40401`（菜谱不可见）、`40001`。

### 4.11 计划列表 / 历史

`GET /meal-plans?status=COMPLETED&from=2026-09-01&to=2026-09-30&page=1&size=10`　空间成员

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| status | string | 否 | DRAFT / CONFIRMED / COMPLETED |
| from | string | 否 | 起始日期（含） |
| to | string | 否 | 结束日期（含） |
| page / size | int | 否 | 分页 |

响应 `PageResult<MealPlanSummaryVO>`：

```json
{
  "records": [
    { "id": 1001, "planDate": "2026-10-23", "servings": 2,
      "status": "COMPLETED",
      "recipeNames": ["番茄炒蛋", "番茄牛腩"],
      "recipeCount": 2, "totalCookMinutes": 105,
      "createdAt": "2026-10-23 19:30:00" }
  ],
  "total": 1, "page": 1, "size": 10
}
```

排序：`plan_date DESC, id DESC`。历史页面即 `status=COMPLETED`。`from > to` 返回 `40001`。

### 4.12 计划详情

`GET /meal-plans/{id}`　空间成员

```json
{
  "id": 1001,
  "planDate": "2026-10-23",
  "servings": 2,
  "status": "CONFIRMED",
  "remark": "少放辣",
  "version": 2,
  "totalCookMinutes": 105,
  "items": [
    { "id": 1, "recipeId": 1, "name": "番茄炒蛋",
      "imageUrl": null, "category": "HOME",
      "cookMinutes": 15, "baseServings": 2, "sort": 0 },
    { "id": 2, "recipeId": 2, "name": "番茄牛腩",
      "imageUrl": null, "category": "HOME",
      "cookMinutes": 90, "baseServings": 2, "sort": 1 }
  ],
  "shoppingList": {
    "id": 2001, "status": "ACTIVE", "stale": false,
    "pendingCount": 4, "totalCount": 8
  },
  "confirmedAt": "2026-10-23 19:32:00",
  "completedAt": null,
  "createdAt": "2026-10-23 19:30:00",
  "updatedAt": "2026-10-23 19:32:00"
}
```

未生成清单时 `shoppingList = null`。错误：`40401`。

### 4.13 修改草稿

`PUT /meal-plans/{id}`　空间成员

```json
{
  "servings": 3,
  "remark": "加一个菜",
  "items": [ { "recipeId": 1 }, { "recipeId": 2 }, { "recipeId": 3 } ],
  "version": 1
}
```

整体替换菜品与人数；仅 `DRAFT` 可改。响应 `MealPlanDetailVO`。

错误：`40903`（非草稿）、`40904`（`data.version` 为最新）、`40001`、`40401`。

### 4.14 确认菜单

`POST /meal-plans/{id}/confirm`　空间成员

```json
{ "version": 1, "generateShoppingList": true }
```

`DRAFT → CONFIRMED`，记录 `confirmedAt`，`version+1`。响应 `MealPlanDetailVO`。

`generateShoppingList` 可选：

- `true`：确认时生成采购清单；如果已有旧清单，先删除再按最新菜单重建
- `false`：本次不生成、不重建；已有清单保留并因计划版本变化标记为 stale
- 为空：兼容旧行为，已有清单则重建，首次确认不自动生成

错误：`40903`（非草稿/无菜品）、`40904`。

### 4.15 撤回为草稿

`POST /meal-plans/{id}/reopen`　空间成员

```json
{ "version": 2 }
```

`CONFIRMED → DRAFT`，清空 `confirmedAt`，`version+1`；已有采购清单会一并删除，重新确认时再按最新菜单生成。

错误：`40903`（非已确认）、`40904`。

### 4.16 完成晚餐

`POST /meal-plans/{id}/complete`　空间成员

```json
{ "version": 2 }
```

`CONFIRMED → COMPLETED`，记录 `completedAt`，`version+1`；对应清单置 `DONE` 并记录 `completedAt`。不要求全部采购完成。

错误：`40903`（非已确认）、`40904`。

### 4.17 删除菜单

`DELETE /meal-plans/{id}?version=0`　空间成员

允许 `DRAFT` 和 `CONFIRMED`；物理删除并级联删除菜品和采购清单。`COMPLETED` 已归档，不允许删除。响应 `data = null`。

错误：`40903`（已完成等不允许状态）、`40904`。

### 4.18 生成 / 重新生成采购清单

`POST /meal-plans/{id}/shopping-list`　空间成员

无请求体。响应 `ShoppingListVO`。同一计划重复调用不新增记录，只更新数量并清理不需要的项。

```json
{
  "id": 2001,
  "planId": 1001,
  "planDate": "2026-10-23",
  "status": "ACTIVE",
  "stale": false,
  "editable": true,
  "planVersion": 2,
  "generatedAt": "2026-10-23 19:33:00",
  "completedAt": null,
  "summary": {
    "totalCount": 8, "pendingCount": 4,
    "purchasedCount": 0, "skippedCount": 4,
    "pantrySkippedCount": 4, "ownedSkippedCount": 0
  },
  "items": [
    { "id": 3001, "ingredientId": 1, "name": "番茄", "category": "VEGETABLE",
      "requiredQty": 700.00, "unit": "克", "status": "PENDING",
      "skipReason": null, "pantry": false, "note": null, "purchasedAt": null },
    { "id": 3002, "ingredientId": 5, "name": "食用油", "category": "SEASONING",
      "requiredQty": 25.00, "unit": "毫升", "status": "SKIPPED",
      "skipReason": "PANTRY", "pantry": true, "note": null, "purchasedAt": null }
  ]
}
```

> `items` 仅列 2 条示意，实际返回全部 8 条，按分类、名称排序。

错误：`40903`（计划非 `CONFIRMED`，含已完成）、`40401`。

### 4.19 清单详情

`GET /shopping-lists/{id}`　空间成员

响应 `ShoppingListVO`。`stale` 计算：计划为 `CONFIRMED` 且 `planVersion <> plan.version`。`editable` 为 `true` 当且仅当计划为 `CONFIRMED`。计划为 `DRAFT`（撤回后）时仍可查看，但清单不可编辑；计划为 `COMPLETED` 时只读。

错误：`40401`。

### 4.20 更新清单项

`PATCH /shopping-lists/{id}/items/{itemId}`　空间成员

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| status | string | 否 | `PENDING` / `PURCHASED` / `SKIPPED` |
| skipReason | string | 条件 | `status=SKIPPED` 时必填：`PANTRY` / `OWNED` |
| note | string | 否 | ≤100 字，可单独更新 |

规则：

- `PENDING`：清空 `skipReason` 与 `purchasedAt`。
- `PURCHASED`：清空 `skipReason`；首次标记时写 `purchasedAt`。
- `SKIPPED`：必须有 `skipReason`；清空 `purchasedAt`。
- 至少传 `status` 或 `note` 之一；只有 `skipReason` 返回 `40001`。
- 计划必须处于 `CONFIRMED`（`DRAFT`/`COMPLETED` 返回 `40903`）。
- 无版本号，最后写入生效；重复提交同一状态结果一致。

```json
// 请求
{ "status": "PURCHASED" }

// 响应 data
{
  "item": {
    "id": 3001, "ingredientId": 1, "name": "番茄", "category": "VEGETABLE",
    "requiredQty": 700.00, "unit": "克", "status": "PURCHASED",
    "skipReason": null, "pantry": false, "note": null,
    "purchasedAt": "2026-10-23 19:40:00"
  },
  "summary": {
    "totalCount": 8, "pendingCount": 3, "purchasedCount": 1,
    "skippedCount": 4, "pantrySkippedCount": 4, "ownedSkippedCount": 0
  }
}
```

当 `pendingCount` 变为 0，清单自动 `DONE`；某项改回待购则恢复 `ACTIVE`（计划未完成时）。清单状态不直接暴露写接口。

错误：`40401`（清单/项不存在或跨空间）、`40903`、`40001`。

### 4.21 新增菜谱

`POST /recipes`　空间成员

```json
{
  "name": "可乐鸡翅",
  "category": "MEAT",
  "imageUrl": null,
  "cookMinutes": 30,
  "baseServings": 2,
  "description": "甜咸口",
  "ingredients": [
    { "ingredientId": 12, "quantity": 500 },
    { "ingredientId": 8, "quantity": 15 }
  ],
  "steps": [
    { "content": "鸡翅两面划刀，焯水后沥干" },
    { "content": "锅中放油，煎至两面金黄" },
    { "content": "倒入可乐和生抽，小火收汁" }
  ]
}
```

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| name | string | 是 | ≤64 字 |
| category | string | 是 | 当前空间的分类名称 |
| imageUrl | string | 否 | ≤512 字；可为空 |
| cookMinutes | int | 是 | 1–240 |
| baseServings | int | 是 | 1–4 |
| description | string | 否 | ≤500 字 |
| ingredients | array | 是 | 1–20 项，`ingredientId` 不可重复，数量 > 0 |
| steps | array | 否 | 可为空；最多 20 步；每项 `content` 1–500 字，空项忽略；按数组顺序保存为 stepNo 1..N |

服务端设置 `spaceId=当前空间`、`status=ENABLED`。响应 `RecipeDetailVO`。

前端食材选择器读取 `/ingredients`，冰箱库存只作为可用性标记，不要求食材当前有库存。新增食材可先调用 `POST /ingredients`，需要同时入库时调用 `POST /fridge/items`。

错误：`40001`、`40401`（食材不存在/停用）。

### 4.22 编辑菜谱

`PUT /recipes/{id}`　空间成员

请求体同 4.21。只允许编辑当前空间的菜谱；其他空间菜谱返回 `40401`。响应 `RecipeDetailVO`。

`steps` 为 `null` 或省略时保留原步骤；传空数组表示清空步骤；传数组时按新顺序整体替换。

错误：`40001`、`40401`。

### 4.23 停用 / 启用菜谱

`PATCH /recipes/{id}/status`　空间成员

```json
{ "status": "DISABLED" }
```

只允许当前空间的菜谱。停用后不出现在菜谱列表和推荐中，详情仍可查看；已确认计划和已生成清单不受影响。响应 `RecipeDetailVO`。

错误：`40001`、`40401`。

### 4.24 删除菜谱

`DELETE /recipes/{id}`　空间成员

只允许删除当前空间、未被任何晚餐计划引用的菜谱。删除会级联删除菜谱配方；其他空间菜谱返回 `40401`；已被计划引用返回 `40903`，此时应改为停用。

响应 `data=null`。

错误：`40401`、`40903`。

### 4.25 分类列表

`GET /recipe-categories`　空间成员

响应 `RecipeCategoryVO[]`：

```json
[
  { "id": 1, "name": "家常菜", "sort": 10 },
  { "id": 2, "name": "荤菜", "sort": 20 }
]
```

首次访问时如果空间还没有分类，会自动初始化 7 个默认分类：家常菜、荤菜、素菜、汤羹、主食、凉菜、其他。

### 4.26 新增分类

`POST /recipe-categories`　空间成员

```json
{ "name": "烘焙" }
```

分类名称 1–8 个字，同一空间内不可重名。响应 `RecipeCategoryVO`。

错误：`40001`。

### 4.27 删除分类

`DELETE /recipe-categories/{id}`　空间成员

只允许删除当前空间、且分类下没有菜品的分类；至少保留一个分类。

错误：`40401`（分类不存在/跨空间）、`40903`（分类下还有菜品或只剩一个分类）。

### 4.28 新增食材

`POST /ingredients`　空间成员

```json
{
  "name": "西兰花",
  "category": "VEGETABLE",
  "unit": "克",
  "pantry": false
}
```

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| name | string | 是 | 同一空间内 1–16 字、不可重名 |
| category | string | 是 | VEGETABLE/MEAT/SEAFOOD/EGG_DAIRY/STAPLE/SEASONING/OTHER |
| unit | string | 是 | 克/毫升/个/根/颗/把/袋/盒/片/块/条 |
| pantry | bool | 是 | 是否常备食材 |

响应 `IngredientVO`。错误：`40001`（重名/分类/单位不合法）。

### 4.29 编辑食材

`PUT /ingredients/{id}`　空间成员

请求体同 4.28。编辑会影响所有引用该食材的菜谱和清单展示；食材被菜谱、清单或冰箱引用后，单位不可修改。

错误：`40001`、`40401`。

### 4.30 删除食材

`DELETE /ingredients/{id}`　空间成员

只有未被菜谱配方、采购清单和冰箱引用的食材可以删除；被引用时返回 `40903`。

错误：`40401`、`40903`。

### 4.31 冰箱概览

`GET /fridge`　空间成员

响应：

```json
{
  "items": [
    {
      "id": 1,
      "ingredientId": 9,
      "name": "西兰花",
      "category": "VEGETABLE",
      "unit": "克",
      "quantity": 500.00,
      "expiryDate": "2026-11-08",
      "daysLeft": 2,
      "status": "EXPIRING"
    }
  ],
  "total": 1,
  "expiringCount": 1,
  "expiredCount": 0,
  "suggestions": [
    {
      "recipeId": 11,
      "name": "蒜蓉西兰花",
      "category": "素菜",
      "imageUrl": null,
      "cookMinutes": 10,
      "matched": 2,
      "total": 3,
      "coverage": 66,
      "missingIngredients": ["蒜"]
    }
  ]
}
```

`status`：`FRESH` / `EXPIRING`（3 天内到期）/ `EXPIRED` / `UNKNOWN`（未设置保质期）。  
`missingIngredients` 是还缺的食材名称；推荐按匹配度、匹配数量排序，最多 4 道。

### 4.32 存入食材

`POST /fridge/items`　空间成员

传已有食材 ID：

```json
{ "ingredientId": 9, "zone": "REFRIGERATED", "quantity": 500, "expiryDate": "2026-11-08" }
```

也可以直接传新食材名称和分类/单位；如果名称已存在会复用，不存在则同时创建食材：

```json
{
  "ingredientName": "西兰花",
  "category": "VEGETABLE",
  "unit": "克",
  "zone": "REFRIGERATED",
  "quantity": 500,
  "expiryDate": "2026-11-08"
}
```

`zone` 可选，取值 `REFRIGERATED`（冷藏）/ `FROZEN`（冷冻），默认冷藏。

同一空间一种食材只能有一行；重复存入返回 `40001`。保质期可空，新增时不能早于今天。

错误：`40001`、`40403`。

### 4.33 调整冰箱食材

`PUT /fridge/items/{id}`　空间成员

```json
{ "category": "VEGETABLE", "zone": "REFRIGERATED", "quantity": 350, "expiryDate": null }
```

可以调整数量、保质期、分类和存放区；分类会同步更新食材库，存放区可在冷藏/冷冻之间移动。错误：`40001`、`40401`。

### 4.34 从冰箱取出

`DELETE /fridge/items/{id}`　空间成员

响应 `data=null`。错误：`40401`。

### 4.35 上传菜品封面

`POST /uploads/recipe-cover`　空间成员

```text
Content-Type: multipart/form-data
file: 图片文件
```

规则：

- 支持 JPG / PNG
- 最大 5MB
- 服务端重新编码为 JPEG，最大边 1600px
- 文件按当前空间隔离
- 返回相对路径：

```json
{ "url": "/uploads/recipes/69/20261108/xxxx.jpg" }
```

保存菜谱时把该 `url` 写入 `imageUrl`。前端展示时按 API 域名补全 `/uploads/` 前缀。

错误：`40001`（文件类型/大小/图片内容不合法）、`42901`（上传过频）。

### 4.36 退出空间

`POST /spaces/leave`　空间成员

请求体为空，响应 `data=null`。

规则：

- 还有另一名成员时：只删除自己的成员关系，空间与数据保留；创建者退出会把对方提升为创建者。
- 最后一名成员退出：空间与空间内全部数据（食材、菜谱、计划、清单、冰箱、积分流水）一起删除，不可恢复。
- 退出后可以重新创建或加入空间；服务端会清除该用户的成员缓存。

错误：`40403`（当前没有空间）。

### 4.37 移除成员

`DELETE /spaces/members/{userId}`　空间创建者

响应 `SpaceVO`（移除后的空间，`memberCount` 减 1，`inviteCode` 已更新）。

规则：

- 只有创建者可以调用，且不能移除自己（自己退出请用 4.36）。
- 被移除成员立即失去访问权限，服务端清除其成员缓存。
- 移除后邀请码自动重新生成，旧码立即失效，避免被移除的人再次加入。
- 目标成员不在当前空间时按「不存在」处理。

错误：`40903`（非创建者 / 移除自己 / 目标为创建者）、`40401`（成员不存在）。

## 5. 可选接口（MVP 之后，非首版必须）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| PATCH | `/users/me` | 修改昵称/头像 `{nickname?, avatarUrl?}` |
| POST | `/spaces/current/invite-code/refresh` | 刷新邀请码，旧码立即失效 |
| PATCH | `/shopping-lists/{id}/items` | 批量更新 `{items:[{itemId,status,skipReason?}]}`（≤50） |

图片上传当前只支持菜品封面；食材图片、分步骤图片放在后续版本。

## 6. 页面 ↔ 接口映射

| 页面 | 调用 |
| --- | --- |
| 启动 / 登录 | `POST /auth/login` → `GET /users/me` |
| 空间（创建/加入） | `POST /spaces`、`POST /spaces/join`、`GET /spaces/current` |
| 空间（退出/移除） | `POST /spaces/leave`、`DELETE /spaces/members/{userId}` |
| 首页（今日） | `GET /meal-plans?from=今天&to=今天`、`GET /recipes/recommend` |
| 选菜 | `GET /recipes`、`GET /ingredients`（可选） |
| 添加 / 编辑菜品 | `GET /ingredients`、`GET /recipe-categories`、`POST /recipes`、`PUT /recipes/{id}`、`GET /recipes/{id}`、`POST /uploads/recipe-cover` |
| 分类管理 | `GET /recipe-categories`、`POST /recipe-categories`、`DELETE /recipe-categories/{id}` |
| 冰箱 | `GET /fridge`、`POST /fridge/items`、`PUT /fridge/items/{id}`、`DELETE /fridge/items/{id}` |
| 菜谱详情 | `GET /recipes/{id}`、`PATCH /recipes/{id}/status`、`DELETE /recipes/{id}` |
| 菜单确认/编辑 | `POST /meal-plans`、`PUT /meal-plans/{id}`、`GET /meal-plans/{id}`、`confirm`、`reopen`、`complete`、`DELETE` |
| 采购清单 | `GET /meal-plans/{id}`（取 shoppingList.id）、`GET /shopping-lists/{id}`、`POST /meal-plans/{id}/shopping-list`、`PATCH item` |
| 历史 | `GET /meal-plans?status=COMPLETED` |

## 7. 典型调用顺序

```text
1. POST /auth/login                  → tokenA / tokenB
2. POST /spaces              (A)     → spaceId + inviteCode
3. POST /spaces/join         (B)     → 同一 spaceId
4. GET  /recipes             (A)     → 选 2 道菜
5. POST /meal-plans          (A)     → planId, version=0, DRAFT
6. PUT  /meal-plans/{id}     (B)     → version=1（可选，改人数）
7. POST /meal-plans/{id}/confirm (B) → version=2, CONFIRMED；可带 generateShoppingList=true
8. POST /meal-plans/{id}/shopping-list (A) → 未在确认时生成则手动生成，幂等
9. PATCH /shopping-lists/{id}/items/{itemId} (A/B) → 勾选
10. POST /meal-plans/{id}/reopen (A) → DRAFT，version=3
11. PUT  /meal-plans/{id} (A)        → 加菜，version=4
12. POST /meal-plans/{id}/confirm (A)→ version=5；带 generateShoppingList=true 时自动删除旧清单并按最新菜单重建
13. GET  /shopping-lists/{newListId} (A) → 查看重建后的清单
14. POST /meal-plans/{id}/complete (A)→ COMPLETED，历史可查
```

`.http` 示例（IntelliJ / VS Code REST Client，P0 放入 `api-test/main-flow.http`）：

```http
@base = http://127.0.0.1:8080/api/v1
@token = 替换为登录返回的 token

### 登录（本地 mock）
POST {{base}}/auth/login
Content-Type: application/json

{ "code": "mock:user-a", "nickname": "小林" }

### 创建空间
POST {{base}}/spaces
Authorization: Bearer {{token}}
Content-Type: application/json

{ "name": "我们的小家" }

### 创建计划
POST {{base}}/meal-plans
Authorization: Bearer {{token}}
Content-Type: application/json

{
  "planDate": "2026-10-23",
  "servings": 2,
  "items": [ { "recipeId": 1 }, { "recipeId": 2 } ]
}
```

## 8. 接口与字段一致性约束

1. 数据库字段 → Java 属性按下划线转驼峰；例外仅 `is_pantry→pantry`。
2. JSON 字段名必须等于 Java DTO 属性名；新增字段先改本文档，再改 DDL/Entity/DTO。
3. 状态值只允许数据库文档第 4 节的枚举；前后端共用同一套常量（前端 `constants.js`）。
4. 请求 DTO 不加数据库专属字段（如 `spaceId`、`createdBy`）；这些由服务端注入。
5. 每个接口的错误码必须在 1.2 表中，不允许临时新增无文档的 code。
