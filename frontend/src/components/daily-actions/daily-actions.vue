<template>
  <view v-if="visible" class="card duty-card">
    <view class="duty-head">
      <view>
        <text class="duty-kicker">TONIGHT'S DUTY</text>
        <view class="section-title duty-title">今晚谁劳动</view>
      </view>
      <view class="duty-head-right">
        <view class="duty-bell" @tap.stop="subscribe">
          <view class="duty-bell__dome"></view>
          <view class="duty-bell__base"></view>
          <view class="duty-bell__clapper"></view>
        </view>
        <view class="duty-wallet-pill" @tap="goWallet">
          <view class="duty-coin"></view>
          <text class="duty-wallet-value">{{ account ? account.balance : '--' }}</text>
          <text class="duty-wallet-label">小金库</text>
          <text class="duty-wallet-arrow">›</text>
        </view>
      </view>
    </view>

    <view class="duty-grid">
      <view
        v-for="item in displayActions"
        :key="item.actionType"
        class="duty-item"
        :class="{
          done: item.record && item.record.status === 'CONFIRMED',
          wash: item.actionType === 'WASH'
        }"
      >
        <view class="duty-top">
          <view class="duty-badge" :class="{ wash: item.actionType === 'WASH' }">
            {{ item.actionType === 'COOK' ? '灶' : '碗' }}
          </view>
          <view class="duty-heading">
            <view class="duty-name">{{ item.label }}</view>
          </view>
          <text class="duty-points-pill" :class="{ wash: item.actionType === 'WASH' }">
            +{{ item.basePoints }}分
          </text>
        </view>

        <view class="duty-state">
          <template v-if="item.record">
            <view class="duty-owner">
              <image
                v-if="item.record.userAvatar"
                class="duty-avatar duty-avatar--image"
                :src="avatarUrl(item.record.userAvatar)"
                mode="aspectFill"
              />
              <view v-else class="duty-avatar" :class="{ wash: item.actionType === 'WASH' }">
                {{ (item.record.userName || 'TA').slice(0, 1) }}
              </view>
              <text class="duty-owner-name">
                {{ item.record.mine ? '你已接单' : (item.record.userName || 'TA') + ' 已接单' }}
              </text>
            </view>
          </template>
          <text v-else class="duty-waiting">虚位以待～</text>
        </view>

        <view v-if="item.record" class="duty-status">
          {{ statusText(item.record) }}
        </view>

        <view class="duty-action">
          <template v-if="item.record && item.record.canConfirm">
            <view class="duty-actions">
              <view class="duty-btn primary" @tap="confirmAction(item.record)">确认</view>
              <view class="duty-btn ghost" @tap="rejectAction(item.record)">拒绝</view>
            </view>
          </template>
          <view
            v-else-if="!item.record && item.canClaim"
            class="duty-claim"
            :class="{ wash: item.actionType === 'WASH' }"
            @tap="claim(item)"
          >
            {{ item.claimText }}
            <text class="duty-claim-arrow">→</text>
          </view>
          <view v-else-if="!item.record" class="duty-btn disabled">对方已认领</view>
          <view v-else class="duty-btn disabled">{{ actionText(item.record) }}</view>
        </view>
      </view>
    </view>

    <view v-if="confirmations.length" class="duty-confirm">
      <view class="duty-kicker">TO CONFIRM</view>
      <view v-for="row in confirmations" :key="row.id" class="duty-confirm-row">
        <view class="duty-confirm-copy">
          <text class="duty-confirm-name">{{ row.userName || 'TA' }} 昨晚{{ row.actionType === 'COOK' ? '做饭' : '刷碗' }}</text>
          <text class="duty-confirm-points">确认后 +{{ row.totalPoints || row.basePoints }} 分</text>
        </view>
        <view class="duty-confirm-actions">
          <view class="duty-mini primary" @tap="confirmAction(row)">确认</view>
          <view class="duty-mini ghost" @tap="rejectAction(row)">拒绝</view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import request from '../../utils/request'
import config from '../../config'
import { useUserStore } from '../../store/user'
import { handleError, toast } from '../../utils/feedback'
import { requestNotificationSubscription } from '../../utils/subscribe'

const store = useUserStore()
const state = store.state

const account = ref(null)
const todayData = ref(null)
const loading = ref(false)

const visible = computed(() => !!state.spaceId)

function avatarUrl(url) {
  if (url && url.startsWith('/uploads/')) {
    return config.ASSET_BASE_URL + url
  }
  return url
}
const confirmations = computed(() => (todayData.value && todayData.value.pendingConfirmations) || [])
const displayActions = computed(() => {
  const records = (todayData.value && todayData.value.actions) || []
  const byType = {}
  for (const record of records) {
    byType[record.actionType] = record
  }
  return [
    buildAction('COOK', '做饭', 15, byType.COOK),
    buildAction('WASH', '刷碗', 10, byType.WASH)
  ]
})

function buildAction(actionType, label, defaultPoints, item) {
  const hasRecord = !!(item && item.id)
  return {
    actionType,
    label,
    claimText: actionType === 'COOK' ? '我来掌勺' : '我来洗碗',
    basePoints: (item && item.basePoints) || defaultPoints,
    record: hasRecord ? item : null,
    canClaim: hasRecord ? false : (item ? item.canClaim !== false : true)
  }
}

async function load() {
  if (!state.spaceId || loading.value) {
    return
  }
  loading.value = true
  try {
    const [points, today] = await Promise.all([
      request.get('/points/account'),
      request.get('/daily-actions/today')
    ])
    account.value = points
    todayData.value = today
  } catch (err) {
    handleError(err, '加载今晚劳动失败')
  } finally {
    loading.value = false
  }
}

function statusText(record) {
  if (record.status === 'PENDING_CONFIRMATION') {
    return record.mine ? '等待对方确认' : '等待你确认'
  }
  if (record.status === 'CONFIRMED') {
    return '已完成 +' + (record.totalPoints || 0) + ' 分'
  }
  if (record.status === 'REJECTED') {
    return '对方已拒绝'
  }
  return '已过期'
}

function actionText(record) {
  if (record.status === 'PENDING_CONFIRMATION' && record.mine) {
    return '等待对方确认'
  }
  if (record.status === 'CONFIRMED') {
    return '今晚已完成'
  }
  return '不可操作'
}

async function claim(item) {
  if (!state.spaceId) {
    return
  }
  await requestNotificationSubscription()
  try {
    await request.post('/daily-actions/' + item.actionType + '/claim')
    toast('已记录，等对方确认后加分')
    await load()
  } catch (err) {
    handleError(err, '记录劳动失败')
  }
}

async function confirmAction(record) {
  try {
    await request.post('/daily-actions/' + record.id + '/confirm')
    toast('已确认，积分已入账')
    await load()
  } catch (err) {
    handleError(err, '确认失败')
  }
}

async function rejectAction(record) {
  const ok = await new Promise((resolve) => {
    uni.showModal({
      title: '拒绝确认',
      content: '拒绝后本次劳动不会获得积分，确定吗？',
      confirmColor: '#b06a5c',
      success: (res) => resolve(!!res.confirm),
      fail: () => resolve(false)
    })
  })
  if (!ok) {
    return
  }
  try {
    await request.post('/daily-actions/' + record.id + '/reject', {})
    toast('已拒绝')
    await load()
  } catch (err) {
    handleError(err, '拒绝失败')
  }
}

async function subscribe() {
  const result = await requestNotificationSubscription()
  if (!result.configured) {
    toast('请先配置微信订阅消息模板')
    return
  }
  if (result.accepted.length) {
    toast('微信提醒已开启')
  } else if (result.error) {
    toast('订阅失败：' + result.error)
  } else if (result.supported === false) {
    toast('当前环境不支持微信订阅')
  } else {
    toast('你取消了授权，请再点一次并选择允许')
  }
}

function goWallet() {
  uni.navigateTo({ url: '/pages/wallet/index' })
}

watch(() => state.spaceId, load)
onMounted(load)
</script>

<style scoped>
.duty-card {
  padding: 26rpx 24rpx 20rpx;
  background: linear-gradient(145deg, #fffdf9 0%, #f5f0e5 100%);
}

.duty-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20rpx;
}

.duty-kicker {
  display: block;
  color: #a38f6f;
  font-size: 17rpx;
  font-weight: 600;
  letter-spacing: 3rpx;
}

.duty-title {
  margin: 4rpx 0 0;
}

.duty-head-right {
  display: flex;
  align-items: center;
  gap: 14rpx;
  padding-top: 2rpx;
}

.duty-bell {
  position: relative;
  width: 40rpx;
  height: 40rpx;
  flex: 0 0 40rpx;
  border-radius: 50%;
  background: #f0ece2;
}

.duty-bell__dome {
  position: absolute;
  left: 12rpx;
  top: 10rpx;
  width: 16rpx;
  height: 15rpx;
  border: 2rpx solid #7d8d7c;
  border-bottom: 0;
  border-radius: 9rpx 9rpx 3rpx 3rpx;
}

.duty-bell__base {
  position: absolute;
  left: 10rpx;
  top: 24rpx;
  width: 20rpx;
  height: 2rpx;
  border-radius: 2rpx;
  background: #7d8d7c;
}

.duty-bell__clapper {
  position: absolute;
  left: 18rpx;
  top: 27rpx;
  width: 4rpx;
  height: 4rpx;
  border-radius: 50%;
  background: #7d8d7c;
}

.duty-wallet {
  display: flex;
  align-items: baseline;
  gap: 8rpx;
  padding-top: 4rpx;
}

.duty-balance {
  color: #294634;
  font-size: 40rpx;
  font-weight: 700;
  line-height: 1;
}

.duty-wallet-label {
  color: #7d8d7c;
  font-size: 20rpx;
}

.duty-grid {
  display: flex;
  gap: 16rpx;
  margin-top: 22rpx;
}

.duty-item {
  flex: 1;
  min-width: 0;
  padding: 18rpx;
  border-radius: 20rpx;
  background: #fffdf9;
  border: 1rpx solid #ebe3d5;
}

.duty-item.done {
  background: #f0f5ee;
  border-color: #dbe7d8;
}

.duty-item.wash {
  background: #fffaf4;
  border-color: #ecdfd0;
}

.duty-item.wash.done {
  background: #fbf3e8;
  border-color: #ead9c5;
}

.duty-top {
  display: flex;
  align-items: center;
  gap: 12rpx;
}

.duty-badge {
  flex: 0 0 44rpx;
  width: 44rpx;
  height: 44rpx;
  border-radius: 50%;
  background: #e8f0e9;
  color: #47624d;
  font-size: 21rpx;
  font-weight: 700;
  line-height: 44rpx;
  text-align: center;
}

.duty-badge.wash {
  background: #f6e7d8;
  color: #9a623f;
}

.duty-copy {
  min-width: 0;
}

.duty-name {
  color: #303b32;
  font-size: 27rpx;
  font-weight: 600;
}

.duty-points {
  margin-top: 3rpx;
  color: #a09077;
  font-size: 20rpx;
}

.duty-status {
  margin-top: 14rpx;
  color: #7b8b79;
  font-size: 21rpx;
}

.duty-actions {
  display: flex;
  gap: 10rpx;
  margin-top: 14rpx;
}

.duty-btn,
.duty-mini {
  height: 58rpx;
  line-height: 58rpx;
  border-radius: 14rpx;
  text-align: center;
  font-size: 21rpx;
  font-weight: 600;
}

.duty-btn {
  margin-top: 14rpx;
}

.duty-btn.primary,
.duty-mini.primary {
  background: #294634;
  color: #fffdf9;
}

.duty-btn.primary.wash {
  background: #b77950;
}

.duty-btn.ghost,
.duty-mini.ghost {
  background: #f4f0e7;
  color: #657266;
}

.duty-btn.disabled {
  background: #f1ede4;
  color: #a6a093;
}

.duty-actions .duty-btn {
  flex: 1;
  margin-top: 0;
}

.duty-confirm {
  margin-top: 22rpx;
  padding-top: 18rpx;
  border-top: 1rpx dashed #ded4c2;
}

.duty-confirm-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14rpx;
  padding: 12rpx 0 0;
}

.duty-confirm-copy {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4rpx;
}

.duty-confirm-name {
  color: #3f4b40;
  font-size: 23rpx;
  font-weight: 600;
}

.duty-confirm-points {
  color: #9c8e77;
  font-size: 19rpx;
}

.duty-confirm-actions {
  display: flex;
  gap: 8rpx;
  flex-shrink: 0;
}

.duty-mini {
  width: 76rpx;
  height: 48rpx;
  line-height: 48rpx;
}

/* 子卡片：去掉边框，用极浅色块区分 */
.duty-item {
  position: relative;
  overflow: hidden;
  padding: 14rpx 14rpx 13rpx;
  border: 0;
  background: #f8f6f2;
}

.duty-item.wash {
  background: #fdf8f2;
}

.duty-item.done {
  background: #f2f7f1;
}

.duty-item.wash.done {
  background: #fbf4e9;
}

.duty-top {
  min-height: 40rpx;
  gap: 8rpx;
}

.duty-badge {
  flex: 0 0 40rpx;
  width: 40rpx;
  height: 40rpx;
  line-height: 40rpx;
}

.duty-heading {
  flex: 1;
  min-width: 0;
}

.duty-name {
  color: #303b32;
  font-size: 29rpx;
  font-weight: 700;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.duty-points-pill {
  flex: 0 0 auto;
  padding: 4rpx 10rpx;
  border-radius: 999rpx;
  background: #e6efe3;
  color: #4f7355;
  font-size: 18rpx;
  font-weight: 600;
  line-height: 1.3;
  white-space: nowrap;
}

.duty-points-pill.wash {
  background: #f6e7d8;
  color: #9a623f;
}

.duty-state {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 72rpx;
  margin-top: 8rpx;
  padding: 10rpx 0;
}

.duty-owner {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 5rpx;
  min-width: 0;
}

.duty-avatar {
  width: 42rpx;
  height: 42rpx;
  flex: 0 0 42rpx;
  border-radius: 50%;
  background: #dfeade;
  color: #4f7355;
  font-size: 19rpx;
  line-height: 42rpx;
  text-align: center;
  overflow: hidden;
}

.duty-avatar.wash {
  background: #f3e0cf;
  color: #9a623f;
}

.duty-avatar--image {
  display: block;
}

.duty-owner-name {
  max-width: 100%;
  overflow: hidden;
  color: #687667;
  font-size: 19rpx;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.duty-waiting {
  color: #a49b8b;
  font-size: 24rpx;
  letter-spacing: 1rpx;
}

.duty-status {
  margin-top: 0;
  color: #879084;
  font-size: 18rpx;
  text-align: center;
}

.duty-action {
  margin-top: 10rpx;
  padding-top: 10rpx;
  border-top: 1rpx solid #ece5d9;
}

.duty-action .duty-actions {
  margin-top: 0;
}

.duty-action .duty-btn {
  margin-top: 0;
}

/* 轻量认领按钮 */
.duty-claim {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6rpx;
  height: 56rpx;
  margin-top: 10rpx;
  border-radius: 999rpx;
  background: rgba(232, 240, 233, 0.9);
  color: #3f5f46;
  font-size: 20rpx;
  font-weight: 600;
}

.duty-claim.wash {
  background: rgba(246, 231, 216, 0.9);
  color: #8f5b3d;
}

.duty-claim-arrow {
  font-size: 22rpx;
  font-weight: 400;
}

.duty-btn {
  height: 58rpx;
  margin-top: 12rpx;
}

.duty-actions .duty-btn {
  margin-top: 12rpx;
}

/* 右上角：独立铃铛 + 小金库胶囊 */
.duty-head-right {
  gap: 10rpx;
}

.duty-wallet-pill {
  display: flex;
  align-items: center;
  gap: 5rpx;
  padding: 7rpx 12rpx 7rpx 9rpx;
  border-radius: 999rpx;
  background: #f5edde;
  color: #7c684c;
  line-height: 1;
}

.duty-coin {
  width: 20rpx;
  height: 20rpx;
  border-radius: 50%;
  background: #d7b77e;
  box-shadow: inset 0 0 0 3rpx #f5edde;
}

.duty-wallet-value {
  margin-left: 6rpx;
  color: #5d513e;
  font-size: 28rpx;
  font-weight: 700;
}

.duty-wallet-label {
  color: #9b896c;
  font-size: 17rpx;
}

.duty-wallet-arrow {
  margin-left: 1rpx;
  color: #b1a184;
  font-size: 22rpx;
}

.duty-bell {
  width: 38rpx;
  height: 38rpx;
  flex: 0 0 38rpx;
}
</style>
