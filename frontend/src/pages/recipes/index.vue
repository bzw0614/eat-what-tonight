<template>
  <view class="page recipes-page">
    <view class="recipes-hero">
      <text class="recipes-kicker">YOUR RECIPES</text>
      <view class="recipes-title">挑几道想吃的</view>
      <view class="recipes-desc">从你们自己的菜谱里选，今晚不纠结。</view>
    </view>

    <view class="filter-panel">
      <view class="search-wrap">
        <t-search
          :value="keyword"
          placeholder="搜索菜名，如 番茄炒蛋"
          @change="onKeywordChange"
          @submit="onSearch"
          @clear="onClear"
        />
      </view>

      <scroll-view class="cat-scroll" scroll-x :show-scrollbar="false">
        <view class="cat-row">
          <view
            v-for="cat in categoryChips"
            :key="cat.value"
            class="cat-chip"
            :class="{ active: activeCategory === cat.value }"
            :data-category="cat.value"
            @tap="onCategoryTap"
          >
            {{ cat.label }}
          </view>
          <view class="cat-manage" @tap="goCategories">+</view>
        </view>
      </scroll-view>
    </view>

    <scroll-view
      class="recipe-scroll"
      scroll-y
      :scroll-top="scrollTop"
      :show-scrollbar="false"
      lower-threshold="120"
      @scrolltolower="loadMore"
    >
      <view class="recipe-scroll-inner">
        <EmptyState
          v-if="!state.spaceId && !loading"
          title="先加入一个空间"
          description="菜谱会按你们的小家展示，去「我们」创建或加入吧"
          action-text="去创建 / 加入"
          @action="goSpace"
        />

        <template v-else>
          <view class="list-head">
            <text class="list-count">共 {{ total }} 道菜谱</text>
            <view class="add-recipe" hover-class="add-recipe--pressed" @tap="goCreate">
              + 添加菜品
            </view>
          </view>

          <view v-if="loading && !list.length" class="empty-tip">正在加载菜谱…</view>

          <view v-else-if="!list.length" class="empty-box">
            <EmptyState
              :title="keyword || activeCategory ? '没有找到符合条件的菜谱' : '还没有菜品'"
              :description="keyword || activeCategory
                ? '换个关键词或分类试试'
                : '录入你们爱吃的拿手菜，下次点菜不纠结'"
              :action-text="keyword || activeCategory ? '清空筛选' : '添加第一道菜'"
              @action="onEmptyAction"
            />
          </view>

          <view v-else class="recipe-grid">
            <view v-for="item in list" :key="item.id" class="grid-item">
              <RecipeCard
                :recipe="item"
                :selected="selectedIds.includes(item.id)"
                @open="goRecipe"
                @add="onAdd"
              />
            </view>
          </view>

          <view v-if="list.length && hasMore" class="load-more" @tap="loadMore">
            {{ loading ? '加载中…' : '加载更多' }}
          </view>

          <view class="recipes-note">
            <text class="recipes-note-kicker">A SMALL REMINDER</text>
            <text class="recipes-note-text">不着急，今晚总会有一道想吃的。</text>
          </view>
        </template>
      </view>
    </scroll-view>

    <view v-if="selectedCount" class="selection-bar">
      <view class="sel-info">
        <text class="sel-count">{{ selectedCount }}</text>
        <text class="sel-label">道菜已选</text>
      </view>
      <text class="sel-clear" @tap="clearAll">清空</text>
      <view class="sel-cta" hover-class="sel-cta--pressed" @tap="goPlan">
        就吃这些 <text class="sel-arrow">→</text>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, nextTick, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import request from '../../utils/request'
import { useUserStore } from '../../store/user'
import {
  getSelection,
  toggleSelection,
  clearSelection
} from '../../utils/selection'
import { handleError, toast } from '../../utils/feedback'
import RecipeCard from '../../components/dish-card/dish-card.vue'
import EmptyState from '../../components/empty-state/empty-state.vue'

const store = useUserStore()
const state = store.state

const categories = ref([])
const categoryChips = computed(() => [
  { label: '全部', value: '' },
  ...categories.value.map((item) => ({ label: item.name, value: item.name }))
])
const activeCategory = ref('')
const keyword = ref('')
const list = ref([])
const total = ref(0)
const pageNo = ref(1)
const loading = ref(false)
const selectedIds = ref([])
const scrollTop = ref(0)

const selectedCount = computed(() => selectedIds.value.length)
const hasMore = computed(() => list.value.length < total.value)

function eventValue(event, fallback = '') {
  if (event == null) {
    return fallback
  }
  if (typeof event === 'string' || typeof event === 'number') {
    return event
  }
  if (event.value !== undefined) {
    return event.value
  }
  if (event.detail && event.detail.value !== undefined) {
    return event.detail.value
  }
  return fallback
}

function buildParams() {
  const params = { page: pageNo.value, size: 10 }
  if (activeCategory.value) {
    params.category = activeCategory.value
  }
  if (keyword.value.trim()) {
    params.keyword = keyword.value.trim()
  }
  return params
}

async function fetchPage(reset) {
  if (loading.value) {
    return
  }
  loading.value = true
  try {
    await store.bootstrap()
    if (!state.spaceId) {
      list.value = []
      total.value = 0
      return
    }
    pageNo.value = reset ? 1 : pageNo.value
    const data = await request.get('/recipes', buildParams())
    list.value = reset ? data.records : list.value.concat(data.records)
    total.value = data.total
  } catch (err) {
    handleError(err, '加载菜谱失败')
  } finally {
    loading.value = false
  }
}

function selectCategory(value) {
  const next = value == null ? '' : value
  if (activeCategory.value === next) {
    return
  }
  activeCategory.value = next
  resetListScroll()
  fetchPage(true)
}

function resetListScroll() {
  scrollTop.value = 1
  nextTick(() => {
    scrollTop.value = 0
  })
}

function onCategoryTap(event) {
  const dataset = event.currentTarget && event.currentTarget.dataset
  selectCategory(dataset ? dataset.category : '')
}

async function loadCategories() {
  categories.value = await request.get('/recipe-categories')
  if (activeCategory.value && !categories.value.some((item) => item.name === activeCategory.value)) {
    activeCategory.value = ''
  }
}

function goCategories() {
  uni.navigateTo({ url: '/pages/category/index' })
}

function goCreate() {
  if (!state.spaceId) {
    toast('先加入一个空间')
    return
  }
  uni.navigateTo({ url: '/pages/recipe-edit/index' })
}

function onEmptyAction() {
  if (keyword.value || activeCategory.value) {
    clearFilters()
    return
  }
  goCreate()
}

function clearFilters() {
  keyword.value = ''
  activeCategory.value = ''
  resetListScroll()
  fetchPage(true)
}

function onKeywordChange(event) {
  keyword.value = eventValue(event)
}

function onSearch(event) {
  keyword.value = eventValue(event, keyword.value)
  resetListScroll()
  fetchPage(true)
}

function onClear() {
  keyword.value = ''
  resetListScroll()
  fetchPage(true)
}

function loadMore() {
  if (!hasMore.value || loading.value) {
    return
  }
  pageNo.value += 1
  fetchPage(false)
}

function onAdd(recipe) {
  const selected = toggleSelection(recipe)
  selectedIds.value = selected.map((item) => item.id)
  toast(selected.some((item) => item.id === recipe.id) ? '已加入菜单' : '已移出菜单')
}

function clearAll() {
  clearSelection()
  selectedIds.value = []
  toast('已清空已选菜品')
}

function goPlan() {
  if (!selectedCount.value) {
    toast('先选几道菜吧')
    return
  }
  const ids = getSelection().map((item) => item.id)
  uni.navigateTo({ url: '/pages/plan/index?recipeIds=' + ids.join(',') })
}

function goRecipe(recipe) {
  const recipeId = recipe && recipe.id
  if (!recipeId) {
    console.error('[recipes] 菜品缺少 id', recipe)
    toast('菜品信息异常，请刷新后重试')
    return
  }
  uni.navigateTo({ url: '/pages/recipe-detail/index?id=' + recipeId })
}

function goSpace() {
  uni.switchTab({ url: '/pages/space/index' })
}

onShow(async () => {
  selectedIds.value = getSelection().map((item) => item.id)
  try {
    await store.bootstrap()
  } catch (err) {
    handleError(err)
    return
  }
  if (!state.spaceId) {
    list.value = []
    total.value = 0
    return
  }
  // 新增/编辑/停用菜谱后返回本页时强制刷新一次
  if (uni.getStorageSync('eatwhat_recipes_dirty')) {
    uni.removeStorageSync('eatwhat_recipes_dirty')
  }
  try {
    await loadCategories()
  } catch (err) {
    handleError(err, '加载分类失败')
  }
  // 每次回到页面都重新拉取，保证数据库直改或对方新增后能及时看到
  resetListScroll()
  fetchPage(true)
})
</script>

<style scoped>
.recipes-page {
  height: calc(100vh - var(--window-top, 0px) - var(--window-bottom, 0px));
  padding: 16rpx 26rpx 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  box-sizing: border-box;
}

.recipes-hero,
.filter-panel {
  flex-shrink: 0;
}

.recipes-hero {
  margin: 0 0 14rpx;
  padding: 22rpx 24rpx 24rpx;
  border-radius: 26rpx;
  color: #f8f4e9;
  background:
    radial-gradient(circle at 92% 8%, rgba(190, 215, 176, 0.24), rgba(190, 215, 176, 0) 42%),
    linear-gradient(145deg, #1e3528 0%, #2b4935 62%, #385b42 100%);
  box-shadow: 0 12rpx 28rpx rgba(30, 52, 39, 0.16);
}

.recipes-kicker {
  display: block;
  color: rgba(241, 235, 220, 0.5);
  font-size: 16rpx;
  letter-spacing: 3rpx;
}

.recipes-title {
  margin-top: 6rpx;
  color: #fbf7ec;
  font-size: 38rpx;
  font-weight: 700;
  line-height: 1.25;
  letter-spacing: -1rpx;
}

.recipes-desc {
  margin-top: 5rpx;
  color: rgba(241, 235, 220, 0.66);
  font-size: 22rpx;
}

.filter-panel {
  position: relative;
  z-index: 2;
  margin-top: 0;
  margin-bottom: 12rpx;
  padding: 14rpx 14rpx 8rpx;
  border: 1rpx solid #ebe3d5;
  border-radius: 22rpx;
  background: #fffdf9;
  box-shadow: 0 8rpx 22rpx rgba(74, 65, 50, 0.04);
}

.search-wrap {
  width: 100%;
}

.cat-scroll {
  width: 100%;
  white-space: nowrap;
  margin-top: 10rpx;
}

.cat-row {
  display: inline-flex;
  align-items: center;
  gap: 10rpx;
  padding: 1rpx 1rpx 2rpx;
}

.cat-chip {
  flex-shrink: 0;
  padding: 9rpx 19rpx;
  border-radius: 999rpx;
  background: #f8f5ee;
  color: #6f6f66;
  font-size: 22rpx;
  border: 1rpx solid #eee7da;
}

.cat-chip.active {
  background: #294634;
  border-color: #294634;
  color: #fffdf9;
}

.cat-manage {
  flex-shrink: 0;
  padding: 9rpx 17rpx;
  border-radius: 999rpx;
  border: 1rpx dashed #b9c9ba;
  color: #5e7462;
  font-size: 21rpx;
}

.recipe-scroll {
  flex: 1;
  min-height: 0;
  height: 0;
  width: 100%;
}

.recipe-scroll-inner {
  width: 100%;
  max-width: 100%;
  box-sizing: border-box;
  overflow-x: hidden;
  padding-bottom: 300rpx;
}

.list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
  width: 100%;
  max-width: 100%;
  box-sizing: border-box;
  margin: 4rpx 2rpx 16rpx;
}

.list-count {
  color: #8d897d;
  font-size: 23rpx;
}

.add-recipe {
  flex: 0 0 auto;
  padding: 10rpx 20rpx;
  border-radius: 999rpx;
  background: #c98a5d;
  color: #fffdf9;
  font-size: 23rpx;
  font-weight: 600;
  white-space: nowrap;
  box-shadow: 0 7rpx 16rpx rgba(201, 138, 93, 0.2);
}

.add-recipe--pressed {
  opacity: 0.8;
}

.empty-tip {
  padding: 80rpx 20rpx;
  color: #9a9a8f;
  font-size: 24rpx;
  text-align: center;
}

.empty-box {
  margin-top: 4rpx;
}

.load-more {
  padding: 26rpx 0;
  color: #8b8b80;
  font-size: 24rpx;
  text-align: center;
}

.recipes-note {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6rpx;
  margin: 42rpx 0 8rpx;
  text-align: center;
}

.recipes-note-kicker {
  color: #aaa294;
  font-size: 15rpx;
  letter-spacing: 4rpx;
}

.recipes-note-text {
  color: #677666;
  font-family: Georgia, 'Times New Roman', 'Songti SC', serif;
  font-size: 25rpx;
}

.selection-bar {
  position: fixed;
  left: 20rpx;
  right: 20rpx;
  bottom: calc(var(--window-bottom, 0px) + 14rpx);
  z-index: 20;
  display: flex;
  align-items: center;
  gap: 14rpx;
  padding: 13rpx 16rpx;
  border-radius: 28rpx;
  background: #1e3528;
  box-shadow: 0 14rpx 30rpx rgba(30, 52, 39, 0.24);
}

.sel-info {
  display: flex;
  align-items: baseline;
  gap: 5rpx;
  flex: 1;
}

.sel-count {
  color: #fbf7ec;
  font-size: 34rpx;
  font-weight: 700;
  line-height: 1;
}

.sel-label {
  color: rgba(241, 235, 220, 0.62);
  font-size: 20rpx;
}

.sel-clear {
  padding: 8rpx 2rpx;
  color: rgba(241, 235, 220, 0.54);
  font-size: 20rpx;
}

.sel-cta {
  display: flex;
  align-items: center;
  gap: 6rpx;
  padding: 11rpx 18rpx;
  border-radius: 999rpx;
  background: #d49a6a;
  color: #2c3b2e;
  font-size: 22rpx;
  font-weight: 700;
  line-height: 1.2;
}

.sel-cta--pressed {
  opacity: 0.8;
}

.sel-arrow {
  font-size: 22rpx;
  font-weight: 400;
}
</style>
