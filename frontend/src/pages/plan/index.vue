<template>
  <view class="page plan-page">
    <view v-if="loading" class="empty-tip">正在加载菜单…</view>

    <EmptyState
      v-else-if="!state.spaceId"
      title="先加入一个空间"
      description="有了双人空间，才能一起定今晚的菜单"
      action-text="去创建 / 加入"
      @action="goSpace"
    />

    <template v-else>
      <view class="page-hero plan-hero">
        <view class="page-hero__top">
          <text class="page-hero__eyebrow">DINNER PLAN</text>
          <text class="plan-status">{{ MEAL_STATUS_TEXT[currentStatus] }}</text>
        </view>
        <view class="page-hero__title">{{ dateTitle }}</view>
        <view class="page-hero__desc">
          {{ isDraft ? '定好菜单后确认，可选择是否同时生成采购清单。' : '菜单已确认，随时可以查看采购清单。' }}
        </view>
        <view class="page-hero__meta">
          <text class="hero-pill">{{ servings }} 人用餐</text>
          <text v-if="plan" class="hero-pill">{{ minutesText(plan.totalCookMinutes) }}</text>
          <text class="hero-pill">{{ items.length }} 道菜</text>
        </view>
      </view>

      <view class="card head-card">
        <view class="section-title">用餐设置</view>

        <view class="form-row" @tap="openDatePicker">
          <text class="form-label">用餐日期</text>
          <view class="form-value">
            <text>{{ planDate }}</text>
            <text v-if="isDraft" class="form-arrow">›</text>
          </view>
        </view>

        <view class="form-row">
          <text class="form-label">用餐人数</text>
          <view v-if="isDraft" class="servings-control">
            <view class="servings-btn" hover-class="servings-btn-hover" @tap="decServings">−</view>
            <text class="servings-value">{{ servings }}</text>
            <view class="servings-btn" hover-class="servings-btn-hover" @tap="incServings">+</view>
          </view>
          <text v-else class="form-value-text">{{ servings }} 人</text>
        </view>

        <view v-if="plan" class="form-row">
          <text class="form-label">总烹饪时间</text>
          <text class="form-value-text">{{ minutesText(plan.totalCookMinutes) }}</text>
        </view>
      </view>

      <view v-if="isDraft" class="card option-card">
        <view class="option-copy">
          <view class="section-title">生成采购清单</view>
          <view class="muted">
            {{ generateShoppingList ? '确认菜单时同步生成' : '本次不生成，稍后可手动生成' }}
          </view>
        </view>
        <switch
          :checked="generateShoppingList"
          color="#6f8f74"
          @change="onGenerateShoppingListChange"
        />
      </view>

      <view class="card">
        <view class="between dish-head">
          <view class="section-title">今晚吃什么（{{ items.length }}/{{ MAX_DISHES }}）</view>
          <view v-if="isDraft" class="add-more" @tap="addMore">+ 加菜</view>
        </view>

        <view v-if="!items.length" class="empty-tip">
          还没有选菜，去菜谱里挑几道吧
          <view class="empty-action" @tap="addMore">去选菜</view>
        </view>

        <view v-for="item in items" :key="item.recipeId" class="dish-row">
          <view class="dish-thumb">
            <DishCover :src="item.imageUrl" :name="item.name" size="32rpx" />
          </view>
          <view class="dish-info" @tap="goRecipe(item.recipeId)">
            <view class="dish-name">{{ item.name }}</view>
            <view class="dish-meta">{{ minutesText(item.cookMinutes) }} · {{ item.baseServings || 2 }} 人份配方</view>
          </view>
          <view v-if="isDraft" class="dish-remove" @tap="removeItem(item.recipeId)">删</view>
        </view>
      </view>

      <view class="card">
        <view class="section-title">备注</view>
        <view v-if="!isDraft" class="remark-readonly">{{ remark || '暂无备注' }}</view>
        <t-textarea
          v-else
          v-model:value="remark"
          :maxlength="200"
          :autosize="true"
          placeholder="例如：少放辣、米饭多煮一点"
        />
      </view>

      <view class="card action-card">
        <view class="action-line">
          <text class="action-label">采购清单</text>
          <t-button
            v-if="plan && plan.shoppingList"
            size="small"
            theme="primary"
            variant="outline"
            @click="goShopping"
          >
            查看清单
          </t-button>
          <t-button
            v-else-if="isConfirmed"
            size="small"
            theme="primary"
            @click="goShopping"
          >
            生成清单
          </t-button>
          <text v-else class="muted">确认菜单后可生成</text>
        </view>
        <view v-if="canDelete" class="delete-line" @tap="deleteVisible = true">删除这份菜单</view>
      </view>
    </template>

    <view v-if="!loading && state.spaceId" class="bottom-bar">
      <template v-if="isDraft">
        <view class="bar-btn">
          <view
            class="bottom-action ghost"
            :class="{ disabled: saving }"
            hover-class="bottom-action-hover"
            @tap="saveDraft"
          >{{ saving ? '保存中…' : '保存草稿' }}</view>
        </view>
        <view class="bar-btn">
          <view
            class="bottom-action primary"
            :class="{ disabled: saving }"
            hover-class="bottom-action-hover"
            @tap="confirmPlan"
          >{{ saving ? '处理中…' : '确认菜单' }}</view>
        </view>
      </template>
      <template v-else-if="isConfirmed">
        <view class="bar-btn">
          <view class="bottom-action ghost" hover-class="bottom-action-hover" @tap="reopen">撤回修改</view>
        </view>
        <view class="bar-btn">
          <view class="bottom-action primary" hover-class="bottom-action-hover" @tap="complete">完成晚餐</view>
        </view>
      </template>
      <template v-else>
        <view class="bar-btn">
          <view class="bottom-action primary" hover-class="bottom-action-hover" @tap="goShopping">查看采购清单</view>
        </view>
        <view class="bar-btn">
          <view class="bottom-action ghost" hover-class="bottom-action-hover" @tap="goHistory">历史晚餐</view>
        </view>
      </template>
    </view>

    <t-date-time-picker
      v-model:visible="datePickerVisible"
      v-model:value="planDate"
      mode="date"
      format="YYYY-MM-DD"
      title="选择用餐日期"
      @confirm="onDateConfirm"
      @cancel="datePickerVisible = false"
    />

    <t-dialog
      :visible="deleteVisible"
      title="删除菜单"
      :content="deleteContent"
      confirm-btn="删除"
      cancel-btn="取消"
      @confirm="doDelete"
      @cancel="deleteVisible = false"
      @close="deleteVisible = false"
    />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { startSync, stopSync } from '../../utils/sync'
import request from '../../utils/request'
import { useUserStore } from '../../store/user'
import {
  MEAL_STATUS_TEXT,
  MEAL_STATUS_THEME
} from '../../utils/constants'
import {
  minutesText,
  todayString,
  shortDateText,
  weekdayText
} from '../../utils/format'
import {
  clearSelection,
  getSelection
} from '../../utils/selection'
import { confirm, handleError, toast } from '../../utils/feedback'
import EmptyState from '../../components/empty-state/empty-state.vue'
import DishCover from '../../components/dish-cover/dish-cover.vue'

const store = useUserStore()
const state = store.state

const loading = ref(true)
const saving = ref(false)
const planId = ref(null)
const MAX_DISHES = 12
const plan = ref(null)
const planDate = ref(todayString())
const servings = ref(2)
const remark = ref('')
const items = ref([])
const datePickerVisible = ref(false)
const deleteVisible = ref(false)
const generateShoppingList = ref(true)

const isDraft = computed(() => !plan.value || plan.value.status === 'DRAFT')
const isConfirmed = computed(() => !!plan.value && plan.value.status === 'CONFIRMED')
const currentStatus = computed(() => (plan.value ? plan.value.status : 'DRAFT'))
const canDelete = computed(() => !!plan.value && plan.value.status !== 'COMPLETED')
const deleteContent = computed(() => {
  if (isConfirmed.value) {
    return '删除后不可恢复，关联的采购清单也会一起删除。确定要删除这份菜单吗？'
  }
  return '删除后不可恢复，确定要删除这份菜单吗？'
})

function decServings() {
  if (isDraft.value && servings.value > 1) {
    servings.value -= 1
  }
}

function onGenerateShoppingListChange(event) {
  generateShoppingList.value = Boolean(event.detail.value)
}

function incServings() {
  if (isDraft.value && servings.value < 4) {
    servings.value += 1
  }
}
const dateTitle = computed(() => {
  if (!planDate.value) {
    return '选择日期'
  }
  return shortDateText(planDate.value) + ' · ' + weekdayText(planDate.value)
})

function toItem(recipe) {
  return {
    recipeId: recipe.id,
    name: recipe.name,
    imageUrl: recipe.imageUrl,
    cookMinutes: recipe.cookMinutes,
    category: recipe.category,
    baseServings: recipe.baseServings
  }
}

function applyPlan(data) {
  plan.value = data
  planId.value = data.id
  planDate.value = data.planDate
  servings.value = data.servings
  remark.value = data.remark || ''
  items.value = (data.items || []).map((item) => ({
    recipeId: item.recipeId,
    name: item.name,
    imageUrl: item.imageUrl,
    cookMinutes: item.cookMinutes,
    category: item.category,
    baseServings: item.baseServings
  }))
}

function mergeItems(cards) {
  cards.forEach((card) => {
    if (!card || items.value.some((item) => item.recipeId === card.recipeId)) {
      return
    }
    if (items.value.length >= MAX_DISHES) {
      return
    }
    items.value.push(card)
  })
}

async function loadPlan() {
  const data = await request.get('/meal-plans/' + planId.value)
  applyPlan(data)
}

/**
 * 本地是否有未保存的修改；有修改时不自动套用对方的更新，避免覆盖输入。
 */
function isPlanDirty() {
  if (!plan.value) {
    return false
  }
  const savedIds = (plan.value.items || []).map((item) => item.recipeId).join(',')
  const currentIds = items.value.map((item) => item.recipeId).join(',')
  return servings.value !== plan.value.servings
    || (remark.value || '') !== (plan.value.remark || '')
    || planDate.value !== plan.value.planDate
    || savedIds !== currentIds
}

async function syncRefreshPlan() {
  if (!planId.value || saving.value) {
    return
  }
  const latest = await request.get('/meal-plans/' + planId.value)
  if (!plan.value) {
    applyPlan(latest)
    return
  }
  if (latest.status !== plan.value.status) {
    // 对方确认 / 撤回 / 完成：状态优先，直接套用最新数据
    applyPlan(latest)
    toast('菜单状态已被对方更新')
    return
  }
  if (!isPlanDirty()) {
    applyPlan(latest)
  }
}

async function loadRecipeCards(ids) {
  const results = await Promise.all(
    ids.slice(0, MAX_DISHES).map((id) =>
      request.get('/recipes/' + id).catch(() => null)
    )
  )
  return results.filter(Boolean).map(toItem)
}

async function findPlanByDate() {
  const page = await request.get('/meal-plans', {
    from: planDate.value,
    to: planDate.value,
    page: 1,
    size: 1
  })
  return page.records && page.records.length ? page.records[0] : null
}

async function init(options) {
  try {
    await store.bootstrap()
    if (!state.spaceId) {
      return
    }
    if (options.planId) {
      planId.value = Number(options.planId)
      await loadPlan()
      return
    }

    if (options.date) {
      planDate.value = options.date
    }
    const urlIds = options.recipeIds
      ? options.recipeIds.split(',').map((id) => Number(id)).filter(Boolean)
      : []
    const selected = getSelection()
    const ids = urlIds.length ? urlIds : selected.map((item) => item.id)
    const cards = await loadRecipeCards(ids)

    const existingSummary = await findPlanByDate()
    if (existingSummary) {
      const existing = await request.get('/meal-plans/' + existingSummary.id)
      applyPlan(existing)
      if (existing.status === 'DRAFT') {
        mergeItems(cards)
        toast('已打开当天的草稿菜单')
      } else {
        toast('当天已有菜单，已为你打开')
      }
    } else {
      items.value = cards
    }
  } catch (err) {
    handleError(err, '加载菜单失败')
  } finally {
    loading.value = false
  }
}

function validate() {
  if (!items.value.length) {
    toast('至少选 1 道菜')
    return false
  }
  if (items.value.length > MAX_DISHES) {
    toast('最多选 ' + MAX_DISHES + ' 道菜')
    return false
  }
  return true
}

async function save() {
  if (!validate()) {
    return null
  }
  saving.value = true
  try {
    const payloadItems = items.value.map((item) => ({ recipeId: item.recipeId }))
    let data
    if (planId.value) {
      data = await request.put('/meal-plans/' + planId.value, {
        servings: servings.value,
        remark: remark.value || null,
        items: payloadItems,
        version: plan.value.version
      })
    } else {
      data = await request.post('/meal-plans', {
        planDate: planDate.value,
        servings: servings.value,
        remark: remark.value || null,
        items: payloadItems
      })
    }
    applyPlan(data)
    clearSelection()
    return data
  } catch (err) {
    if (err.code === 40905 && err.data && err.data.planId) {
      const ok = await confirm('该日期已有菜单，是否打开已有菜单？')
      if (ok) {
        planId.value = err.data.planId
        await loadPlan()
      }
    } else if (err.code === 40904) {
      toast('数据已被修改，已为你刷新')
      if (planId.value) {
        await loadPlan()
      }
    } else if (err.code === 40903) {
      toast(err.message || '当前状态不允许修改')
      if (planId.value) {
        await loadPlan()
      }
    } else {
      handleError(err)
    }
    return null
  } finally {
    saving.value = false
  }
}

async function saveDraft() {
  const data = await save()
  if (data) {
    toast('已保存草稿')
  }
}

async function confirmPlan() {
  let data = plan.value
  if (!data || data.status === 'DRAFT') {
    data = await save()
  }
  if (!data) {
    return
  }
  try {
    const wantShopping = generateShoppingList.value
    const result = await request.post('/meal-plans/' + data.id + '/confirm', {
      version: data.version,
      generateShoppingList: wantShopping
    })
    applyPlan(result)
    if (!wantShopping) {
      toast('菜单已确认，未生成采购清单')
      return
    }
    let hasShoppingList = !!(result.shoppingList && result.shoppingList.id)
    if (!hasShoppingList) {
      await request.post('/meal-plans/' + result.id + '/shopping-list')
      const refreshed = await request.get('/meal-plans/' + result.id)
      applyPlan(refreshed)
      hasShoppingList = true
    }
    toast(hasShoppingList ? '菜单已确认，采购清单已生成' : '菜单已确认')
    const ok = await confirm('菜单已确认，采购清单已生成，去查看？')
    if (ok) {
      goShopping()
    }
  } catch (err) {
    handleError(err, '确认菜单失败')
    if (err.code === 40904 || err.code === 40903) {
      await loadPlan()
    }
  }
}

function goShopping() {
  if (!plan.value) {
    toast('先确认菜单')
    return
  }
  if (plan.value.shoppingList) {
    uni.navigateTo({
      url: '/pages/shopping/index?listId=' + plan.value.shoppingList.id
    })
  } else {
    uni.navigateTo({
      url: '/pages/shopping/index?planId=' + plan.value.id
    })
  }
}

async function reopen() {
  if (!plan.value) {
    return
  }
  const hadShoppingList = !!(plan.value.shoppingList && plan.value.shoppingList.id)
  const ok = await confirm(hadShoppingList
    ? '撤回后菜单回到草稿，已生成的采购清单会一起删除，确定撤回？'
    : '撤回后菜单回到草稿，确定撤回？')
  if (!ok) {
    return
  }
  try {
    const result = await request.post('/meal-plans/' + plan.value.id + '/reopen', {
      version: plan.value.version
    })
    applyPlan(result)
    toast(hadShoppingList ? '已撤回，采购清单已删除' : '已撤回，可以继续修改')
  } catch (err) {
    handleError(err, '撤回失败')
    if (err.code === 40904 || err.code === 40903) {
      await loadPlan()
    }
  }
}

async function complete() {
  if (!plan.value) {
    return
  }
  const ok = await confirm('完成后菜单与清单将归档，不能再修改，确定完成晚餐？')
  if (!ok) {
    return
  }
  try {
    const result = await request.post('/meal-plans/' + plan.value.id + '/complete', {
      version: plan.value.version
    })
    applyPlan(result)
    toast('晚餐已完成')
  } catch (err) {
    handleError(err, '完成失败')
    if (err.code === 40904 || err.code === 40903) {
      await loadPlan()
    }
  }
}

async function doDelete() {
  deleteVisible.value = false
  if (!plan.value) {
    return
  }
  try {
    await request.del('/meal-plans/' + plan.value.id + '?version=' + plan.value.version)
    clearSelection()
    toast('菜单已删除')
    setTimeout(() => {
      uni.switchTab({ url: '/pages/home/index' })
    }, 400)
  } catch (err) {
    handleError(err, '删除失败')
    if (err.code === 40904 || err.code === 40903) {
      await loadPlan()
    }
  }
}

function removeItem(recipeId) {
  if (!isDraft.value) {
    return
  }
  items.value = items.value.filter((item) => item.recipeId !== recipeId)
}

function addMore() {
  uni.switchTab({ url: '/pages/recipes/index' })
}

function goRecipe(recipeId) {
  uni.navigateTo({ url: '/pages/recipe-detail/index?id=' + recipeId })
}

function openDatePicker() {
  if (isDraft.value) {
    datePickerVisible.value = true
  }
}

function onDateConfirm(event) {
  if (event && event.value) {
    planDate.value = event.value
  }
  datePickerVisible.value = false
}

function goSpace() {
  uni.switchTab({ url: '/pages/space/index' })
}

function goHistory() {
  uni.navigateTo({ url: '/pages/history/index' })
}

onLoad((options) => {
  init(options || {})
})

onShow(() => {
  if (planId.value) {
    syncRefreshPlan().catch(() => {})
  }
  startSync(syncRefreshPlan, 'plan')
})
onHide(() => stopSync('plan'))
onUnload(() => stopSync('plan'))
</script>

<style scoped>
.plan-status {
  font-size: 21rpx;
  color: rgba(241, 235, 220, 0.66);
}

.servings-control {
  display: flex;
  align-items: center;
  gap: 16rpx;
}

.servings-btn {
  width: 52rpx;
  height: 52rpx;
  line-height: 48rpx;
  text-align: center;
  border-radius: 50%;
  border: 1rpx solid #d9d2c4;
  color: #4f554d;
  font-size: 30rpx;
  background: #fffdf9;
}

.servings-btn-hover {
  background: #eef2ea;
}

.servings-value {
  min-width: 32rpx;
  text-align: center;
  font-size: 28rpx;
  font-weight: 700;
  color: #29312b;
}

.option-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20rpx;
  padding-top: 22rpx;
  padding-bottom: 22rpx;
}

.option-copy {
  flex: 1;
  min-width: 0;
}

.option-copy .section-title {
  margin-bottom: 6rpx;
}

.head-card {
  background: #fffdf9;
}

.form-row {
  margin-top: 26rpx;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 24rpx;
  border-top: 1rpx solid #f0e9db;
}

.form-label {
  font-size: 27rpx;
  color: #6f6f66;
}

.form-value {
  display: flex;
  align-items: center;
  gap: 10rpx;
  font-size: 28rpx;
  color: #2f332f;
  font-weight: 500;
}

.form-arrow {
  color: #b3b3a8;
  font-size: 34rpx;
}

.form-value-text {
  font-size: 27rpx;
  color: #5f7d64;
}

.dish-head {
  margin-bottom: 8rpx;
}

.dish-head .section-title {
  margin-bottom: 0;
}

.add-more {
  color: #6f8f74;
  font-size: 25rpx;
  padding: 6rpx 10rpx;
}

.empty-action {
  color: #6f8f74;
  font-size: 26rpx;
  margin-top: 16rpx;
}

.dish-row {
  display: flex;
  align-items: center;
  gap: 20rpx;
  padding: 20rpx 0;
  border-bottom: 1rpx solid #f2ecdf;
}

.dish-row:last-child {
  border-bottom: none;
}

.dish-thumb {
  width: 112rpx;
  height: 84rpx;
  border-radius: 16rpx;
  background: #efe8db;
  flex-shrink: 0;
  overflow: hidden;
}

.dish-info {
  flex: 1;
  min-width: 0;
}

.dish-name {
  font-size: 29rpx;
  font-weight: 600;
  color: #33382f;
}

.dish-meta {
  margin-top: 6rpx;
  font-size: 22rpx;
  color: #9a9a8f;
}

.dish-remove {
  padding: 8rpx 16rpx;
  font-size: 23rpx;
  color: #b06a5c;
  border: 1rpx solid #e8d6d1;
  border-radius: 999rpx;
}

.action-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.action-label {
  font-size: 28rpx;
  color: #3f443e;
}

.delete-line {
  margin-top: 26rpx;
  padding-top: 24rpx;
  border-top: 1rpx solid #f2ecdf;
  text-align: center;
  font-size: 25rpx;
  color: #b06a5c;
}

.remark-readonly {
  font-size: 27rpx;
  color: #5c615a;
  line-height: 1.7;
  min-height: 60rpx;
  white-space: pre-wrap;
}

.bar-btn {
  flex: 1;
  min-width: 0;
}

.bar-btn .bottom-action {
  width: 100%;
}
</style>
