<template>
  <view class="page shopping-page">
    <view v-if="loading" class="empty-tip">正在准备清单…</view>

    <EmptyState
      v-else-if="!list"
      title="还没有采购清单"
      description="确认菜单后，系统会按食材合并数量并自动生成"
      action-text="去看菜单"
      @action="goPlan"
    />

    <template v-else>
      <view class="page-hero shopping-hero">
        <view class="page-hero__top">
          <text class="page-hero__eyebrow">SHOPPING · {{ dateText }}</text>
          <text class="shopping-status">{{ list.status === 'DONE' ? '已归档' : '采购中' }}</text>
        </view>
        <view class="page-hero__title">今晚买这些</view>
        <view class="page-hero__desc">{{ list.items.length }} 项食材，按菜谱自动合并数量。</view>
        <view class="page-hero__meta">
          <text class="hero-pill strong">待购 {{ list.summary.pendingCount }}</text>
          <text class="hero-pill">已购 {{ list.summary.purchasedCount }}</text>
          <text class="hero-pill">不买 {{ list.summary.skippedCount }}</text>
          <text class="hero-pill">常备 {{ list.summary.pantrySkippedCount }}</text>
        </view>
      </view>

      <view v-if="list.stale" class="stale-banner">
        <text>菜单已变更，清单可能过期</text>
        <text class="stale-action" @tap="regenerate">重新生成</text>
      </view>

      <view v-if="!list.editable" class="readonly-tip">
        {{ list.status === 'DONE'
          ? '晚餐已完成，清单已归档，仅可查看'
          : '撤回后清单只读，重新确认菜单后可勾选' }}
      </view>

      <view v-for="group in groups" :key="group.key" class="card">
        <view class="section-title">{{ group.title }}（{{ group.items.length }}）</view>
        <view v-for="item in group.items" :key="item.id" class="item-row">
          <view class="check-wrap">
            <view
              v-if="item.status !== 'SKIPPED'"
              class="check"
              :class="{ on: item.status === 'PURCHASED', disabled: !list.editable }"
              @tap="onCheckTap(item)"
            >
              <text v-if="item.status === 'PURCHASED'" class="check-mark">✓</text>
            </view>
            <view v-else class="skip-dot">—</view>
          </view>
          <view class="item-main">
            <view class="item-name">{{ item.name }}</view>
            <view class="item-meta">
              <text class="qty">{{ formatQty(item.requiredQty) }} {{ item.unit }}</text>
              <text v-if="item.pantry" class="chip pantry-chip">常备</text>
              <text v-if="item.skipReason === 'OWNED'" class="chip owned-chip">家里已有</text>
              <text v-if="item.note" class="note">{{ item.note }}</text>
            </view>
          </view>
          <view v-if="list.editable" class="item-action" @tap="onActionTap(item)">
            <text v-if="item.status !== 'SKIPPED'">已有</text>
            <text v-else>恢复</text>
          </view>
          <view v-else class="item-action readonly">
            <text v-if="item.status === 'PURCHASED'">已购</text>
            <text v-else-if="item.status === 'SKIPPED'">{{ SKIP_REASON_TEXT[item.skipReason] || '不买' }}</text>
          </view>
        </view>
      </view>

      <view v-if="!list.items.length" class="card empty-tip">清单空空的</view>

      <view class="bottom-bar">
        <view class="bar-btn">
          <view class="bottom-action ghost" hover-class="bottom-action-hover" @tap="goPlan">看菜单</view>
        </view>
        <view class="bar-btn">
          <view
            class="bottom-action primary"
            :class="{ disabled: regenerating }"
            hover-class="bottom-action-hover"
            @tap="regenerate"
          >{{ regenerating ? '生成中…' : '重新生成' }}</view>
        </view>
      </view>
    </template>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { startSync, stopSync } from '../../utils/sync'
import request from '../../utils/request'
import { todayString, shortDateText, weekdayText, formatQty } from '../../utils/format'
import { SKIP_REASON_TEXT } from '../../utils/constants'
import { confirm, handleError, toast } from '../../utils/feedback'

const list = ref(null)
const loading = ref(true)
const regenerating = ref(false)
const listId = ref(null)
const planId = ref(null)

const dateText = computed(() => {
  if (!list.value) {
    return shortDateText(todayString())
  }
  return shortDateText(list.value.planDate) + ' · ' + weekdayText(list.value.planDate)
})

const groups = computed(() => {
  const items = (list.value && list.value.items) || []
  return [
    {
      key: 'pending',
      title: '待购',
      items: items.filter((item) => item.status === 'PENDING')
    },
    {
      key: 'purchased',
      title: '已购',
      items: items.filter((item) => item.status === 'PURCHASED')
    },
    {
      key: 'skipped',
      title: '不买',
      items: items.filter((item) => item.status === 'SKIPPED')
    }
  ].filter((group) => group.items.length > 0)
})

function onCheckTap(item) {
  if (!list.value.editable) {
    return
  }
  updateItem(item, {
    status: item.status === 'PURCHASED' ? 'PENDING' : 'PURCHASED'
  })
}

async function loadList(id) {
  const data = await request.get('/shopping-lists/' + id)
  list.value = data
  listId.value = data.id
  planId.value = data.planId
}

async function generate() {
  regenerating.value = true
  try {
    const data = await request.post('/meal-plans/' + planId.value + '/shopping-list')
    list.value = data
    listId.value = data.id
  } catch (err) {
    if (err.code === 40903) {
      toast('菜单还没确认，先去确认菜单')
      setTimeout(() => {
        uni.redirectTo({ url: '/pages/plan/index?planId=' + planId.value })
      }, 800)
    } else {
      handleError(err, '生成清单失败')
    }
  } finally {
    loading.value = false
    regenerating.value = false
  }
}

async function load() {
  try {
    if (listId.value) {
      await loadList(listId.value)
      loading.value = false
    } else if (planId.value) {
      await generate()
    } else {
      loading.value = false
    }
  } catch (err) {
    handleError(err, '加载清单失败')
    loading.value = false
  }
}

async function syncRefresh() {
  if (!listId.value || regenerating.value) {
    return
  }
  try {
    await loadList(listId.value)
  } catch (err) {
    if (err.code === 40401) {
      // 对方撤回或重新生成会导致旧清单失效，尝试跟随到最新清单
      await recoverList()
    } else {
      throw err
    }
  }
}

async function recoverList() {
  if (!planId.value) {
    stopSync('shopping')
    toast('清单已失效，请返回后重新进入')
    return
  }
  const plan = await request.get('/meal-plans/' + planId.value)
  if (plan.shoppingList && plan.shoppingList.id) {
    await loadList(plan.shoppingList.id)
    toast('清单已被对方重新生成')
    return
  }
  stopSync('shopping')
  toast('对方撤回了菜单，清单已删除')
  setTimeout(() => {
    uni.redirectTo({ url: '/pages/plan/index?planId=' + planId.value })
  }, 800)
}

async function updateItem(item, payload) {
  if (!list.value || !list.value.editable) {
    return
  }
  try {
    const result = await request.patch(
      '/shopping-lists/' + list.value.id + '/items/' + item.id,
      payload
    )
    list.value.summary = result.summary
    await loadList(list.value.id)
  } catch (err) {
    handleError(err, '更新失败')
    if (err.code === 40903) {
      await loadList(list.value.id)
    }
  }
}

function onActionTap(item) {
  if (!list.value.editable) {
    return
  }
  if (item.status === 'SKIPPED') {
    updateItem(item, { status: 'PENDING' })
    toast('已恢复为待购')
  } else {
    updateItem(item, { status: 'SKIPPED', skipReason: 'OWNED' })
    toast('已标记家里已有')
  }
}

async function regenerate() {
  if (!planId.value || regenerating.value) {
    return
  }
  const ok = await confirm('按最新菜单重新生成清单？已购 / 已有状态会保留。')
  if (!ok) {
    return
  }
  regenerating.value = true
  try {
    const data = await request.post('/meal-plans/' + planId.value + '/shopping-list')
    list.value = data
    listId.value = data.id
    toast('清单已更新')
  } catch (err) {
    if (err.code === 40903) {
      toast('菜单状态已变化，请先查看菜单')
      uni.navigateTo({ url: '/pages/plan/index?planId=' + planId.value })
    } else {
      handleError(err, '重新生成失败')
    }
  } finally {
    regenerating.value = false
  }
}

function goPlan() {
  if (planId.value) {
    uni.navigateTo({ url: '/pages/plan/index?planId=' + planId.value })
  } else {
    uni.switchTab({ url: '/pages/home/index' })
  }
}

onLoad((options) => {
  if (options.listId) {
    listId.value = Number(options.listId)
  }
  if (options.planId) {
    planId.value = Number(options.planId)
  }
  load()
})

onShow(() => {
  if (!loading.value && listId.value) {
    syncRefresh().catch(() => {})
  }
  startSync(syncRefresh, 'shopping')
})
onHide(() => stopSync('shopping'))
onUnload(() => stopSync('shopping'))
</script>

<style scoped>
.shopping-status {
  font-size: 21rpx;
  color: rgba(241, 235, 220, 0.66);
}

.stale-banner {
  margin: 0 0 22rpx;
  padding: 18rpx 22rpx;
  border-radius: 16rpx;
  background: #f8ecd8;
  color: #9a651f;
  font-size: 24rpx;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.stale-action {
  color: #7c5a22;
  font-weight: 600;
  text-decoration: underline;
}

.readonly-tip {
  margin: 0 4rpx 20rpx;
  font-size: 23rpx;
  color: #a09a8c;
}

.item-row {
  display: flex;
  align-items: center;
  gap: 14rpx;
  padding: 20rpx 0;
  border-bottom: 1rpx solid #f2ecdf;
}

.item-row:last-child {
  border-bottom: none;
}

.check-wrap {
  width: 48rpx;
  flex-shrink: 0;
  display: flex;
  justify-content: center;
}

.check {
  width: 40rpx;
  height: 40rpx;
  border-radius: 50%;
  border: 2rpx solid #d3ccbd;
  background: #fffdf9;
  display: flex;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
}

.check.on {
  background: #6f8f74;
  border-color: #6f8f74;
}

.check.disabled {
  opacity: 0.55;
}

.check-mark {
  color: #fffdf9;
  font-size: 24rpx;
  line-height: 1;
}

.skip-dot {
  color: #c9c2b4;
  font-size: 28rpx;
  line-height: 40rpx;
}

.item-main {
  flex: 1;
  min-width: 0;
}

.item-name {
  font-size: 29rpx;
  color: #353a33;
}

.item-meta {
  margin-top: 6rpx;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10rpx;
}

.qty {
  font-size: 23rpx;
  color: #7f8a7c;
}

.chip {
  font-size: 20rpx;
  padding: 2rpx 12rpx;
  border-radius: 999rpx;
}

.pantry-chip {
  background: #f7ecda;
  color: #9a651f;
}

.owned-chip {
  background: #e9efe8;
  color: #4f7355;
}

.note {
  font-size: 21rpx;
  color: #a4a499;
}

.item-action {
  padding: 8rpx 18rpx;
  border-radius: 999rpx;
  border: 1rpx solid #e2e8dd;
  color: #5f7d64;
  font-size: 23rpx;
}

.item-action.readonly {
  border-color: transparent;
  color: #a4a499;
}

.bar-btn {
  flex: 1;
  min-width: 0;
}

.bar-btn .bottom-action {
  width: 100%;
}
</style>
