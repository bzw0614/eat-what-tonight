<template>
  <view class="page fridge-page">
    <view class="fridge-hero">
      <view class="hero-glow glow-a"></view>
      <view class="hero-glow glow-b"></view>
      <view class="hero-grain"></view>
      <view class="hero-door-line"></view>
      <view class="hero-handle"></view>

      <view class="hero-top">
        <text class="hero-kicker">MY FRIDGE · FRESH STOCK</text>
        <view class="hero-actions">
          <view class="hero-add" hover-class="hero-add-hover" @tap="openAdd">+ 存入食材</view>
        </view>
      </view>

      <view class="hero-main">
        <text class="hero-number">{{ overview.total }}</text>
        <text class="hero-unit">种食材</text>
      </view>
      <view class="hero-caption">{{ heroCaption }}</view>

      <view class="hero-stats">
        <view class="stat-pill">
          <text class="stat-number">{{ overview.expiringCount }}</text>
          <text class="stat-label">临期</text>
        </view>
        <view class="stat-pill">
          <text class="stat-number" :class="{ danger: overview.expiredCount }">{{ overview.expiredCount }}</text>
          <text class="stat-label">已过期</text>
        </view>
        <view class="stat-pill">
          <text class="stat-number">{{ overview.suggestions.length }}</text>
          <text class="stat-label">可做菜</text>
        </view>
      </view>
    </view>

    <view v-if="loading" class="loading-panel">
      <view class="loading-dot"></view>
      <text>正在打开冰箱…</text>
    </view>

    <template v-else>
      <view v-if="!overview.total" class="empty-fridge">
        <view class="empty-art">
          <view class="empty-door">
            <view class="empty-shelf"></view>
            <view class="empty-handle top"></view>
            <view class="empty-handle bottom"></view>
          </view>
          <view class="empty-shadow"></view>
        </view>
        <view class="empty-title">冰箱空空的</view>
        <view class="empty-copy">把刚买的食材放进来，晚餐就有灵感了</view>
        <view class="empty-actions">
          <view class="empty-action" hover-class="empty-action-hover" @tap="openAdd">
            存入第一种食材
          </view>
        </view>
      </view>

      <template v-else>
        <view class="fridge-interior">
          <view class="interior-head">
            <view class="interior-title-wrap">
              <text class="interior-kicker">FRIDGE INTERIOR</text>
              <view class="interior-title-row">
                <text class="interior-title">冰箱内部</text>
                <text class="interior-count">{{ overview.total }} 件</text>
              </view>
            </view>
          </view>

          <view v-if="urgentItems.length" class="priority-strip" @tap="openEdit(urgentItems[0])">
            <text class="priority-label">优先</text>
            <text class="priority-text">先吃 {{ urgentText }}</text>
            <text class="priority-arrow">›</text>
          </view>

          <view class="interior-zones">
            <view
              v-for="zone in zoneGroups"
              :key="zone.value"
              class="zone-block"
              :class="'zone-' + zone.value"
            >
              <view class="zone-head">
                <view class="zone-title-wrap">
                  <text class="zone-kicker">{{ zone.kicker }}</text>
                  <view class="zone-title-row">
                    <text class="zone-title">{{ zone.label }}室</text>
                    <text class="zone-count">{{ zone.items.length }}</text>
                  </view>
                </view>
                <view class="zone-temp">
                  <view class="temp-dot"></view>
                  <text>{{ zone.temperature }}</text>
                </view>
              </view>

              <view v-if="!zone.groups.length" class="zone-empty">
                <text>{{ zone.label }}室还是空的</text>
                <text class="zone-empty-sub">存入食材时选择{{ zone.label }}即可</text>
              </view>

              <view v-for="group in zone.groups" :key="group.category" class="shelf">
                <view class="shelf-head">
                  <view class="shelf-name-wrap">
                    <text class="shelf-index">{{ group.index }}</text>
                    <text class="shelf-name">{{ group.label }}</text>
                    <text class="shelf-count">{{ group.items.length }}</text>
                  </view>
                  <text class="shelf-meta" :class="{ warn: group.urgentCount }">{{ group.meta }}</text>
                </view>

                <view class="shelf-grid">
                  <view
                    v-for="item in group.items"
                    :key="item.id"
                    class="shelf-item"
                    :class="'item-' + item.status"
                    hover-class="shelf-item-hover"
                    @tap="openEdit(item)"
                  >
                    <view class="shelf-item-top">
                      <text class="shelf-item-name">{{ item.name }}</text>
                      <view class="shelf-item-dot" :class="'dot-' + item.status"></view>
                    </view>
                    <view class="shelf-item-qty">
                      <text class="shelf-qty-num">{{ formatQuantity(item.quantity) }}</text>
                      <text class="shelf-qty-unit">{{ item.unit }}</text>
                    </view>
                    <view class="shelf-item-foot">
                      <text class="shelf-expiry" :class="'expiry-' + item.status">{{ expiryShort(item) }}</text>
                      <text class="shelf-adjust">调整 ›</text>
                    </view>
                  </view>
                </view>
                <view class="shelf-rail"></view>
              </view>
            </view>
          </view>
        </view>

        <view v-if="overview.suggestions.length" class="section">
          <view class="section-head">
            <view class="section-title-wrap">
              <text class="section-kicker">COOK NOW</text>
              <text class="section-title">用现有食材能做</text>
            </view>
            <text class="section-meta">按匹配度排序</text>
          </view>
          <scroll-view class="suggest-scroll" scroll-x :show-scrollbar="false">
            <view class="suggest-track">
              <view
                v-for="item in overview.suggestions"
                :key="item.recipeId"
                class="suggest-card"
                hover-class="suggest-hover"
                @tap="goRecipe(item)"
              >
                <view class="suggest-top">
                  <view class="suggest-cover">
                    <DishCover :src="item.imageUrl" :name="item.name" size="34rpx" />
                  </view>
                  <view class="suggest-head">
                    <text class="suggest-name">{{ item.name }}</text>
                    <text class="suggest-meta">{{ item.matched }}/{{ item.total }} 种 · {{ item.cookMinutes }} 分钟</text>
                  </view>
                  <text class="coverage">{{ item.coverage }}%</text>
                </view>
                <view v-if="item.missingIngredients.length" class="suggest-missing">
                  还差 {{ missingText(item) }}
                </view>
                <view v-else class="suggest-ready">食材刚好齐全</view>
              </view>
            </view>
          </scroll-view>
        </view>
      </template>
    </template>

    <view class="page-note fridge-note">
      <view class="page-note-rule"></view>
      <text class="page-note-kicker">FRESH &amp; SLOW</text>
      <text class="page-note-text">把新鲜留住，把日子过好。</text>
    </view>

    <view v-if="sheetVisible" class="sheet-mask" @tap="closeSheet">
      <view class="sheet" @tap.stop>
        <view class="sheet-handle"></view>
        <view class="sheet-head">
          <view>
            <text class="sheet-kicker">{{ editingId ? 'ADJUST' : 'NEW ITEM' }}</text>
            <view class="sheet-title">{{ editingId ? '调整食材' : '存入食材' }}</view>
          </view>
          <view class="sheet-close" hover-class="sheet-close-hover" @tap="closeSheet">×</view>
        </view>

        <template v-if="editingId">
          <view class="edit-identity">
            <view class="edit-identity-main">
              <text class="edit-eyebrow">CURRENT STOCK</text>
              <view class="edit-name">{{ form.name }}</view>
            </view>
            <picker
              class="edit-category-picker"
              mode="selector"
              :range="categoryLabels"
              :value="categoryIndex"
              @change="onCategoryChange"
            >
              <view class="edit-category-pill">{{ categoryLabel }} <text>›</text></view>
            </picker>
          </view>

          <view class="edit-stock-card">
            <view class="edit-stock-card-top">
              <text class="edit-stock-label">当前库存</text>
              <text class="edit-stock-status" :class="'status-' + (editingItem ? editingItem.status : 'UNKNOWN')">
                {{ editStatusText }}
              </text>
            </view>
            <view class="edit-stock-value">
              <text class="edit-stock-number">{{ formatQuantity(editBaseQuantity) }}</text>
              <text class="edit-stock-unit">{{ form.unit }}</text>
            </view>
            <view class="edit-stock-foot">
              <text>保存后将以新的数量为准</text>
              <text class="edit-stock-mark">FRESH STOCK</text>
            </view>
          </view>

          <view class="edit-zone-card">
            <view class="edit-zone-copy">
              <text class="edit-zone-label">存放区</text>
              <text class="edit-zone-desc">移动食材到冷藏或冷冻</text>
            </view>
            <view class="zone-switch">
              <view
                v-for="zone in zones"
                :key="zone.value"
                class="zone-chip"
                :class="{ active: form.zone === zone.value }"
                @tap="setZone(zone.value)"
              >
                {{ zone.label }}
              </view>
            </view>
          </view>

          <view class="adjust-card">
            <view class="adjust-head">
              <text class="adjust-title">调整数量</text>
              <text class="adjust-caption">输入本次变化量</text>
            </view>

            <view class="edit-mode-switch">
              <view
                class="edit-mode-btn"
                :class="{ active: editMode === 'increase' }"
                @tap="setEditMode('increase')"
              >
                <text class="edit-mode-sign">+</text>
                <text class="edit-mode-text">增加</text>
              </view>
              <view
                class="edit-mode-btn decrease"
                :class="{ active: editMode === 'decrease' }"
                @tap="setEditMode('decrease')"
              >
                <text class="edit-mode-sign">−</text>
                <text class="edit-mode-text">减少</text>
              </view>
            </view>

            <view class="edit-delta-box">
              <input
                v-model="editDelta"
                class="edit-delta-input"
                type="digit"
                placeholder="0"
              />
              <text class="edit-delta-unit">{{ form.unit }}</text>
            </view>

            <view class="edit-preview" :class="{ invalid: editPreviewQuantity <= 0 }">
              <text class="edit-preview-label">调整后</text>
              <view class="edit-preview-value">
                <text>{{ formatQuantity(editPreviewQuantity) }}</text>
                <text class="edit-preview-unit">{{ form.unit }}</text>
              </view>
            </view>
          </view>

          <view class="edit-expiry-card">
            <view class="edit-expiry-copy">
              <text class="edit-expiry-label">保质期</text>
              <text class="edit-expiry-value">{{ form.expiryDate || '未设置' }}</text>
            </view>
            <view class="edit-expiry-actions">
              <picker mode="date" :value="form.expiryDate || today" :start="today" @change="onExpiryChange">
                <view class="edit-expiry-chip">调整 ›</view>
              </picker>
              <text v-if="form.expiryDate" class="edit-expiry-clear" @tap="clearExpiry">清除</text>
            </view>
          </view>

          <view class="edit-hint">只更新冰箱库存，不影响菜谱里的配方用量。</view>
        </template>

        <template v-else>
          <view class="sheet-field">
            <text class="sheet-label">食材</text>
            <input
              :value="form.name"
              class="sheet-input"
              maxlength="16"
              placeholder="例如 西兰花"
              @input="onNameInput"
              @blur="onNameInput"
              @confirm="onNameInput"
            />
          </view>
          <view v-if="existingIngredient" class="sheet-used">
            食材库里已经有，会直接使用现有食材
          </view>

          <view class="sheet-field">
            <text class="sheet-label">分类</text>
            <picker
              class="sheet-picker"
              mode="selector"
              :range="categoryLabels"
              :value="categoryIndex"
              @change="onCategoryChange"
            >
              <view class="sheet-value">{{ categoryLabel }}</view>
            </picker>
          </view>

          <view class="sheet-field">
            <text class="sheet-label">存放区</text>
            <view class="zone-switch">
              <view
                v-for="zone in zones"
                :key="zone.value"
                class="zone-chip"
                :class="{ active: form.zone === zone.value }"
                @tap="setZone(zone.value)"
              >
                {{ zone.label }}
              </view>
            </view>
          </view>

          <view class="sheet-field">
            <text class="sheet-label">单位</text>
            <picker
              class="sheet-picker"
              mode="selector"
              :range="units"
              :value="unitIndex"
              @change="onUnitChange"
            >
              <view class="sheet-value">{{ form.unit }}</view>
            </picker>
          </view>

          <view class="sheet-field">
            <text class="sheet-label">数量</text>
            <view class="quantity-wrap">
              <input
                :value="form.quantity"
                class="sheet-input"
                type="digit"
                placeholder="例如 500"
                @input="onQuantityInput"
                @blur="onQuantityInput"
                @confirm="onQuantityInput"
              />
              <text class="unit-text">{{ form.unit }}</text>
            </view>
          </view>

          <view class="sheet-field">
            <text class="sheet-label">保质期</text>
            <view class="expiry-wrap">
              <picker mode="date" :value="form.expiryDate || today" :start="today" @change="onExpiryChange">
                <view class="sheet-value">{{ form.expiryDate || '不设置' }}</view>
              </picker>
              <view v-if="form.expiryDate" class="clear-expiry" @tap="clearExpiry">清除</view>
            </view>
          </view>
        </template>

        <view class="sheet-actions">
          <view v-if="editingId" class="sheet-delete" hover-class="sheet-delete-hover" @tap="removeEditing">
            取出
          </view>
          <view class="sheet-save" hover-class="sheet-save-hover" @tap="save">
            {{ editingId ? '保存调整' : '保存' }}
          </view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { onPullDownRefresh, onShow, onHide } from '@dcloudio/uni-app'
import { startSync, stopSync } from '../../utils/sync'
import request from '../../utils/request'
import { useUserStore } from '../../store/user'
import { FRIDGE_ZONES, INGREDIENT_CATEGORIES, INGREDIENT_CATEGORY_TEXT, INGREDIENT_UNITS } from '../../utils/constants'
import { confirm, handleError, toast } from '../../utils/feedback'
import DishCover from '../../components/dish-cover/dish-cover.vue'

const store = useUserStore()
const state = store.state

const loading = ref(true)
const overview = ref({
  items: [],
  total: 0,
  expiringCount: 0,
  expiredCount: 0,
  suggestions: []
})
const ingredients = ref([])
const sheetVisible = ref(false)
const editingId = ref(null)
const editBaseQuantity = ref(0)
const editMode = ref('increase')
const editDelta = ref('')

const form = reactive({
  name: '',
  category: 'VEGETABLE',
  unit: '克',
  zone: 'REFRIGERATED',
  quantity: '',
  expiryDate: ''
})

const today = (() => {
  const now = new Date()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${now.getFullYear()}-${month}-${day}`
})()
const categoryLabels = INGREDIENT_CATEGORIES.map((item) => item.label)
const units = INGREDIENT_UNITS
const zones = FRIDGE_ZONES
const categoryIndex = computed(() =>
  Math.max(0, INGREDIENT_CATEGORIES.findIndex((item) => item.value === form.category))
)
const unitIndex = computed(() => Math.max(0, units.indexOf(form.unit)))
const editingItem = computed(() => {
  if (!editingId.value) {
    return null
  }
  return overview.value.items.find((item) => item.id === editingId.value) || null
})
const editStatusText = computed(() => {
  const item = editingItem.value
  if (!item) {
    return ''
  }
  if (item.status === 'EXPIRED') {
    return '已过期'
  }
  if (item.status === 'EXPIRING') {
    return item.daysLeft === 0 ? '今天到期' : item.daysLeft + ' 天后到期'
  }
  if (item.status === 'UNKNOWN') {
    return '未设期限'
  }
  return '状态良好'
})
const editPreviewQuantity = computed(() => {
  const base = Number(editBaseQuantity.value)
  const delta = Number(editDelta.value)
  if (!Number.isFinite(delta) || delta <= 0) {
    return base
  }
  const next = editMode.value === 'increase' ? base + delta : base - delta
  return Math.round(next * 100) / 100
})
const categoryLabel = computed(() => INGREDIENT_CATEGORY_TEXT[form.category] || '其他')
const existingIngredient = computed(() => {
  const name = form.name.trim()
  if (!name) {
    return null
  }
  return ingredients.value.find((item) => item.name === name) || null
})
const urgentItems = computed(() =>
  overview.value.items
    .filter((item) => item.status === 'EXPIRING' || item.status === 'EXPIRED')
    .slice()
    .sort((a, b) => {
      const left = a.daysLeft == null ? 999 : a.daysLeft
      const right = b.daysLeft == null ? 999 : b.daysLeft
      return left - right
    })
)
const urgentText = computed(() => {
  const names = urgentItems.value.map((item) => item.name)
  if (names.length <= 2) {
    return names.join('、')
  }
  return names.slice(0, 2).join('、') + ' 等 ' + names.length + ' 种'
})
function buildCategoryGroups(items) {
  const rank = { EXPIRED: 0, EXPIRING: 1, UNKNOWN: 2, FRESH: 3 }
  return INGREDIENT_CATEGORIES.map((category) => {
    const categoryItems = items
      .filter((item) => item.category === category.value)
      .slice()
      .sort((a, b) => {
        const statusDiff = (rank[a.status] == null ? 4 : rank[a.status])
          - (rank[b.status] == null ? 4 : rank[b.status])
        if (statusDiff !== 0) {
          return statusDiff
        }
        const left = a.daysLeft == null ? 999 : a.daysLeft
        const right = b.daysLeft == null ? 999 : b.daysLeft
        if (left !== right) {
          return left - right
        }
        return String(a.name).localeCompare(String(b.name), 'zh-Hans-CN')
      })
    const urgentCount = categoryItems.filter(
      (item) => item.status === 'EXPIRING' || item.status === 'EXPIRED'
    ).length
    return {
      category: category.value,
      label: category.label,
      items: categoryItems,
      urgentCount,
      meta: urgentCount ? urgentCount + ' 种临期' : '状态良好'
    }
  }).filter((group) => group.items.length)
    .map((group, index) => ({ ...group, index: String(index + 1).padStart(2, '0') }))
}

const zoneGroups = computed(() => FRIDGE_ZONES.map((zone) => {
  const items = overview.value.items.filter((item) => (item.zone || 'REFRIGERATED') === zone.value)
  return {
    ...zone,
    items,
    groups: buildCategoryGroups(items)
  }
}))
const heroCaption = computed(() => {
  if (!overview.value.total) {
    return '把新鲜的食材放进来，晚餐就有灵感了'
  }
  if (overview.value.expiredCount) {
    return `有 ${overview.value.expiredCount} 种已经过期，先清理一下`
  }
  if (overview.value.expiringCount) {
    return `有 ${overview.value.expiringCount} 种快到期了，优先安排`
  }
  return '库存状态很好，慢慢挑今晚吃什么'
})

function categoryText(value) {
  return INGREDIENT_CATEGORY_TEXT[value] || '其他'
}

function formatQuantity(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return '0'
  }
  return Number.isInteger(number) ? String(number) : String(number)
}

function expiryShort(item) {
  if (item.status === 'UNKNOWN') {
    return '未设期限'
  }
  if (item.status === 'EXPIRED') {
    return '已过期'
  }
  if (item.daysLeft === 0) {
    return '今天到期'
  }
  return `${item.daysLeft} 天`
}

function missingText(item) {
  const names = item.missingIngredients || []
  if (names.length <= 2) {
    return names.join('、')
  }
  return names.slice(0, 2).join('、') + ' 等'
}

async function load() {
  try {
    await store.bootstrap()
    if (!state.spaceId) {
      overview.value = { items: [], total: 0, expiringCount: 0, expiredCount: 0, suggestions: [] }
      ingredients.value = []
      return
    }
    const [fridgeData, ingredientData] = await Promise.all([
      request.get('/fridge'),
      request.get('/ingredients')
    ])
    overview.value = fridgeData
    ingredients.value = ingredientData
  } catch (err) {
    handleError(err, '打开冰箱失败')
  } finally {
    loading.value = false
  }
}

async function syncRefresh() {
  // 正在编辑库存时不刷新，避免表单被对方的数据覆盖
  if (sheetVisible.value || !state.spaceId) {
    return
  }
  // 轮询走静默请求：失败交给 sync 统一处理，不弹错误提示
  const [fridgeData, ingredientData] = await Promise.all([
    request.get('/fridge'),
    request.get('/ingredients')
  ])
  overview.value = fridgeData
  ingredients.value = ingredientData
}

function openAdd() {
  editingId.value = null
  editBaseQuantity.value = 0
  editMode.value = 'increase'
  editDelta.value = ''
  form.name = ''
  form.category = 'VEGETABLE'
  form.unit = '克'
  form.zone = 'REFRIGERATED'
  form.quantity = ''
  form.expiryDate = ''
  sheetVisible.value = true
}

function openEdit(item) {
  editingId.value = item.id
  editBaseQuantity.value = Number(item.quantity) || 0
  editMode.value = 'increase'
  editDelta.value = ''
  form.name = item.name
  form.category = item.category
  form.unit = item.unit
  form.zone = item.zone || 'REFRIGERATED'
  form.quantity = String(item.quantity)
  form.expiryDate = item.expiryDate || ''
  sheetVisible.value = true
}

function setZone(zone) {
  form.zone = zone
}

function setEditMode(mode) {
  editMode.value = mode
}

function closeSheet() {
  sheetVisible.value = false
}

function onNameInput(event) {
  form.name = event && event.detail && event.detail.value != null
    ? String(event.detail.value)
    : form.name
  const match = existingIngredient.value
  if (match) {
    form.category = match.category
    form.unit = match.unit
  }
}

function onCategoryChange(event) {
  const item = INGREDIENT_CATEGORIES[Number(event.detail.value)]
  if (item) {
    form.category = item.value
  }
}

function onUnitChange(event) {
  const unit = units[Number(event.detail.value)]
  if (unit) {
    form.unit = unit
  }
}

function onQuantityInput(event) {
  form.quantity = event && event.detail && event.detail.value != null
    ? String(event.detail.value)
    : form.quantity
}

function onExpiryChange(event) {
  form.expiryDate = event.detail.value
}

function clearExpiry() {
  form.expiryDate = ''
}

async function save() {
  const name = form.name.trim()
  if (!editingId.value && !name) {
    toast('请输入食材名称')
    return
  }

  let quantity
  if (editingId.value) {
    const delta = Number(editDelta.value)
    if (!(delta > 0)) {
      toast('请输入本次更新量')
      return
    }
    const base = Number(editBaseQuantity.value)
    quantity = editMode.value === 'increase' ? base + delta : base - delta
    quantity = Math.round(quantity * 100) / 100
    if (!(quantity > 0)) {
      toast('减少后数量必须大于 0，已用完请点取出')
      return
    }
  } else {
    quantity = Number(form.quantity)
    if (!(quantity > 0)) {
      toast('数量必须大于 0')
      return
    }
  }

  try {
    if (editingId.value) {
      await request.put('/fridge/items/' + editingId.value, {
        category: form.category,
        zone: form.zone,
        quantity,
        expiryDate: form.expiryDate || null
      })
      toast('冰箱已更新')
    } else {
      await request.post('/fridge/items', {
        ingredientName: name,
        category: form.category,
        unit: form.unit,
        zone: form.zone,
        pantry: false,
        quantity,
        expiryDate: form.expiryDate || null
      })
      toast('已放进冰箱')
    }
    closeSheet()
    await load()
  } catch (err) {
    handleError(err, '保存冰箱食材失败')
  }
}

async function remove(item) {
  const ok = await confirm('确定把「' + item.name + '」从冰箱取出？')
  if (!ok) {
    return
  }
  try {
    await request.del('/fridge/items/' + item.id)
    await load()
    toast('已从冰箱取出')
  } catch (err) {
    handleError(err, '取出食材失败')
  }
}

function removeEditing() {
  const item = overview.value.items.find((row) => row.id === editingId.value)
  if (!item) {
    return
  }
  closeSheet()
  remove(item)
}

function goRecipe(item) {
  uni.navigateTo({ url: '/pages/recipe-detail/index?id=' + item.recipeId })
}

onShow(() => {
  load()
  startSync(syncRefresh, 'fridge')
})
onHide(() => stopSync('fridge'))

onPullDownRefresh(async () => {
  await load()
  uni.stopPullDownRefresh()
})
</script>

<style scoped>
.fridge-page {
  padding-bottom: 54rpx;
  background: radial-gradient(circle at 84% 0%, rgba(203, 222, 196, 0.24), rgba(203, 222, 196, 0) 34%);
}

.fridge-hero {
  position: relative;
  overflow: hidden;
  margin: 4rpx 0 26rpx;
  padding: 30rpx 30rpx 24rpx;
  border-radius: 34rpx;
  background:
    radial-gradient(circle at 88% 4%, rgba(199, 221, 185, 0.2), rgba(199, 221, 185, 0) 44%),
    linear-gradient(145deg, #172b1f 0%, #254332 54%, #36583f 100%);
  color: #f8f4e9;
  box-shadow:
    inset 0 0 0 1rpx rgba(232, 241, 220, 0.12),
    0 24rpx 48rpx rgba(28, 49, 35, 0.24);
}

.hero-grain {
  position: absolute;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  z-index: 0;
  pointer-events: none;
  opacity: 0.26;
  background-image: radial-gradient(rgba(255, 253, 245, 0.24) 1rpx, transparent 1rpx);
  background-size: 9rpx 9rpx;
}

.hero-door-line {
  position: absolute;
  top: 0;
  bottom: 0;
  right: 104rpx;
  z-index: 0;
  width: 1rpx;
  background: linear-gradient(180deg, rgba(232, 241, 220, 0), rgba(232, 241, 220, 0.22), rgba(232, 241, 220, 0));
}

.hero-handle {
  position: absolute;
  top: 168rpx;
  right: 42rpx;
  z-index: 1;
  width: 7rpx;
  height: 96rpx;
  border-radius: 999rpx;
  background: linear-gradient(180deg, #dce9d3, #9db59e);
  opacity: 0.55;
  box-shadow: 0 0 18rpx rgba(220, 233, 211, 0.24);
}

.hero-glow {
  position: absolute;
  border-radius: 50%;
  pointer-events: none;
}

.glow-a {
  width: 380rpx;
  height: 380rpx;
  top: -180rpx;
  right: -100rpx;
  background: radial-gradient(circle, rgba(174, 205, 161, 0.28), rgba(174, 205, 161, 0));
}

.glow-b {
  width: 280rpx;
  height: 280rpx;
  bottom: -160rpx;
  left: -80rpx;
  background: radial-gradient(circle, rgba(225, 194, 139, 0.18), rgba(225, 194, 139, 0));
}

.hero-top {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
}

.hero-kicker {
  font-size: 18rpx;
  letter-spacing: 5rpx;
  color: rgba(241, 235, 220, 0.48);
}

.hero-actions {
  display: flex;
  align-items: center;
  gap: 10rpx;
  flex-shrink: 0;
}

.hero-add {
  padding: 12rpx 24rpx;
  border-radius: 999rpx;
  background: linear-gradient(135deg, #e5efdd 0%, #c9ddbe 100%);
  color: #29412f;
  font-size: 23rpx;
  font-weight: 600;
  box-shadow:
    inset 0 1rpx 0 rgba(255, 255, 255, 0.65),
    0 8rpx 18rpx rgba(10, 24, 15, 0.18);
}

.hero-add-hover {
  opacity: 0.8;
}

.hero-main {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: baseline;
  gap: 12rpx;
  margin-top: 26rpx;
}

.hero-number {
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 112rpx;
  line-height: 0.95;
  font-weight: 500;
  letter-spacing: -4rpx;
  color: #fbf7ec;
  text-shadow: 0 2rpx 0 rgba(255, 255, 255, 0.08);
}

.hero-unit {
  font-size: 23rpx;
  color: rgba(241, 235, 220, 0.62);
}

.hero-caption {
  position: relative;
  z-index: 1;
  max-width: 560rpx;
  margin-top: 10rpx;
  font-size: 24rpx;
  line-height: 1.6;
  color: rgba(241, 235, 220, 0.74);
}

.hero-stats {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 10rpx;
  margin-top: 24rpx;
}

.stat-pill {
  flex: 1;
  display: flex;
  align-items: baseline;
  justify-content: center;
  gap: 6rpx;
  padding: 12rpx 8rpx;
  border-radius: 14rpx;
  background: rgba(255, 253, 249, 0.06);
  border: 1rpx solid rgba(255, 253, 249, 0.09);
}

.stat-number {
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 30rpx;
  font-weight: 500;
  color: #f4eddc;
}

.stat-number.danger {
  color: #efb7a4;
}

.stat-label {
  font-size: 18rpx;
  color: rgba(241, 235, 220, 0.48);
  letter-spacing: 1rpx;
}

.loading-panel {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12rpx;
  padding: 60rpx 0;
  color: #8b8b80;
  font-size: 24rpx;
}

.loading-dot {
  width: 12rpx;
  height: 12rpx;
  border-radius: 50%;
  background: #8aa38d;
}

.fridge-interior {
  position: relative;
  margin-top: 8rpx;
  padding: 24rpx 18rpx 14rpx;
  border-radius: 32rpx;
  overflow: hidden;
  background:
    radial-gradient(circle at 18% 0%, rgba(255, 255, 255, 0.9), rgba(255, 255, 255, 0) 38%),
    linear-gradient(160deg, #eff4ec 0%, #e5eee3 52%, #dde8dd 100%);
  box-shadow:
    inset 0 0 0 1rpx rgba(255, 255, 255, 0.7),
    inset 0 22rpx 38rpx rgba(255, 255, 255, 0.5),
    0 20rpx 38rpx rgba(52, 74, 55, 0.1);
}

.fridge-interior::before {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  pointer-events: none;
  opacity: 0.3;
  background-image: radial-gradient(rgba(91, 112, 92, 0.16) 0.7rpx, transparent 0.7rpx);
  background-size: 9rpx 9rpx;
}

.fridge-interior::after {
  content: '';
  position: absolute;
  left: 16rpx;
  right: 16rpx;
  top: 0;
  height: 2rpx;
  background: linear-gradient(90deg, rgba(255, 255, 255, 0), rgba(255, 255, 255, 0.9), rgba(255, 255, 255, 0));
}

.interior-head {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 18rpx;
}

.interior-title-wrap {
  min-width: 0;
}

.interior-kicker {
  font-size: 15rpx;
  letter-spacing: 3rpx;
  color: #8e9d8d;
}

.interior-title-row {
  display: flex;
  align-items: baseline;
  gap: 12rpx;
  margin-top: 5rpx;
}

.interior-title {
  font-size: 34rpx;
  font-weight: 700;
  letter-spacing: -0.5rpx;
  color: #334236;
}

.interior-count {
  font-size: 19rpx;
  color: #8c9a8b;
}

.interior-temp {
  display: flex;
  align-items: center;
  gap: 8rpx;
  flex-shrink: 0;
  padding: 8rpx 14rpx;
  border-radius: 999rpx;
  background: rgba(255, 255, 255, 0.52);
  border: 1rpx solid rgba(255, 255, 255, 0.8);
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 22rpx;
  color: #5d7a63;
}

.temp-dot {
  width: 8rpx;
  height: 8rpx;
  border-radius: 50%;
  background: #8fb198;
  box-shadow: 0 0 0 5rpx rgba(143, 177, 152, 0.16);
}

.priority-strip {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 12rpx;
  margin-top: 18rpx;
  padding: 12rpx 14rpx;
  border-radius: 14rpx;
  background: linear-gradient(135deg, rgba(252, 244, 227, 0.9), rgba(248, 236, 213, 0.72));
  border: 1rpx solid rgba(214, 188, 145, 0.45);
}

.priority-label {
  flex-shrink: 0;
  padding: 3rpx 9rpx;
  border-radius: 6rpx;
  background: #b98a52;
  color: #fffaf0;
  font-size: 16rpx;
  letter-spacing: 1rpx;
}

.priority-text {
  flex: 1;
  min-width: 0;
  font-size: 21rpx;
  color: #8b6b44;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.priority-arrow {
  color: #b49a76;
  font-size: 28rpx;
  line-height: 1;
}

.interior-shelves {
  position: relative;
  z-index: 1;
  margin-top: 4rpx;
}

.interior-zones {
  position: relative;
  z-index: 1;
}

.zone-block {
  margin-top: 16rpx;
  padding: 16rpx 14rpx 4rpx;
  border-radius: 20rpx;
  background: rgba(255, 255, 255, 0.26);
  border: 1rpx solid rgba(255, 255, 255, 0.48);
}

.zone-block.zone-FROZEN {
  background: rgba(226, 239, 241, 0.32);
  border-color: rgba(214, 233, 236, 0.62);
}

.zone-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14rpx;
  padding: 0 2rpx;
}

.zone-title-wrap {
  min-width: 0;
}

.zone-kicker {
  font-size: 14rpx;
  letter-spacing: 2rpx;
  color: #8b9c8b;
}

.zone-title-row {
  display: flex;
  align-items: baseline;
  gap: 8rpx;
  margin-top: 4rpx;
}

.zone-title {
  font-size: 27rpx;
  font-weight: 700;
  color: #3e4f41;
}

.zone-count {
  min-width: 26rpx;
  height: 26rpx;
  line-height: 26rpx;
  padding: 0 7rpx;
  border-radius: 999rpx;
  background: rgba(255, 255, 255, 0.55);
  color: #859285;
  font-size: 15rpx;
  text-align: center;
  box-sizing: border-box;
}

.zone-temp {
  display: flex;
  align-items: center;
  gap: 7rpx;
  flex-shrink: 0;
  margin-top: 2rpx;
  padding: 6rpx 12rpx;
  border-radius: 999rpx;
  background: rgba(255, 255, 255, 0.52);
  border: 1rpx solid rgba(255, 255, 255, 0.72);
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 19rpx;
  color: #5f7c65;
}

.zone-FROZEN .zone-temp {
  color: #5f7c85;
}

.zone-empty {
  padding: 26rpx 12rpx 22rpx;
  display: flex;
  flex-direction: column;
  gap: 5rpx;
  color: #9aa69a;
  font-size: 21rpx;
}

.zone-empty-sub {
  font-size: 18rpx;
  color: #adb7ad;
}

.shelf {
  margin-top: 20rpx;
}

.shelf-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14rpx;
  margin-bottom: 10rpx;
  padding: 0 2rpx;
}

.shelf-name-wrap {
  display: flex;
  align-items: center;
  gap: 9rpx;
  min-width: 0;
}

.shelf-index {
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 16rpx;
  color: #a1ac9e;
}

.shelf-name {
  font-size: 24rpx;
  font-weight: 700;
  color: #415244;
}

.shelf-count {
  min-width: 28rpx;
  height: 28rpx;
  line-height: 28rpx;
  padding: 0 8rpx;
  border-radius: 999rpx;
  text-align: center;
  background: rgba(255, 255, 255, 0.55);
  color: #7e8d7d;
  font-size: 16rpx;
  box-sizing: border-box;
}

.shelf-meta {
  flex-shrink: 0;
  font-size: 18rpx;
  color: #97a294;
}

.shelf-meta.warn {
  color: #b18450;
}

.shelf-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
}

.shelf-item {
  width: calc((100% - 12rpx) / 2);
  padding: 15rpx 15rpx 13rpx;
  border-radius: 16rpx;
  background:
    linear-gradient(160deg, rgba(255, 255, 255, 0.94), rgba(251, 253, 247, 0.7));
  border: 1rpx solid rgba(255, 255, 255, 0.9);
  box-shadow:
    inset 0 1rpx 0 rgba(255, 255, 255, 0.95),
    0 6rpx 12rpx rgba(49, 70, 51, 0.055);
  box-sizing: border-box;
}

.shelf-item-hover {
  opacity: 0.72;
}

.shelf-item.item-EXPIRING {
  border-color: rgba(221, 188, 132, 0.72);
}

.shelf-item.item-EXPIRED {
  border-color: rgba(218, 170, 155, 0.78);
}

.shelf-item-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8rpx;
}

.shelf-item-name {
  min-width: 0;
  font-size: 26rpx;
  font-weight: 700;
  color: #354237;
  line-height: 1.3;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.shelf-item-dot {
  width: 8rpx;
  height: 8rpx;
  flex-shrink: 0;
  border-radius: 50%;
  background: #b9c9b8;
  box-shadow: 0 0 0 4rpx rgba(185, 201, 184, 0.14);
}

.shelf-item-qty {
  display: flex;
  align-items: baseline;
  gap: 4rpx;
  margin-top: 10rpx;
}

.shelf-qty-num {
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 30rpx;
  line-height: 1;
  color: #4b6050;
}

.shelf-qty-unit {
  font-size: 17rpx;
  color: #8c998b;
}

.shelf-item-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6rpx;
  margin-top: 12rpx;
}

.shelf-expiry {
  font-size: 17rpx;
  color: #a19c8f;
  white-space: nowrap;
}

.shelf-adjust {
  font-size: 17rpx;
  color: #a3ad9f;
  white-space: nowrap;
}

.shelf-rail {
  height: 8rpx;
  margin-top: 12rpx;
  border-radius: 999rpx;
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.88), rgba(172, 188, 168, 0.55));
  box-shadow:
    0 2rpx 3rpx rgba(82, 105, 81, 0.14),
    inset 0 1rpx 0 rgba(255, 255, 255, 0.8);
}

.section {
  margin-top: 32rpx;
}

.section-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18rpx;
  margin-bottom: 18rpx;
  padding: 0 4rpx 14rpx;
  border-bottom: 1rpx solid #e9e0d1;
}

.section-title-wrap {
  display: flex;
  flex-direction: column;
  gap: 4rpx;
}

.section-kicker {
  font-size: 17rpx;
  letter-spacing: 3rpx;
  color: #a09b8e;
}

.section-title {
  font-size: 31rpx;
  font-weight: 700;
  color: #2d332d;
  line-height: 1.3;
}

.section-meta {
  font-size: 21rpx;
  color: #9c978a;
  padding-bottom: 3rpx;
}

.urgent-scroll {
  width: 100%;
  white-space: nowrap;
}

.urgent-track {
  display: inline-flex;
  gap: 16rpx;
  padding: 2rpx 4rpx 8rpx;
}

.urgent-card {
  width: 268rpx;
  flex-shrink: 0;
  padding: 22rpx;
  border-radius: 24rpx;
  background:
    linear-gradient(160deg, rgba(255, 255, 255, 0.55), rgba(255, 255, 255, 0) 42%),
    linear-gradient(150deg, #fcf3e4 0%, #f7e8d0 100%);
  border: 1rpx solid #e9d5b7;
  box-shadow:
    inset 0 1rpx 0 rgba(255, 255, 255, 0.72),
    0 10rpx 20rpx rgba(143, 108, 55, 0.07);
  box-sizing: border-box;
}

.urgent-EXPIRED {
  background:
    linear-gradient(160deg, rgba(255, 255, 255, 0.55), rgba(255, 255, 255, 0) 42%),
    linear-gradient(150deg, #fbece6 0%, #f5ddd4 100%);
  border-color: #e8cabf;
}

.urgent-card.single {
  width: 100%;
}

.urgent-hover {
  opacity: 0.78;
}

.urgent-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10rpx;
}

.urgent-category {
  font-size: 19rpx;
  color: #9a8460;
}

.urgent-EXPIRED .urgent-category {
  color: #9f7468;
}

.urgent-days {
  font-size: 19rpx;
  font-weight: 600;
  color: #b17824;
}

.urgent-EXPIRED .urgent-days {
  color: #b45f4c;
}

.urgent-name {
  margin-top: 18rpx;
  font-size: 32rpx;
  font-weight: 650;
  color: #3a352b;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.urgent-bottom {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  margin-top: 26rpx;
}

.qty-wrap {
  display: flex;
  align-items: baseline;
  gap: 4rpx;
  min-width: 0;
}

.urgent-qty-num {
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 31rpx;
  line-height: 1;
  color: #5d4f38;
}

.urgent-qty-unit {
  font-size: 19rpx;
  color: #97876b;
}

.urgent-edit {
  font-size: 19rpx;
  color: #a69169;
  letter-spacing: 0.5rpx;
}

.food-grid {
  position: relative;
  display: flex;
  flex-wrap: wrap;
  gap: 16rpx;
  padding-top: 18rpx;
}

.food-grid::before {
  content: '';
  position: absolute;
  left: 4rpx;
  right: 4rpx;
  top: 0;
  height: 1rpx;
  background: linear-gradient(90deg, rgba(207, 195, 173, 0), rgba(207, 195, 173, 0.65), rgba(207, 195, 173, 0));
}

.food-card {
  position: relative;
  width: calc((100% - 16rpx) / 2);
  min-height: 184rpx;
  padding: 20rpx;
  border-radius: 22rpx;
  background:
    linear-gradient(160deg, rgba(255, 255, 255, 0.72), rgba(255, 253, 249, 0) 45%),
    linear-gradient(150deg, #fffdf9 0%, #fbf7ee 100%);
  border: 1rpx solid #e9e0d1;
  box-shadow:
    inset 0 1rpx 0 rgba(255, 255, 255, 0.9),
    0 12rpx 22rpx rgba(74, 61, 42, 0.055);
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}

.food-card::after {
  content: '';
  position: absolute;
  left: 20rpx;
  right: 20rpx;
  bottom: 0;
  height: 1rpx;
  background: linear-gradient(90deg, rgba(201, 186, 160, 0), rgba(201, 186, 160, 0.35), rgba(201, 186, 160, 0));
}

.food-EXPIRING {
  border-color: #e6d2b1;
}

.food-EXPIRED {
  border-color: #e6c8bd;
}

.food-hover {
  opacity: 0.78;
}

.food-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8rpx;
}

.food-category {
  font-size: 18rpx;
  color: #9d9789;
  letter-spacing: 1rpx;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.food-dot {
  width: 9rpx;
  height: 9rpx;
  border-radius: 50%;
  background: #b9c9b8;
  flex-shrink: 0;
  box-shadow: 0 0 0 5rpx rgba(185, 201, 184, 0.14);
}

.dot-EXPIRING {
  background: #d39a42;
  box-shadow: 0 0 0 5rpx rgba(211, 154, 66, 0.14);
}

.dot-EXPIRED {
  background: #c47665;
  box-shadow: 0 0 0 5rpx rgba(196, 118, 101, 0.14);
}

.dot-UNKNOWN {
  background: #c9c3b5;
  box-shadow: 0 0 0 5rpx rgba(201, 195, 181, 0.12);
}

.food-name {
  margin-top: 12rpx;
  font-size: 30rpx;
  font-weight: 700;
  color: #2e352e;
  line-height: 1.3;
  letter-spacing: -0.5rpx;
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.food-bottom {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 8rpx;
  margin-top: 18rpx;
}

.food-qty-num {
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 31rpx;
  line-height: 1;
  font-weight: 500;
  color: #4e5e50;
}

.food-qty-unit {
  font-size: 18rpx;
  color: #8f998d;
}

.food-expiry {
  font-size: 18rpx;
  color: #9b9586;
  padding: 4rpx 9rpx;
  border-radius: 8rpx;
  background: #f4efe5;
  white-space: nowrap;
}

.expiry-EXPIRING {
  color: #a97420;
  background: #faf0dc;
}

.expiry-EXPIRED {
  color: #b05f4c;
  background: #f8e9e3;
}

.all-urgent-tip {
  padding: 28rpx 24rpx;
  border-radius: 20rpx;
  background: #fbf1de;
  border: 1rpx solid #ecdcc0;
  color: #8e7a58;
  font-size: 23rpx;
  line-height: 1.6;
}

.suggest-scroll {
  width: 100%;
  white-space: nowrap;
}

.suggest-track {
  display: inline-flex;
  gap: 16rpx;
  padding: 2rpx 4rpx 8rpx;
}

.suggest-card {
  width: 310rpx;
  flex-shrink: 0;
  padding: 20rpx;
  border-radius: 24rpx;
  background:
    linear-gradient(160deg, rgba(255, 255, 255, 0.65), rgba(255, 255, 255, 0) 48%),
    linear-gradient(150deg, #fffdf9 0%, #faf5ea 100%);
  border: 1rpx solid #e9e0d1;
  box-shadow:
    inset 0 1rpx 0 rgba(255, 255, 255, 0.8),
    0 12rpx 22rpx rgba(74, 61, 42, 0.055);
  box-sizing: border-box;
}

.suggest-hover {
  opacity: 0.78;
}

.suggest-top {
  display: flex;
  align-items: center;
  gap: 14rpx;
}

.suggest-cover {
  width: 72rpx;
  height: 72rpx;
  flex-shrink: 0;
  border-radius: 18rpx;
  overflow: hidden;
}

.suggest-head {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4rpx;
}

.suggest-name {
  font-size: 27rpx;
  font-weight: 650;
  color: #33382f;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.suggest-meta {
  font-size: 19rpx;
  color: #9b9586;
}

.coverage {
  flex-shrink: 0;
  padding: 5rpx 10rpx;
  border-radius: 9rpx;
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 24rpx;
  font-weight: 600;
  color: #3f6048;
  background: #e6efe2;
}

.suggest-missing {
  margin-top: 16rpx;
  font-size: 20rpx;
  color: #a08a68;
  line-height: 1.45;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.suggest-ready {
  margin-top: 16rpx;
  font-size: 20rpx;
  color: #5f7d64;
}

.empty-fridge {
  margin-top: 6rpx;
  padding: 42rpx 28rpx 38rpx;
  border-radius: 30rpx;
  background: #fffdf9;
  border: 1rpx solid #eee7da;
  text-align: center;
}

.empty-art {
  width: 150rpx;
  height: 174rpx;
  margin: 0 auto 24rpx;
  position: relative;
}

.empty-door {
  position: absolute;
  left: 24rpx;
  top: 0;
  width: 102rpx;
  height: 150rpx;
  border-radius: 18rpx;
  border: 3rpx solid #cbd8c8;
  background: linear-gradient(180deg, #f8f4e9, #eef4ec);
  box-sizing: border-box;
}

.empty-shelf {
  position: absolute;
  left: 0;
  right: 0;
  top: 58rpx;
  height: 3rpx;
  background: #cbd8c8;
}

.empty-handle {
  position: absolute;
  right: 18rpx;
  width: 4rpx;
  border-radius: 4rpx;
  background: #a9bcaa;
}

.empty-handle.top {
  top: 16rpx;
  height: 26rpx;
}

.empty-handle.bottom {
  top: 76rpx;
  height: 42rpx;
}

.empty-shadow {
  position: absolute;
  left: 7rpx;
  bottom: 0;
  width: 136rpx;
  height: 16rpx;
  border-radius: 50%;
  background: #e9e2d4;
}

.empty-title {
  font-size: 32rpx;
  font-weight: 700;
  color: #2d332d;
}

.empty-copy {
  margin: 10rpx auto 0;
  max-width: 440rpx;
  font-size: 23rpx;
  line-height: 1.6;
  color: #999487;
}

.empty-actions {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 22rpx;
  margin-top: 26rpx;
}

.empty-action {
  padding: 14rpx 30rpx;
  border-radius: 999rpx;
  background: #294634;
  color: #fbf7ec;
  font-size: 24rpx;
}

.empty-action-hover {
  opacity: 0.82;
}

.sheet-mask {
  position: fixed;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  z-index: 999;
  background: rgba(31, 38, 33, 0.38);
  display: flex;
  align-items: flex-end;
}

.sheet {
  position: relative;
  width: 100%;
  max-height: 90vh;
  overflow-y: auto;
  padding: 14rpx 30rpx calc(110rpx + env(safe-area-inset-bottom));
  border-radius: 34rpx 34rpx 0 0;
  background:
    radial-gradient(circle at 88% 0%, rgba(204, 222, 195, 0.22), rgba(204, 222, 195, 0) 34%),
    linear-gradient(165deg, #fffdf9 0%, #fbf6ec 100%);
  box-sizing: border-box;
  box-shadow: 0 -24rpx 70rpx rgba(30, 40, 30, 0.16);
}

.sheet::before {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  top: 0;
  height: 260rpx;
  pointer-events: none;
  opacity: 0.22;
  background-image: radial-gradient(rgba(87, 105, 82, 0.16) 0.7rpx, transparent 0.7rpx);
  background-size: 8rpx 8rpx;
}

.sheet-handle {
  width: 58rpx;
  height: 6rpx;
  border-radius: 999rpx;
  background: #e3dccd;
  margin: 6rpx auto 20rpx;
}

.sheet-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16rpx;
  margin-bottom: 8rpx;
}

.sheet-kicker {
  font-size: 17rpx;
  letter-spacing: 3rpx;
  color: #a8a294;
}

.sheet-title {
  margin-top: 4rpx;
  font-size: 33rpx;
  font-weight: 700;
  color: #2d332d;
}

.sheet-close {
  width: 48rpx;
  height: 48rpx;
  line-height: 44rpx;
  text-align: center;
  border-radius: 50%;
  color: #8b8b80;
  font-size: 34rpx;
}

.sheet-close-hover {
  background: #f2ecdf;
}

.sheet-field {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18rpx;
  padding: 21rpx 0;
  border-bottom: 1rpx solid #f2ecdf;
}

.sheet-used {
  padding: 10rpx 0 0 128rpx;
  font-size: 20rpx;
  color: #7f8b7f;
}

.sheet-label {
  width: 110rpx;
  flex-shrink: 0;
  font-size: 24rpx;
  color: #74746a;
}

.sheet-picker {
  flex: 1;
  min-width: 0;
}

.sheet-value {
  min-height: 68rpx;
  line-height: 68rpx;
  padding: 0 20rpx;
  border-radius: 14rpx;
  background: #f5f0e6;
  font-size: 25rpx;
  color: #2f332f;
  box-sizing: border-box;
}

.sheet-value.readonly {
  flex: 1;
  color: #76766c;
}

.quantity-wrap {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 12rpx;
  min-width: 0;
}

.quantity-editor {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 12rpx;
}

.quantity-current {
  font-size: 21rpx;
  color: #8d887b;
}

.quantity-current text {
  color: #4f5e50;
  font-weight: 600;
}

.quantity-mode {
  display: flex;
  gap: 10rpx;
}

.mode-btn {
  flex: 1;
  height: 60rpx;
  line-height: 60rpx;
  text-align: center;
  border-radius: 12rpx;
  background: #f5f0e6;
  border: 1rpx solid transparent;
  color: #7f7a6d;
  font-size: 23rpx;
}

.mode-btn.active {
  background: #e7efe6;
  border-color: #b7c9b9;
  color: #4f7355;
  font-weight: 600;
}

.mode-btn.decrease.active {
  background: #f6e9e2;
  border-color: #e2c5b7;
  color: #9b6354;
}

.quantity-preview {
  font-size: 21rpx;
  color: #6f8f74;
  text-align: right;
}

.quantity-preview.invalid {
  color: #b56b5b;
}

.sheet-input {
  flex: 1;
  min-width: 0;
  height: 68rpx;
  padding: 0 20rpx;
  border-radius: 14rpx;
  background: #f5f0e6;
  font-size: 25rpx;
  color: #2f332f;
}

.unit-text {
  flex-shrink: 0;
  font-size: 23rpx;
  color: #8b8b80;
}

.expiry-wrap {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 14rpx;
  min-width: 0;
}

.expiry-wrap picker {
  flex: 1;
  min-width: 0;
}

.clear-expiry {
  flex-shrink: 0;
  font-size: 21rpx;
  color: #a09c90;
}

.edit-identity {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18rpx;
  margin-top: 12rpx;
  padding: 0 2rpx;
}

.edit-identity-main {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 6rpx;
}

.edit-eyebrow {
  font-size: 15rpx;
  letter-spacing: 3rpx;
  color: #a49d8e;
}

.edit-name {
  font-size: 44rpx;
  line-height: 1.15;
  font-weight: 700;
  letter-spacing: -1rpx;
  color: #2d352d;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.edit-category-picker {
  flex-shrink: 0;
}

.edit-category-pill {
  padding: 8rpx 16rpx;
  border-radius: 999rpx;
  border: 1rpx solid #d9cebc;
  background: rgba(255, 253, 249, 0.7);
  font-size: 21rpx;
  color: #716c5f;
}

.edit-category-pill text {
  margin-left: 6rpx;
  color: #a39b8b;
}

.edit-stock-card {
  position: relative;
  margin-top: 20rpx;
  padding: 24rpx 26rpx 22rpx;
  border-radius: 24rpx;
  overflow: hidden;
  color: #f5f1e5;
  background:
    radial-gradient(circle at 88% 0%, rgba(195, 219, 181, 0.24), rgba(195, 219, 181, 0) 44%),
    linear-gradient(140deg, #1b3023 0%, #294a37 58%, #3b6045 100%);
  box-shadow:
    inset 0 0 0 1rpx rgba(235, 243, 225, 0.12),
    0 16rpx 30rpx rgba(30, 48, 35, 0.14);
}

.edit-stock-card::after {
  content: '';
  position: absolute;
  top: 0;
  right: 92rpx;
  bottom: 0;
  width: 1rpx;
  background: linear-gradient(180deg, rgba(241, 235, 220, 0), rgba(241, 235, 220, 0.18), rgba(241, 235, 220, 0));
}

.edit-stock-card-top {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
}

.edit-stock-label {
  font-size: 20rpx;
  letter-spacing: 2rpx;
  color: rgba(241, 235, 220, 0.54);
}

.edit-stock-status {
  padding: 5rpx 12rpx;
  border-radius: 999rpx;
  font-size: 18rpx;
  color: #dce9d3;
  background: rgba(220, 233, 211, 0.1);
  border: 1rpx solid rgba(220, 233, 211, 0.16);
}

.edit-stock-status.status-EXPIRING {
  color: #f0d39a;
  background: rgba(240, 211, 154, 0.1);
  border-color: rgba(240, 211, 154, 0.18);
}

.edit-stock-status.status-EXPIRED {
  color: #edb7a7;
  background: rgba(237, 183, 167, 0.1);
  border-color: rgba(237, 183, 167, 0.18);
}

.edit-stock-status.status-UNKNOWN {
  color: rgba(241, 235, 220, 0.64);
}

.edit-stock-value {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: baseline;
  gap: 10rpx;
  margin-top: 10rpx;
}

.edit-stock-number {
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 82rpx;
  line-height: 0.95;
  font-weight: 500;
  letter-spacing: -3rpx;
  color: #fbf7ec;
}

.edit-stock-unit {
  font-size: 23rpx;
  color: rgba(241, 235, 220, 0.6);
}

.edit-stock-foot {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 18rpx;
  padding-top: 14rpx;
  border-top: 1rpx solid rgba(241, 235, 220, 0.12);
  font-size: 18rpx;
  color: rgba(241, 235, 220, 0.42);
}

.edit-stock-mark {
  font-size: 14rpx;
  letter-spacing: 3rpx;
  color: rgba(241, 235, 220, 0.3);
}

.edit-zone-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
  margin-top: 14rpx;
  padding: 14rpx 18rpx;
  border-radius: 16rpx;
  background: rgba(255, 253, 249, 0.66);
  border: 1rpx solid #e9dfcf;
}

.edit-zone-copy {
  display: flex;
  flex-direction: column;
  gap: 4rpx;
}

.edit-zone-label {
  font-size: 22rpx;
  color: #5d655b;
  font-weight: 600;
}

.edit-zone-desc {
  font-size: 17rpx;
  color: #a39c8d;
}

.zone-switch {
  display: flex;
  align-items: center;
  gap: 6rpx;
  padding: 4rpx;
  border-radius: 999rpx;
  background: #f1eade;
  flex-shrink: 0;
}

.zone-chip {
  min-width: 72rpx;
  padding: 8rpx 14rpx;
  border-radius: 999rpx;
  text-align: center;
  font-size: 20rpx;
  color: #8b8374;
  box-sizing: border-box;
}

.zone-chip.active {
  background: #fffdf9;
  color: #4f6d55;
  font-weight: 600;
  box-shadow: 0 2rpx 6rpx rgba(80, 69, 48, 0.08);
}

.adjust-card {
  margin-top: 18rpx;
  padding: 22rpx;
  border-radius: 22rpx;
  background:
    linear-gradient(160deg, rgba(255, 255, 255, 0.7), rgba(255, 255, 255, 0) 48%),
    #fbf6ec;
  border: 1rpx solid #e9dfcf;
  box-shadow: inset 0 1rpx 0 rgba(255, 255, 255, 0.8);
}

.adjust-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 16rpx;
}

.adjust-title {
  font-size: 28rpx;
  font-weight: 700;
  color: #353c34;
}

.adjust-caption {
  font-size: 19rpx;
  color: #a29b8c;
}

.edit-mode-switch {
  display: flex;
  gap: 12rpx;
  margin-top: 18rpx;
}

.edit-mode-btn {
  flex: 1;
  height: 84rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10rpx;
  border-radius: 16rpx;
  border: 1rpx solid transparent;
  background: #f2ece1;
  color: #817b6d;
}

.edit-mode-btn.active {
  background: #e6efe1;
  border-color: #b9ccb7;
  color: #45664d;
  box-shadow: inset 0 1rpx 0 rgba(255, 255, 255, 0.7);
}

.edit-mode-btn.decrease.active {
  background: #f6e9e2;
  border-color: #e2c7b8;
  color: #976153;
}

.edit-mode-sign {
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 38rpx;
  line-height: 1;
}

.edit-mode-text {
  font-size: 22rpx;
  font-weight: 600;
}

.edit-delta-box {
  display: flex;
  align-items: baseline;
  gap: 12rpx;
  margin-top: 16rpx;
  padding: 8rpx 20rpx;
  border-radius: 16rpx;
  background: #fffdf9;
  border: 1rpx solid #e6dccb;
}

.edit-delta-input {
  flex: 1;
  height: 82rpx;
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 48rpx;
  color: #2f382f;
  text-align: center;
}

.edit-delta-unit {
  flex-shrink: 0;
  font-size: 21rpx;
  color: #948d7e;
}

.edit-preview {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 14rpx;
  padding-top: 14rpx;
  border-top: 1rpx dashed #e3d8c7;
}

.edit-preview-label {
  font-size: 20rpx;
  color: #9c9586;
}

.edit-preview-value {
  display: flex;
  align-items: baseline;
  gap: 5rpx;
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 36rpx;
  color: #4f7355;
}

.edit-preview-unit {
  font-family: inherit;
  font-size: 19rpx;
  color: #8b9488;
}

.edit-preview.invalid .edit-preview-value {
  color: #b56b5b;
}

.edit-expiry-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
  margin-top: 16rpx;
  padding: 18rpx 20rpx;
  border-radius: 18rpx;
  background: rgba(255, 253, 249, 0.7);
  border: 1rpx solid #e9dfcf;
}

.edit-expiry-copy {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4rpx;
}

.edit-expiry-label {
  font-size: 18rpx;
  color: #a19a8b;
}

.edit-expiry-value {
  font-size: 24rpx;
  color: #4c534a;
}

.edit-expiry-actions {
  display: flex;
  align-items: center;
  gap: 14rpx;
  flex-shrink: 0;
}

.edit-expiry-chip {
  padding: 8rpx 14rpx;
  border-radius: 999rpx;
  background: #f1eadf;
  font-size: 20rpx;
  color: #766f60;
}

.edit-expiry-clear {
  font-size: 19rpx;
  color: #ae7568;
}

.edit-hint {
  margin: 14rpx 2rpx 0;
  font-size: 18rpx;
  line-height: 1.5;
  color: #aaa294;
}

.sheet-actions {
  display: flex;
  gap: 16rpx;
  margin-top: 26rpx;
}

.sheet-delete {
  flex: 0 0 176rpx;
  height: 78rpx;
  line-height: 78rpx;
  text-align: center;
  border-radius: 16rpx;
  border: 1rpx solid #e5c4bc;
  color: #b06a5c;
  font-size: 25rpx;
}

.sheet-delete-hover {
  opacity: 0.65;
}

.sheet-save {
  flex: 1;
  height: 78rpx;
  line-height: 78rpx;
  text-align: center;
  border-radius: 16rpx;
  background: #294634;
  color: #fbf7ec;
  font-size: 27rpx;
  font-weight: 600;
}

.sheet-save-hover {
  opacity: 0.82;
}
.fridge-note {
  align-items: center;
  margin-top: 38rpx;
  text-align: center;
}

.fridge-note .page-note-rule {
  display: none;
}
</style>
