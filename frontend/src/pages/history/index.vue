<template>
  <view class="page history-page">
    <view class="page-hero history-hero">
      <view class="page-hero__top">
        <text class="page-hero__eyebrow">MEMORIES</text>
        <text class="history-count">{{ total }} 顿</text>
      </view>
      <view class="page-hero__title">吃过的都记得</view>
      <view class="page-hero__desc">一起好好吃饭的记录，留在这里慢慢翻。</view>
    </view>

    <view v-if="loading && !records.length" class="empty-tip">正在翻找回忆…</view>

    <EmptyState
      v-else-if="!records.length"
      title="还没有完成的晚餐"
      description="完成一份菜单后，这里会留下你们的晚餐记录"
      action-text="去首页看看"
      @action="goHome"
    />

    <template v-else>
      <view
        v-for="item in records"
        :key="item.id"
        class="card history-card"
        @tap="goDetail(item)"
      >
        <view class="between">
          <view class="date-text">
            {{ shortDateText(item.planDate) }} · {{ weekdayText(item.planDate) }}
          </view>
          <t-tag theme="default" variant="light" size="small">{{ item.servings }} 人</t-tag>
        </view>
        <view class="dish-names">
          {{ item.recipeNames.join(' · ') }}
          <text v-if="item.recipeCount > item.recipeNames.length" class="more">
            +{{ item.recipeCount - item.recipeNames.length }}
          </text>
        </view>
        <view class="history-meta">
          <text>{{ item.recipeCount }} 道菜</text>
          <text class="dot">·</text>
          <text>{{ minutesText(item.totalCookMinutes) }}</text>
          <text class="arrow">›</text>
        </view>
      </view>

      <view v-if="hasMore" class="load-more" @tap="loadMore">
        {{ loading ? '加载中…' : '加载更多' }}
      </view>
      <view v-else class="end-tip">没有更多了</view>
    </template>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onShow, onReachBottom } from '@dcloudio/uni-app'
import request from '../../utils/request'
import { useUserStore } from '../../store/user'
import { shortDateText, weekdayText, minutesText } from '../../utils/format'
import { handleError } from '../../utils/feedback'
import EmptyState from '../../components/empty-state/empty-state.vue'

const store = useUserStore()
const state = store.state

const records = ref([])
const total = ref(0)
const pageNo = ref(1)
const loading = ref(false)
const loaded = ref(false)

const hasMore = computed(() => records.value.length < total.value)

async function load(reset) {
  if (loading.value) {
    return
  }
  loading.value = true
  try {
    await store.bootstrap()
    if (!state.spaceId) {
      records.value = []
      total.value = 0
      return
    }
    pageNo.value = reset ? 1 : pageNo.value
    const data = await request.get('/meal-plans', {
      status: 'COMPLETED',
      page: pageNo.value,
      size: 10
    })
    records.value = reset ? data.records : records.value.concat(data.records)
    total.value = data.total
    loaded.value = true
  } catch (err) {
    handleError(err, '加载历史失败')
  } finally {
    loading.value = false
  }
}

function loadMore() {
  if (!hasMore.value || loading.value) {
    return
  }
  pageNo.value += 1
  load(false)
}

function goDetail(item) {
  uni.navigateTo({ url: '/pages/plan/index?planId=' + item.id })
}

function goHome() {
  uni.switchTab({ url: '/pages/home/index' })
}

onShow(() => {
  if (state.spaceId) {
    load(true)
  } else {
    store.bootstrap().then(() => load(true)).catch(() => {})
  }
})

onReachBottom(loadMore)
</script>

<style scoped>
.history-count {
  font-size: 21rpx;
  color: rgba(241, 235, 220, 0.66);
}

.history-card {
  position: relative;
  padding-left: 30rpx;
  transition: transform 0.15s ease;
}

.history-card::before {
  content: '';
  position: absolute;
  left: 0;
  top: 28rpx;
  bottom: 28rpx;
  width: 6rpx;
  border-radius: 0 6rpx 6rpx 0;
  background: #dce9d3;
}

.date-text {
  font-size: 25rpx;
  font-weight: 650;
  color: #5c6f5e;
  letter-spacing: 1rpx;
}

.dish-names {
  margin-top: 14rpx;
  font-size: 29rpx;
  font-weight: 600;
  color: #33382f;
  line-height: 1.55;
}

.more {
  color: #8b8b80;
  margin-left: 6rpx;
}

.history-meta {
  margin-top: 14rpx;
  display: flex;
  align-items: center;
  gap: 10rpx;
  font-size: 23rpx;
  color: #9a9a8f;
}

.dot {
  color: #c9c2b4;
}

.arrow {
  margin-left: auto;
  font-size: 32rpx;
  color: #b3b3a8;
}

.load-more {
  text-align: center;
  padding: 24rpx;
  color: #8b8b80;
  font-size: 25rpx;
}

.end-tip {
  text-align: center;
  padding: 24rpx;
  color: #b6b1a5;
  font-size: 22rpx;
}
</style>
