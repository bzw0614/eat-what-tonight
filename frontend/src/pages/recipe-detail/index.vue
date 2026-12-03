<template>
  <view class="page detail-page">
    <view v-if="loading" class="empty-tip">正在加载菜谱…</view>

    <EmptyState
      v-else-if="!state.spaceId"
      title="先加入一个空间"
      description="加入双人空间后才能把菜谱加入菜单"
      action-text="去创建 / 加入"
      @action="goSpace"
    />

    <template v-else-if="recipe">
      <view class="detail-hero">
        <DishCover :src="recipe.imageUrl" :name="recipe.name" size="120rpx" />
        <view class="detail-shade"></view>
        <view v-if="recipe.status === 'DISABLED'" class="detail-status">已停用</view>
        <view class="detail-copy">
          <text class="detail-eyebrow">{{ categoryText }} · {{ recipe.ingredients.length }} 种食材</text>
          <view class="detail-name">{{ recipe.name }}</view>
          <view class="detail-meta">
            {{ minutesText(recipe.cookMinutes) }} · 配方基准 {{ recipe.baseServings }} 人份
          </view>
        </view>
      </view>

      <view v-if="recipe.description" class="card detail-desc">
        {{ recipe.description }}
      </view>

      <view class="card owner-card">
        <view class="owner-head">
          <view>
            <view class="owner-title">菜品管理</view>
            <view class="muted">仅你们空间可见</view>
          </view>
          <text v-if="recipe.status === 'DISABLED'" class="owner-state">已停用</text>
        </view>
        <view class="owner-actions">
          <view class="owner-btn" hover-class="owner-btn-hover" @tap="goEdit">编辑</view>
          <view
            class="owner-btn"
            :class="{ danger: recipe.status === 'ENABLED' }"
            hover-class="owner-btn-hover"
            @tap="toggleStatus"
          >
            {{ recipe.status === 'ENABLED' ? '停用' : '启用' }}
          </view>
          <view class="owner-btn delete" hover-class="owner-btn-hover" @tap="removeRecipe">删除</view>
        </view>
      </view>

      <view class="card">
        <view class="section-title">食材配方（{{ recipe.baseServings }} 人份）</view>
        <view
          v-for="(ing, index) in recipe.ingredients"
          :key="ing.ingredientId"
          class="ing-row"
          :class="{ last: index === recipe.ingredients.length - 1 }"
        >
          <view class="ing-left">
            <text class="ing-name">{{ ing.name }}</text>
            <t-tag v-if="ing.pantry" size="small" theme="warning" variant="light">常备</t-tag>
          </view>
          <text class="ing-qty">{{ formatQty(ing.quantity) }} {{ ing.unit }}</text>
        </view>
        <view class="ing-tip">数量为 {{ recipe.baseServings }} 人份，生成清单时会按用餐人数自动换算</view>
      </view>

      <view v-if="recipe.steps && recipe.steps.length" class="card">
        <view class="section-title">烹饪步骤（{{ recipe.steps.length }}）</view>
        <view
          v-for="(step, index) in recipe.steps"
          :key="step.id || index"
          class="cook-step"
          :class="{ last: index === recipe.steps.length - 1 }"
        >
          <view class="cook-step-no">{{ step.stepNo || index + 1 }}</view>
          <text class="cook-step-text">{{ step.content }}</text>
        </view>
      </view>

      <view v-if="recipe.status !== 'DISABLED'" class="bottom-bar detail-bar">
        <view class="selected-info" @tap="goPlan">
          <text class="sel-count">{{ selectedCount }}</text>
          <text class="sel-label">道菜已选</text>
        </view>
        <view
          class="bottom-action"
          :class="selected ? 'ghost' : 'primary'"
          hover-class="bottom-action-hover"
          @tap="toggle"
        >
          {{ selected ? '已加入菜单' : '加入菜单' }}
        </view>
        <view
          class="bottom-action ghost"
          hover-class="bottom-action-hover"
          @tap="goPlan"
        >
          去定菜单
        </view>
      </view>
      <view v-else class="bottom-bar">
        <text class="disabled-tip">该菜品已停用，可在上方重新启用</text>
      </view>
    </template>

    <EmptyState
      v-else
      title="菜谱不存在"
      description="它可能已被下架，去看看其他菜吧"
      action-text="返回选菜"
      @action="goRecipes"
    />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import request from '../../utils/request'
import { useUserStore } from '../../store/user'
import { getSelection, isSelected, removeSelection, toggleSelection } from '../../utils/selection'
import { formatQty, minutesText } from '../../utils/format'
import { handleError, confirm, toast } from '../../utils/feedback'
import EmptyState from '../../components/empty-state/empty-state.vue'
import DishCover from '../../components/dish-cover/dish-cover.vue'

const store = useUserStore()
const state = store.state

const recipe = ref(null)
const loading = ref(true)
const recipeId = ref(null)
const selectedIds = ref([])

const categoryText = computed(() => (recipe.value && recipe.value.category) || '其他')
const selected = computed(() => selectedIds.value.includes(recipeId.value))
const selectedCount = computed(() => selectedIds.value.length)

async function load() {
  if (!recipeId.value) {
    loading.value = false
    return
  }
  loading.value = true
  try {
    await store.bootstrap()
    if (!state.spaceId) {
      return
    }
    recipe.value = await request.get('/recipes/' + recipeId.value)
  } catch (err) {
    console.warn('[recipe-detail] 加载菜谱失败', { recipeId: recipeId.value, err })
    recipe.value = null
    handleError(err, '加载菜谱失败')
  } finally {
    loading.value = false
  }
}

function toggle() {
  if (!recipe.value) {
    return
  }
  const list = toggleSelection(recipe.value)
  selectedIds.value = list.map((item) => item.id)
  toast(selected.value ? '已加入菜单' : '已移出菜单')
}

function goPlan() {
  if (!selectedCount.value) {
    toast('先选几道菜吧')
    return
  }
  const ids = getSelection().map((item) => item.id)
  uni.navigateTo({ url: '/pages/plan/index?recipeIds=' + ids.join(',') })
}

function markRecipesDirty() {
  uni.setStorageSync('eatwhat_recipes_dirty', 1)
}

function goEdit() {
  if (!recipe.value) {
    return
  }
  uni.navigateTo({ url: '/pages/recipe-edit/index?id=' + recipe.value.id })
}

async function setStatus(nextStatus) {
  recipe.value = await request.patch(
    '/recipes/' + recipe.value.id + '/status',
    { status: nextStatus }
  )
  if (nextStatus === 'DISABLED') {
    selectedIds.value = removeSelection(recipe.value.id).map((item) => item.id)
  }
  markRecipesDirty()
  toast(nextStatus === 'DISABLED' ? '菜品已停用' : '菜品已启用')
}

async function toggleStatus() {
  if (!recipe.value) {
    return
  }
  const nextStatus = recipe.value.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  const ok = await confirm(
    nextStatus === 'DISABLED'
      ? '停用后这道菜不再出现在选菜和推荐中，已确认的计划不受影响。确定停用？'
      : '重新启用这道菜？'
  )
  if (!ok) {
    return
  }
  try {
    await setStatus(nextStatus)
  } catch (err) {
    handleError(err, '更新菜品状态失败')
  }
}

function leaveAfterDelete() {
  const pages = getCurrentPages()
  if (pages.length > 1) {
    uni.navigateBack()
  } else {
    uni.switchTab({ url: '/pages/recipes/index' })
  }
}

async function removeRecipe() {
  if (!recipe.value) {
    return
  }
  const ok = await confirm('删除后不可恢复。如果菜品已被菜单使用，需要先从菜单中移除。确定删除？')
  if (!ok) {
    return
  }
  try {
    await request.del('/recipes/' + recipe.value.id)
    selectedIds.value = removeSelection(recipe.value.id).map((item) => item.id)
    markRecipesDirty()
    toast('菜品已删除')
    setTimeout(leaveAfterDelete, 400)
  } catch (err) {
    if (err.code === 40903) {
      const stop = await confirm(
        (err.message || '该菜品已被菜单使用，不能删除') + '。是否改为停用？'
      )
      if (stop) {
        try {
          await setStatus('DISABLED')
        } catch (statusErr) {
          handleError(statusErr, '停用菜品失败')
        }
      }
      return
    }
    handleError(err, '删除菜品失败')
  }
}

function goRecipes() {
  uni.switchTab({ url: '/pages/recipes/index' })
}

function goSpace() {
  uni.switchTab({ url: '/pages/space/index' })
}

onLoad((options) => {
  const id = Number(options && options.id)
  if (!Number.isInteger(id) || id <= 0) {
    console.error('[recipe-detail] 非法菜谱 id', options)
    toast('菜品参数异常')
    loading.value = false
    return
  }
  recipeId.value = id
  load()
})

onShow(() => {
  selectedIds.value = getSelection().map((item) => item.id)
  if (uni.getStorageSync('eatwhat_recipe_detail_dirty')) {
    uni.removeStorageSync('eatwhat_recipe_detail_dirty')
    load()
  }
})
</script>

<style scoped>
.detail-hero {
  position: relative;
  width: 100%;
  height: 420rpx;
  border-radius: 30rpx;
  overflow: hidden;
  background: #e9e2d4;
  margin-bottom: 22rpx;
}

.detail-shade {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 76%;
  background: linear-gradient(180deg, rgba(24, 39, 29, 0) 0%, rgba(24, 39, 29, 0.72) 100%);
}

.detail-copy {
  position: absolute;
  left: 26rpx;
  right: 26rpx;
  bottom: 24rpx;
  z-index: 2;
}

.detail-eyebrow {
  font-size: 19rpx;
  letter-spacing: 2rpx;
  color: rgba(248, 244, 233, 0.7);
}

.detail-name {
  margin-top: 8rpx;
  font-size: 46rpx;
  line-height: 1.22;
  font-weight: 700;
  color: #fffdf9;
  letter-spacing: -1rpx;
}

.detail-meta {
  margin-top: 8rpx;
  font-size: 22rpx;
  color: rgba(248, 244, 233, 0.68);
}

.detail-status {
  position: absolute;
  top: 20rpx;
  right: 20rpx;
  z-index: 2;
  padding: 6rpx 16rpx;
  border-radius: 999rpx;
  background: rgba(41, 49, 43, 0.62);
  color: #f2ddcf;
  font-size: 20rpx;
}

.detail-desc {
  font-size: 25rpx;
  line-height: 1.75;
  color: #6f6f66;
}

.owner-card {
  padding: 24rpx 28rpx;
}

.owner-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16rpx;
}

.owner-title {
  font-size: 28rpx;
  font-weight: 600;
  color: #30362f;
  margin-bottom: 4rpx;
}

.owner-state {
  padding: 4rpx 14rpx;
  border-radius: 999rpx;
  background: #f1ece2;
  color: #8b8b80;
  font-size: 21rpx;
}

.owner-actions {
  display: flex;
  gap: 12rpx;
  margin-top: 20rpx;
}

.owner-btn {
  flex: 1;
  height: 68rpx;
  line-height: 66rpx;
  text-align: center;
  border-radius: 999rpx;
  border: 1rpx solid #c9d9c9;
  color: #4f7355;
  font-size: 24rpx;
  font-weight: 500;
  box-sizing: border-box;
}

.owner-btn.danger,
.owner-btn.delete {
  border-color: #e5c4bc;
  color: #b06a5c;
}

.owner-btn-hover {
  opacity: 0.72;
}

.disabled-tip {
  flex: 1;
  text-align: center;
  font-size: 25rpx;
  color: #9a9a8f;
  padding: 8rpx 0;
}

.detail-bar .bottom-action {
  flex: 0 0 auto;
}

.ing-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 22rpx 0;
  border-bottom: 1rpx solid #f2ecdf;
}

.ing-row.last {
  border-bottom: none;
}

.ing-left {
  display: flex;
  align-items: center;
  gap: 12rpx;
}

.ing-name {
  font-size: 28rpx;
  color: #3f443e;
}

.ing-qty {
  font-size: 27rpx;
  color: #5f7d64;
  font-weight: 600;
}

.ing-tip {
  margin-top: 16rpx;
  font-size: 22rpx;
  color: #a4a499;
  line-height: 1.6;
}

.cook-step {
  display: flex;
  align-items: flex-start;
  gap: 16rpx;
  padding: 18rpx 0;
  border-bottom: 1rpx solid #f0e9dc;
}

.cook-step.last {
  border-bottom: none;
  padding-bottom: 4rpx;
}

.cook-step-no {
  flex: 0 0 46rpx;
  width: 46rpx;
  height: 46rpx;
  margin-top: 2rpx;
  border-radius: 50%;
  background: #e8f0e9;
  color: #47624d;
  font-size: 22rpx;
  font-weight: 700;
  line-height: 46rpx;
  text-align: center;
}

.cook-step-text {
  flex: 1;
  min-width: 0;
  color: #4a544b;
  font-size: 26rpx;
  line-height: 1.7;
  white-space: pre-wrap;
}

.selected-info {
  display: flex;
  align-items: baseline;
  gap: 6rpx;
  margin-right: 6rpx;
}

.sel-count {
  font-size: 36rpx;
  font-weight: 700;
  color: #5f7d64;
}

.sel-label {
  font-size: 22rpx;
  color: #8b8b80;
}
</style>
