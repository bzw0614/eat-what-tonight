<template>
  <view class="page wallet-page">
    <EmptyState
      v-if="!state.spaceId && !loading"
      title="先加入你们的小家"
      description="爱的小金库只属于你们两个人"
      action-text="去创建 / 加入"
      @action="goSpace"
    />

    <template v-else>
      <view class="page-hero wallet-hero">
        <view class="page-hero__top">
          <text class="page-hero__eyebrow">LOVE VAULT</text>
          <text class="wallet-partner">{{ account.partnerName || '两个人的小金库' }}</text>
        </view>
        <view class="page-hero__title">爱的小金库</view>
        <view class="wallet-balance">
          <text class="wallet-balance-number">{{ account.balance || 0 }}</text>
          <text class="wallet-balance-unit">积分</text>
        </view>
        <view class="wallet-meta">
          <text>已获得 {{ account.totalEarned || 0 }}</text>
          <text class="dot">·</text>
          <text>已使用 {{ account.totalSpent || 0 }}</text>
          <text v-if="account.pendingPoints" class="dot">·</text>
          <text v-if="account.pendingPoints">{{ account.pendingPoints }} 待确认</text>
        </view>
        <view class="wallet-streaks">
          <text>做饭连续 {{ account.cookStreak || 0 }} 天</text>
          <text class="dot">·</text>
          <text>刷碗连续 {{ account.washStreak || 0 }} 天</text>
        </view>
      </view>

      <view class="card notify-card" @tap="subscribe">
        <view class="notify-copy">
          <view class="notify-title">微信提醒</view>
          <view class="notify-desc">
            {{ subscribed ? '已开启，对方确认或卡券到期会收到通知' : '开启后，对方确认和卡券结算会通知你' }}
          </view>
        </view>
        <text class="notify-arrow">›</text>
      </view>

      <view class="wallet-tabs">
        <view
          v-for="tab in tabs"
          :key="tab.key"
          class="wallet-tab"
          :class="{ active: activeTab === tab.key }"
          @tap="activeTab = tab.key"
        >
          {{ tab.label }}
        </view>
      </view>

      <template v-if="activeTab === 'transactions'">
        <view v-if="transactions.length" class="card transaction-card">
          <view
            v-for="item in transactions"
            :key="item.id"
            class="transaction-row"
          >
            <view class="transaction-main">
              <view class="transaction-title">{{ item.remark || entryTypeText(item.entryType) }}</view>
              <view class="transaction-time">{{ timeText(item.createdAt) }}</view>
            </view>
            <view class="transaction-side">
              <text class="transaction-amount" :class="{ minus: item.amount < 0 }">
                {{ item.amount > 0 ? '+' : '' }}{{ item.amount }}
              </text>
              <text class="transaction-balance">余 {{ item.balanceAfter }}</text>
            </view>
          </view>
        </view>
        <view v-else class="empty-tip">还没有积分明细，今晚做顿饭或刷个碗吧</view>
      </template>

      <template v-else-if="activeTab === 'mall'">
        <view v-if="mall.length" class="coupon-list">
          <view v-for="coupon in mall" :key="coupon.id" class="coupon-card mall-card">
            <view class="coupon-stub">
              <text class="coupon-seal">券</text>
            </view>
            <view class="coupon-body">
              <view class="coupon-name">{{ coupon.name }}</view>
              <view class="coupon-desc">{{ coupon.description }}</view>
              <view class="coupon-foot">
                <text class="coupon-price">{{ coupon.pointsPrice }} 积分</text>
                <view class="coupon-action primary" @tap="redeem(coupon)">兑换</view>
              </view>
            </view>
          </view>
        </view>
        <view v-else class="empty-tip">兑换商城正在准备中</view>
      </template>

      <template v-else>
        <view v-if="mine.length" class="coupon-list">
          <view v-for="coupon in mine" :key="coupon.id" class="coupon-card">
            <view class="coupon-stub" :class="{ muted: coupon.status === 'COMPLETED' }">
              <text class="coupon-seal">券</text>
            </view>
            <view class="coupon-body">
              <view class="coupon-head">
                <view class="coupon-name">{{ coupon.name }}</view>
                <text class="coupon-status" :class="statusClass(coupon.status)">
                  {{ statusText(coupon.status) }}
                </text>
              </view>
              <view class="coupon-desc">{{ coupon.description }}</view>
              <view class="coupon-meta">
                {{ coupon.role === 'TARGET' ? '来自 ' + (coupon.ownerName || 'TA') : '给 ' + (coupon.counterpartyName || 'TA') }}
                <text v-if="coupon.pointsCost"> · {{ coupon.pointsCost }} 积分</text>
              </view>
              <view v-if="couponActions(coupon).length" class="coupon-actions">
                <view
                  v-for="action in couponActions(coupon)"
                  :key="action.key"
                  class="coupon-action"
                  :class="action.primary ? 'primary' : 'ghost'"
                  @tap="onCouponAction(coupon, action.key)"
                >
                  {{ action.label }}
                </view>
              </view>
            </view>
          </view>
        </view>
        <view v-else class="empty-tip">还没有卡券，去兑换商城看看吧</view>
      </template>
    </template>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import request from '../../utils/request'
import { useUserStore } from '../../store/user'
import { handleError, toast } from '../../utils/feedback'
import { hasWechatTemplates, requestNotificationSubscription } from '../../utils/subscribe'
import EmptyState from '../../components/empty-state/empty-state.vue'

const store = useUserStore()
const state = store.state

const loading = ref(true)
const account = ref({})
const transactions = ref([])
const mall = ref([])
const mine = ref([])
const activeTab = ref('transactions')
const subscribed = ref(false)

const tabs = [
  { key: 'transactions', label: '积分明细' },
  { key: 'mall', label: '兑换商城' },
  { key: 'mine', label: '我的卡券' }
]

const statusMap = {
  UNUSED: '未使用',
  PENDING_ACCEPT: '待对方接受',
  REJECTED: '已拒绝',
  PENDING_COMPLETION: '待确认完成',
  COMPLETED: '已完成',
  FAILED: '未完成',
  EXPIRED: '已过期',
  CANCELLED: '已取消'
}

const entryTypeMap = {
  CHORE_BASE: '劳动积分',
  CHORE_STREAK_BONUS: '连续劳动奖励',
  COUPON_REDEEM: '兑换卡券',
  COUPON_REFUND: '卡券退还',
  COUPON_REWARD: '卡券完成奖励',
  COUPON_PENALTY: '卡券未完成扣除',
  COUPON_COMPENSATION: '卡券未完成补偿',
  ADJUST: '积分调整'
}

function statusText(status) {
  return statusMap[status] || status || '未知状态'
}

function statusClass(status) {
  if (status === 'COMPLETED' || status === 'UNUSED') return 'good'
  if (status === 'FAILED' || status === 'REJECTED') return 'bad'
  return 'pending'
}

function entryTypeText(type) {
  return entryTypeMap[type] || '积分变动'
}

function timeText(value) {
  if (!value) return ''
  return String(value).slice(5, 16).replace('T', ' ')
}

function couponActions(coupon) {
  const actions = []
  if (coupon.canUse) actions.push({ key: 'use', label: '使用', primary: true })
  if (coupon.canAccept) actions.push({ key: 'accept', label: '接受', primary: true })
  if (coupon.canReject) actions.push({ key: 'reject', label: '拒绝' })
  if (coupon.canConfirm) {
    actions.push({ key: 'done', label: '已完成', primary: true })
    actions.push({ key: 'not_done', label: '未完成' })
  }
  return actions
}

async function load() {
  if (!state.spaceId) {
    loading.value = false
    return
  }
  loading.value = true
  try {
    const [points, tx, shop, my] = await Promise.all([
      request.get('/points/account'),
      request.get('/points/transactions?page=1&size=50'),
      request.get('/coupons/mall'),
      request.get('/coupons/mine')
    ])
    account.value = points || {}
    transactions.value = (tx && tx.records) || []
    mall.value = shop || []
    mine.value = my || []
  } catch (err) {
    handleError(err, '加载小金库失败')
  } finally {
    loading.value = false
  }
}

async function subscribe() {
  const result = await requestNotificationSubscription()
  if (!result.configured) {
    toast(hasWechatTemplates() ? '当前环境不支持微信订阅' : '请先配置微信订阅模板')
    return
  }
  subscribed.value = result.accepted.length > 0
  if (subscribed.value) {
    toast('微信提醒已开启')
  } else if (result.error) {
    toast('订阅失败：' + result.error)
  } else if (result.supported === false) {
    toast('当前环境不支持微信订阅')
  } else {
    toast('你取消了授权，请再点一次并选择允许')
  }
}

async function redeem(coupon) {
  const ok = await confirmBox(`用 ${coupon.pointsPrice} 积分兑换「${coupon.name}」？`, '兑换卡券')
  if (!ok) return
  try {
    await request.post('/coupons/' + coupon.id + '/redeem', { requestNo: requestNo() })
    toast('兑换成功，已放进我的卡券')
    activeTab.value = 'mine'
    await load()
  } catch (err) {
    handleError(err, '兑换失败')
  }
}

async function onCouponAction(coupon, action) {
  if (action === 'use') {
    const ok = await confirmBox(`使用「${coupon.name}」并通知对方？`, '使用卡券')
    if (!ok) return
    await requestNotificationSubscription()
    try {
      await request.post('/coupons/' + coupon.id + '/use', { requestNo: requestNo() })
      toast('已通知对方，等待接受')
      await load()
    } catch (err) {
      handleError(err, '使用卡券失败')
    }
    return
  }
  if (action === 'accept') {
    try {
      await request.post('/coupons/' + coupon.id + '/accept')
      toast('已接受，三天后提醒使用方确认')
      await load()
    } catch (err) {
      handleError(err, '接受失败')
    }
    return
  }
  if (action === 'reject') {
    const ok = await confirmBox('拒绝后这张卡券会退回给对方，确定吗？', '拒绝卡券')
    if (!ok) return
    try {
      await request.post('/coupons/' + coupon.id + '/reject', {})
      toast('已拒绝')
      await load()
    } catch (err) {
      handleError(err, '拒绝失败')
    }
    return
  }
  const completed = action === 'done'
  const ok = await confirmBox(
    completed ? '确认对方已经完成这次卡券约定？' : '确认对方没有完成？未完成会按规则结算。',
    '确认卡券'
  )
  if (!ok) return
  try {
    await request.post('/coupons/' + coupon.id + '/confirm-completion', { completed })
    toast(completed ? '已确认完成' : '已按未完成结算')
    await load()
  } catch (err) {
    handleError(err, '确认失败')
  }
}

function requestNo() {
  return Date.now().toString(36) + Math.random().toString(36).slice(2, 10)
}

function confirmBox(content, title) {
  return new Promise((resolve) => {
    uni.showModal({
      title,
      content,
      confirmColor: '#294634',
      success: (res) => resolve(!!res.confirm),
      fail: () => resolve(false)
    })
  })
}

function goSpace() {
  uni.switchTab({ url: '/pages/space/index' })
}

onShow(load)
</script>

<style scoped>
.wallet-hero {
  background:
    radial-gradient(circle at 88% 8%, rgba(220, 233, 211, 0.22), transparent 38%),
    linear-gradient(145deg, #1e3528 0%, #2b4935 65%, #3d5a44 100%);
}

.wallet-partner {
  color: rgba(241, 235, 220, 0.6);
  font-size: 20rpx;
}

.wallet-balance {
  display: flex;
  align-items: baseline;
  gap: 10rpx;
  margin-top: 20rpx;
}

.wallet-balance-number {
  color: #fbf7ec;
  font-size: 76rpx;
  font-weight: 700;
  line-height: 1;
  letter-spacing: -2rpx;
}

.wallet-balance-unit {
  color: rgba(241, 235, 220, 0.66);
  font-size: 23rpx;
}

.wallet-meta,
.wallet-streaks {
  position: relative;
  z-index: 1;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10rpx;
  margin-top: 16rpx;
  color: rgba(241, 235, 220, 0.65);
  font-size: 21rpx;
}

.wallet-streaks {
  margin-top: 8rpx;
  color: rgba(220, 233, 211, 0.75);
}

.dot {
  color: rgba(241, 235, 220, 0.3);
}

.notify-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18rpx;
  padding: 20rpx 24rpx;
}

.notify-title {
  color: #3f4b40;
  font-size: 24rpx;
  font-weight: 600;
}

.notify-desc {
  margin-top: 4rpx;
  color: #9a9487;
  font-size: 20rpx;
  line-height: 1.5;
}

.notify-arrow {
  color: #a6a093;
  font-size: 34rpx;
}

.wallet-tabs {
  display: flex;
  gap: 8rpx;
  margin: 6rpx 0 20rpx;
  padding: 6rpx;
  border-radius: 18rpx;
  background: #eee7da;
}

.wallet-tab {
  flex: 1;
  height: 62rpx;
  line-height: 62rpx;
  border-radius: 14rpx;
  color: #8d897d;
  font-size: 23rpx;
  text-align: center;
}

.wallet-tab.active {
  background: #fffdf9;
  color: #294634;
  font-weight: 600;
  box-shadow: 0 4rpx 12rpx rgba(74, 65, 50, 0.08);
}

.transaction-card {
  padding: 8rpx 24rpx;
}

.transaction-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18rpx;
  padding: 18rpx 0;
  border-bottom: 1rpx solid #f0e9dc;
}

.transaction-row:last-child {
  border-bottom: none;
}

.transaction-main {
  min-width: 0;
}

.transaction-title {
  color: #3d473e;
  font-size: 25rpx;
  line-height: 1.4;
}

.transaction-time {
  margin-top: 4rpx;
  color: #aaa295;
  font-size: 19rpx;
}

.transaction-side {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  flex-shrink: 0;
  gap: 3rpx;
}

.transaction-amount {
  color: #4f7355;
  font-size: 29rpx;
  font-weight: 700;
}

.transaction-amount.minus {
  color: #b06a5c;
}

.transaction-balance {
  color: #aaa295;
  font-size: 18rpx;
}

.coupon-list {
  display: flex;
  flex-direction: column;
  gap: 16rpx;
}

.coupon-card {
  display: flex;
  gap: 0;
  overflow: hidden;
  border-radius: 22rpx;
  background: #fffdf9;
  border: 1rpx solid #ebe3d5;
  box-shadow: 0 8rpx 22rpx rgba(74, 65, 50, 0.04);
}

.coupon-stub {
  flex: 0 0 78rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #e8f0e9;
  border-right: 1rpx dashed #cbd9c9;
}

.coupon-stub.muted {
  background: #f0ece5;
  border-right-color: #ded7cb;
}

.coupon-seal {
  width: 42rpx;
  height: 42rpx;
  border-radius: 50%;
  background: #fffdf9;
  color: #5f7d63;
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 23rpx;
  line-height: 42rpx;
  text-align: center;
}

.coupon-body {
  flex: 1;
  min-width: 0;
  padding: 20rpx 20rpx 18rpx;
}

.coupon-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12rpx;
}

.coupon-name {
  color: #303b32;
  font-size: 28rpx;
  font-weight: 600;
  line-height: 1.35;
}

.coupon-status {
  flex-shrink: 0;
  padding: 3rpx 10rpx;
  border-radius: 999rpx;
  font-size: 18rpx;
  line-height: 1.4;
}

.coupon-status.good {
  background: #e8f0e9;
  color: #4f7355;
}

.coupon-status.pending {
  background: #f8f0e1;
  color: #9a7c51;
}

.coupon-status.bad {
  background: #f6e9e5;
  color: #b06a5c;
}

.coupon-desc {
  margin-top: 6rpx;
  color: #8d897d;
  font-size: 21rpx;
  line-height: 1.55;
}

.coupon-meta {
  margin-top: 10rpx;
  color: #a49b8b;
  font-size: 19rpx;
}

.coupon-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
  margin-top: 16rpx;
}

.coupon-price {
  color: #9a7c51;
  font-size: 25rpx;
  font-weight: 600;
}

.coupon-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10rpx;
  margin-top: 16rpx;
}

.coupon-action {
  min-width: 92rpx;
  height: 54rpx;
  line-height: 54rpx;
  padding: 0 20rpx;
  border-radius: 13rpx;
  font-size: 21rpx;
  font-weight: 600;
  text-align: center;
}

.coupon-action.primary {
  background: #294634;
  color: #fffdf9;
}

.coupon-action.ghost {
  background: #f4f0e7;
  color: #647064;
}
</style>
