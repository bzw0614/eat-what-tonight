<template>
  <view class="page home-page">
    <view class="home-hero">
      <view class="home-nav">
        <view class="home-nav__copy">
          <text class="home-nav__date">{{ todayText }}</text>
          <text class="home-nav__greet">Hi，{{ nickname }}，今晚想吃点什么？</text>
        </view>
      </view>

      <view class="home-table">
        <view class="home-table__top">
          <text class="home-table__kicker">TONIGHT'S TABLE</text>
          <text class="home-table__status">{{ plan ? MEAL_STATUS_TEXT[plan.status] : '待安排' }}</text>
        </view>

        <view v-if="loading" class="home-table__loading">正在准备今晚的菜单…</view>

        <template v-else-if="plan">
          <view class="home-dishes">
            <text
              v-for="item in planDishes"
              :key="item.id"
              class="home-dish"
            >{{ item.name }}</text>
            <text v-if="extraDishCount" class="home-dish home-dish--more">+{{ extraDishCount }}</text>
          </view>
          <view class="home-table__meta">
            <text>{{ plan.servings }} 人</text>
            <text class="dot">·</text>
            <text>{{ minutesText(plan.totalCookMinutes) }}</text>
            <text class="dot">·</text>
            <text>{{ plan.items.length }} 道菜</text>
          </view>
          <view class="home-actions">
            <view class="home-cta" hover-class="home-cta--pressed" @tap="goPlan">
              查看菜单 <text class="home-cta__arrow">→</text>
            </view>
            <view
              v-if="plan.shoppingList"
              class="home-link"
              hover-class="home-link--pressed"
              @tap="goShopping(plan.shoppingList.id)"
            >采购清单</view>
          </view>
        </template>

        <template v-else>
          <view class="home-empty-title">今晚还没定菜单</view>
          <view class="home-empty-desc">从推荐里挑两道，或者去菜谱里慢慢选</view>
          <view class="home-actions">
            <view class="home-cta" hover-class="home-cta--pressed" @tap="goRecipes">
              去选菜 <text class="home-cta__arrow">→</text>
            </view>
          </view>
        </template>
      </view>
    </view>

    <EmptyState
      v-if="!state.spaceId && !loading"
      title="还没有双人空间"
      description="创建空间或输入 TA 的邀请码，一起决定今天的晚餐"
      action-text="去创建 / 加入"
      @action="goSpace"
    />

    <template v-else>
      <DailyActions />

      <view v-if="loading" class="loading-card card">
        <text class="muted">正在准备今天的菜单…</text>
      </view>

      <template v-if="!plan">
        <view class="home-section-head">
          <view class="section-title">今天吃点啥</view>
          <text class="home-section-link" @tap="goRecipes">去菜谱 ›</text>
        </view>

        <view v-if="recommendations.length" class="recipe-grid">
          <view v-for="item in recommendations" :key="item.id" class="grid-item">
            <RecipeCard
              :recipe="item"
              :selected="selectedIds.includes(item.id)"
              @open="goRecipe"
              @add="onAdd"
            />
          </view>
        </view>
        <EmptyState
          v-else-if="!loading"
          title="今天还没有推荐"
          description="去菜谱里看看，挑一道今晚想吃的"
          action-text="去菜谱"
          @action="goRecipes"
        />
      </template>

      <view class="home-note">
        <text class="home-note-kicker">A SMALL REMINDER</text>
        <text class="home-note-text">认真吃饭，就是认真生活。</text>
      </view>
    </template>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onShow, onHide, onPullDownRefresh } from '@dcloudio/uni-app'
import { startSync, stopSync } from '../../utils/sync'
import request from '../../utils/request'
import { useUserStore } from '../../store/user'
import { todayString, weekdayText, minutesText } from '../../utils/format'
import { MEAL_STATUS_TEXT } from '../../utils/constants'
import { getSelection, toggleSelection } from '../../utils/selection'
import { handleError, toast } from '../../utils/feedback'
import RecipeCard from '../../components/dish-card/dish-card.vue'
import EmptyState from '../../components/empty-state/empty-state.vue'
import DailyActions from '../../components/daily-actions/daily-actions.vue'

const store = useUserStore()
const state = store.state

const loading = ref(true)
const plan = ref(null)
const recommendations = ref([])
const selectedIds = ref([])
const today = ref(todayString())

const todayText = computed(() => {
  const [, month, day] = today.value.split('-')
  return parseInt(month, 10) + '月' + parseInt(day, 10) + '日 · ' + weekdayText(today.value)
})
const nickname = computed(() => (state.user && state.user.nickname) || '朋友')
const planDishes = computed(() => {
  const items = plan.value && plan.value.items ? plan.value.items : []
  return items.slice(0, 4)
})
const extraDishCount = computed(() => {
  const items = plan.value && plan.value.items ? plan.value.items : []
  return Math.max(0, items.length - 4)
})

async function load() {
  try {
    today.value = todayString()
    await store.bootstrap()
    selectedIds.value = getSelection().map((item) => item.id)
    if (!state.spaceId) {
      plan.value = null
      recommendations.value = []
      return
    }
    const [page, recommend] = await Promise.all([
      request.get('/meal-plans', {
        from: today.value,
        to: today.value,
        page: 1,
        size: 1
      }),
      request.get('/recipes/recommend', { count: 4 })
    ])
    recommendations.value = recommend
    plan.value = page.records && page.records.length
      ? await request.get('/meal-plans/' + page.records[0].id)
      : null
  } catch (err) {
    handleError(err, '加载首页失败')
  } finally {
    loading.value = false
    uni.stopPullDownRefresh()
  }
}

async function syncRefresh() {
  if (!state.spaceId) {
    return
  }
  const page = await request.get('/meal-plans', {
    from: today.value,
    to: today.value,
    page: 1,
    size: 1
  })
  plan.value = page.records && page.records.length
    ? await request.get('/meal-plans/' + page.records[0].id)
    : null
}

function onAdd(recipe) {
  const list = toggleSelection(recipe)
  selectedIds.value = list.map((item) => item.id)
  toast(list.some((item) => item.id === recipe.id) ? '已加入菜单' : '已移出菜单')
}

function goSpace() {
  uni.switchTab({ url: '/pages/space/index' })
}

function goRecipes() {
  uni.switchTab({ url: '/pages/recipes/index' })
}

function goRecipe(recipe) {
  uni.navigateTo({ url: '/pages/recipe-detail/index?id=' + recipe.id })
}

function goPlan() {
  if (plan.value) {
    uni.navigateTo({ url: '/pages/plan/index?planId=' + plan.value.id })
  }
}

function goShopping(listId) {
  uni.navigateTo({ url: '/pages/shopping/index?listId=' + listId })
}

onShow(() => {
  load()
  startSync(syncRefresh, 'home')
})
onHide(() => stopSync('home'))
onPullDownRefresh(load)
</script>

<style scoped>
.home-page {
  padding-top: 20rpx;
  padding-bottom: calc(320rpx + env(safe-area-inset-bottom));
}

.home-hero {
  position: relative;
  overflow: hidden;
  margin: 0 0 28rpx;
  padding: 24rpx 26rpx 28rpx;
  border-radius: 32rpx;
  color: #f8f4e9;
  background:
    radial-gradient(circle at 92% 8%, rgba(190, 215, 176, 0.24), rgba(190, 215, 176, 0) 42%),
    linear-gradient(145deg, #1e3528 0%, #2b4935 62%, #385b42 100%);
  box-shadow: 0 18rpx 40rpx rgba(30, 52, 39, 0.18);
}

.home-nav {
  position: relative;
  z-index: 2;
}

.home-nav__copy {
  display: flex;
  flex-direction: column;
  gap: 3rpx;
  min-width: 0;
}

.home-nav__date {
  color: rgba(241, 235, 220, 0.5);
  font-size: 18rpx;
  letter-spacing: 3rpx;
}

.home-nav__greet {
  color: #f3ecdf;
  font-size: 25rpx;
  font-weight: 500;
  letter-spacing: 0;
}

.home-table {
  position: relative;
  z-index: 1;
  margin-top: 18rpx;
  padding: 16rpx 0 0;
  border-top: 1rpx solid rgba(241, 235, 220, 0.12);
}

.home-table__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
}

.home-table__kicker {
  color: rgba(241, 235, 220, 0.48);
  font-size: 16rpx;
  letter-spacing: 3rpx;
}

.home-table__status {
  padding: 4rpx 12rpx;
  border: 1rpx solid rgba(220, 233, 211, 0.24);
  border-radius: 999rpx;
  color: rgba(220, 233, 211, 0.84);
  font-size: 18rpx;
}

.home-table__loading {
  padding: 18rpx 0 4rpx;
  color: rgba(241, 235, 220, 0.66);
  font-size: 23rpx;
}

.home-dishes {
  display: flex;
  flex-wrap: wrap;
  gap: 10rpx;
  margin-top: 16rpx;
}

.home-dish {
  padding: 7rpx 14rpx;
  border-radius: 10rpx;
  background: rgba(255, 253, 249, 0.1);
  color: #f4eddf;
  font-size: 22rpx;
  line-height: 1.35;
}

.home-dish--more {
  color: rgba(241, 235, 220, 0.58);
  background: transparent;
  border: 1rpx dashed rgba(241, 235, 220, 0.2);
}

.home-table__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 9rpx;
  margin-top: 14rpx;
  color: rgba(241, 235, 220, 0.58);
  font-size: 20rpx;
}

.home-table__meta .dot {
  color: rgba(241, 235, 220, 0.26);
}

.home-empty-title {
  margin-top: 12rpx;
  color: #fbf7ec;
  font-size: 32rpx;
  font-weight: 700;
  letter-spacing: -0.5rpx;
}

.home-empty-desc {
  margin-top: 5rpx;
  color: rgba(241, 235, 220, 0.6);
  font-size: 22rpx;
  line-height: 1.55;
}

.home-actions {
  display: flex;
  align-items: center;
  gap: 22rpx;
  margin-top: 18rpx;
}

.home-cta {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8rpx;
  padding: 12rpx 22rpx;
  border-radius: 999rpx;
  background: #d49a6a;
  color: #2c3b2e;
  font-size: 23rpx;
  font-weight: 700;
  line-height: 1.2;
  box-shadow: 0 8rpx 18rpx rgba(20, 35, 24, 0.16);
}

.home-cta__arrow {
  font-size: 22rpx;
  font-weight: 400;
}

.home-cta--pressed {
  opacity: 0.8;
  transform: translateY(1rpx);
}

.home-link {
  color: rgba(241, 235, 220, 0.72);
  font-size: 22rpx;
  padding: 10rpx 0;
}

.home-link--pressed {
  opacity: 0.65;
}

.home-section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
  margin: 4rpx 0 20rpx;
}

.home-section-head .section-title {
  margin: 0;
}

.home-section-link {
  color: #7d8d7c;
  font-size: 21rpx;
  padding: 8rpx 0 8rpx 12rpx;
}

.home-note {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6rpx;
  margin: 46rpx 0 10rpx;
  text-align: center;
}

.home-note-kicker {
  color: #aaa294;
  font-size: 15rpx;
  letter-spacing: 4rpx;
}

.home-note-text {
  color: #677666;
  font-family: Georgia, 'Times New Roman', 'Songti SC', serif;
  font-size: 26rpx;
}

.loading-card {
  padding: 40rpx;
}

.home-page .empty-state {
  margin-bottom: 22rpx;
}
</style>
