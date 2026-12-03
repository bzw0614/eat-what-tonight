# 积分与爱的小金库 API 契约

> 前端已完成页面和调用；后端当前只有 `com.dinnerplan.wallet` 脚手架，业务逻辑由后端同学补全。
> 所有接口都需要登录，并从 `UserContext` 解析 `userId`，通过 `SpaceService.requireSpaceId` 校验空间。

## 1. 页面

| 页面 | 路径 | 说明 |
| --- | --- | --- |
| 首页今晚劳动 | `pages/home/index` | 做饭/刷碗打卡、对方确认、待确认列表 |
| 爱的小金库 | `pages/wallet/index` | 积分明细、兑换商城、我的卡券 |
| 我们 | `pages/space/index` | 入口「爱的小金库」 |

## 2. 通用约定

- 响应统一 `ApiResponse<T>`。
- 分页统一 `PageResult<T>`。
- 金额都是整数积分。
- 时间字段为 `yyyy-MM-dd HH:mm:ss` 或 ISO；前端只做展示。
- 写接口必须支持幂等：前端会传 `requestNo`。
- 状态冲突使用已有 `40903`；参数错误 `40001`；无权限/不存在 `40401`；未加入空间 `40403`。

## 3. 积分账户

### GET `/v1/points/account`

```json
{
  "balance": 120,
  "totalEarned": 300,
  "totalSpent": 180,
  "pendingPoints": 25,
  "cookStreak": 4,
  "washStreak": 3,
  "partnerName": "小王"
}
```

- `pendingPoints`：已打卡但对方尚未确认的分数，不计入 `balance`。
- `cookStreak` / `washStreak`：已确认的连续天数。
- `partnerName`：空间内另一名成员昵称。

### GET `/v1/points/transactions?page=1&size=50`

```json
{
  "records": [
    {
      "id": 1,
      "entryType": "CHORE_BASE",
      "amount": 10,
      "balanceAfter": 120,
      "remark": "今晚刷碗",
      "createdAt": "2026-11-17 20:30:00"
    }
  ],
  "total": 1,
  "page": 1,
  "size": 50
}
```

`entryType`：

```text
CHORE_BASE
CHORE_STREAK_BONUS
COUPON_REDEEM
COUPON_REFUND
COUPON_REWARD
COUPON_PENALTY
COUPON_COMPENSATION
ADJUST
```

## 4. 今晚劳动

### GET `/v1/daily-actions/today`

```json
{
  "date": "2026-11-17",
  "actions": [
    {
      "id": 1,
      "actionType": "COOK",
      "actionDate": "2026-11-17",
      "userName": "小林",
      "mine": true,
      "status": "PENDING_CONFIRMATION",
      "basePoints": 15,
      "bonusPoints": 0,
      "totalPoints": 0,
      "streakDays": 0,
      "canClaim": false,
      "canConfirm": false,
      "canReject": false
    }
  ],
  "pendingConfirmations": []
}
```

- `actions` 固定返回 `COOK`、`WASH` 两项；没有记录时 `id=null`、`status=null`、`canClaim=true`。
- `pendingConfirmations` 返回**对方昨天及更早、等待当前用户确认**的记录。
- `mine=true` 表示当前用户认领。
- 确认人不能是本人。

### POST `/v1/daily-actions/{actionType}/claim`

`actionType`：`COOK` / `WASH`。无请求体。

- 当天每个动作整个空间只能有一条记录。
- 成功后返回 `DailyActionVO`。
- 状态为 `PENDING_CONFIRMATION`，积分先不进入余额。
- 创建一条通知给空间内另一名成员，`scheduledAt` 为次日 09:00。

### POST `/v1/daily-actions/{id}/confirm`

- 只有空间内另一名成员可以确认。
- 确认时计算连续天数和奖励，事务内写积分账户和流水。
- 成功后返回 `DailyActionVO`。

### POST `/v1/daily-actions/{id}/reject`

```json
{ "reason": "昨晚不是我做的" }
```

- 只有另一名成员可以拒绝。
- 拒绝后本记录不加分，连续天数中断。
- 后续是否允许重新打卡按产品确认；当前前端不提供重新打卡入口。

## 5. 卡券

### GET `/v1/coupons/mall`

```json
[
  {
    "id": 1,
    "code": "WASH",
    "name": "洗碗券",
    "description": "指定对方洗碗",
    "pointsPrice": 30,
    "sort": 20
  }
]
```

- 不返回 icon。
- 只返回 `ENABLED` 卡券。

### POST `/v1/coupons/{couponTypeId}/redeem`

```json
{ "requestNo": "client-generated-idempotency-key" }
```

- 校验余额足够。
- 扣积分并写 `COUPON_REDEEM` 流水。
- 生成 `user_coupon`，初始状态 `UNUSED`。
- `pointsCost` 保存兑换时价格快照。
- `requestNo` 唯一，重复请求返回原卡券。

### GET `/v1/coupons/mine?status=`

```json
[
  {
    "id": 11,
    "couponTypeId": 1,
    "code": "WASH",
    "name": "洗碗券",
    "description": "指定对方洗碗",
    "pointsCost": 30,
    "status": "PENDING_ACCEPT",
    "role": "OWNER",
    "ownerName": "小林",
    "counterpartyName": "小王",
    "acceptedAt": null,
    "completionDueAt": null,
    "canUse": false,
    "canAccept": false,
    "canReject": false,
    "canConfirm": false,
    "createdAt": "2026-11-17 20:30:00"
  }
]
```

`role`：

```text
OWNER  当前用户是卡券拥有者
TARGET 当前用户是对方指定的执行人
```

前端按钮依赖：

```text
canUse      拥有者 + UNUSED
canAccept   执行人 + PENDING_ACCEPT
canReject   执行人 + PENDING_ACCEPT
canConfirm  拥有者 + PENDING_COMPLETION + 已到三天
```

### POST `/v1/coupons/{id}/use`

```json
{ "requestNo": "..." }
```

- 只有拥有者可以操作。
- `UNUSED -> PENDING_ACCEPT`。
- `counterpartyUserId` = 空间内另一名成员。
- 通知对方接受。

### POST `/v1/coupons/{id}/accept`

- 只有 `counterpartyUserId` 可以操作。
- `PENDING_ACCEPT -> PENDING_COMPLETION`。
- `acceptedAt = now`。
- `completionDueAt = acceptedAt + 3 天`。
- 立即创建一条通知给拥有者：对方已接受卡券。
- 再创建 `completionDueAt` 的定时通知给拥有者：可以确认完成。
- 两个时间点都先写站内通知，再检查微信订阅授权。

### POST `/v1/coupons/{id}/reject`

```json
{ "reason": "最近不方便" }
```

- 只有执行人可以操作。
- `PENDING_ACCEPT -> REJECTED`。
- 退还拥有者 `pointsCost`，写 `COUPON_REFUND`。
- 卡券不可再次使用。

### POST `/v1/coupons/{id}/confirm-completion`

```json
{ "completed": true }
```

- 只有拥有者可以操作。
- 必须在 `completionDueAt` 之后。
- `completed=true`：
  - `PENDING_COMPLETION -> COMPLETED`
  - 执行人获得 `floor(pointsCost * 20%)`
  - 写 `COUPON_REWARD`
- `completed=false`：
  - `PENDING_COMPLETION -> FAILED`
  - 执行人扣 `floor(pointsCost * 40%)`
  - 拥有者获得实际扣除金额
  - 两条流水使用同一个 `groupNo`
  - 余额不足时扣到 0，不出现负余额
- 结算后写 `settledAt`。

## 6. 通知

### GET `/v1/notifications?page=1&size=20`

用于站内通知列表；微信订阅消息失败时至少站内可见。

### POST `/v1/notifications/subscriptions`

```json
{ "templateIds": ["template-id-1"] }
```

- 前端在用户点击「微信提醒」或打卡/使用卡券时调用 `uni.requestSubscribeMessage`。
- 后端记录用户已授权的模板，发送前检查授权。
- 模板 ID 从环境变量配置，不写死在前端：
  - `VITE_WX_TMPL_CHORE_CONFIRM`
  - `VITE_WX_TMPL_COUPON_ACCEPT`
  - `VITE_WX_TMPL_COUPON_COMPLETE`

### POST `/v1/notifications/{id}/read`

标记站内通知已读。

## 7. 微信订阅消息（后端实现）

微信订阅消息是**用户一次授权、后端一次发送**，不能由前端直接给对方发。

流程：

```text
用户 A 点击「微信提醒」
→ 前端 uni.requestSubscribeMessage
→ 微信返回 accept / reject
→ 前端 POST /notifications/subscriptions
→ 后端保存 openid + templateId + 授权状态

业务事件发生
→ 写 notification
→ 事务提交后立即 dispatch
→ 查 A 的订阅授权
→ 获取微信 access_token
→ 调用 subscribeMessage.send
→ 成功标记 SENT，并写入 used_at
```

注意：

- `app_user.openid` 已有，不需要前端传。
- access_token 必须后端缓存，不能每次请求微信。
- 一次订阅通常只能发送一次；发送后写入 `used_at`。
- 用户拒绝授权时只写站内通知，不能强发。
- 模板字段按模板分别映射：
  - 劳动待确认：`thing1` / `time2` / `thing12`
  - 卡券待接受/拒绝：`thing13` / `date8` / `thing6`
  - 卡券待确认完成：`thing1` / `time2` / `thing3`
- 三个场景使用不同模板 ID，避免一次性授权互相消耗。
- 微信接口失败不能阻断积分/卡券主事务。
- 后端模板 ID 通过 `WX_TMPL_CHORE_CONFIRM`、`WX_TMPL_COUPON_ACCEPT`、`WX_TMPL_COUPON_COMPLETE` 注入。

## 8. RocketMQ 设计

### 原则

```text
积分和卡券的数据库事务是同步的；
RocketMQ 只处理事务提交后的通知、延迟提醒和异步任务。
```

当前第一版没有接 RocketMQ：业务事务提交后立即异步投递，`NotificationScheduler` 每 5 秒扫描补发；RocketMQ 留到通知量上来后再接。

不要把加积分、扣积分、卡券状态变更本身交给 MQ 异步完成。

### 建议事件

```text
CHORE_CLAIMED
CHORE_CONFIRMED
CHORE_REJECTED
COUPON_USED
COUPON_ACCEPTED
COUPON_REJECTED
COUPON_COMPLETION_DUE
COUPON_SETTLED
```

Topic 建议：

```text
dinner-plan-chore
dinner-plan-coupon
```

消息字段：

```json
{
  "eventId": "uuid",
  "eventType": "CHORE_CLAIMED",
  "spaceId": 1,
  "userId": 2,
  "bizId": 100,
  "occurredAt": "2026-11-17 20:30:00"
}
```

### 可靠发送

推荐 Outbox：

```text
业务事务
├─ 更新积分/卡券
└─ 写 event_outbox
        ↓
定时发布器 / RocketMQ 事务消息
        ↓
RocketMQ
        ↓
通知消费者
```

消费者按 `eventId` 幂等。

### 三天后提醒

两种实现：

1. RocketMQ 延迟消息：接受卡券时发送延迟 3 天消息。
2. 数据库 `notification.scheduledAt` + 定时扫描。

当前规模建议先用数据库定时扫描；RocketMQ 延迟消息作为后续扩展。

## 9. Redis 设计

只用于已确认劳动的连续打卡 bitmap：

```text
{prefix}:v1:chore:confirmed:{spaceId}:{userId}:COOK:{yyyy}
{prefix}:v1:chore:confirmed:{spaceId}:{userId}:WASH:{yyyy}
```

- offset = dayOfYear - 1
- 只有 `CONFIRMED` 后 `SETBIT`
- TTL 400 天
- Redis 失败回源 MySQL
- 不能用 `BITCOUNT` 判断连续天数

## 10. 后端待实现清单

- [ ] `daily_chore` 表与状态机
- [ ] 每日唯一约束和确认人校验
- [ ] 积分账户、积分流水、余额事务
- [ ] 连续天数和里程碑奖励
- [ ] Redis bitmap 写入/重建
- [ ] 卡券兑换、使用、接受、拒绝、完成结算
- [ ] 积分退还和 40%/20% 结算
- [ ] 通知表、定时扫描、站内通知
- [ ] 微信订阅授权记录
- [ ] 微信 access_token 缓存和 subscribeMessage.send
- [ ] RocketMQ Outbox、生产者和通知消费者
