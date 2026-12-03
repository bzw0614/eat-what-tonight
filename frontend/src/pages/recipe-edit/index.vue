<template>
  <view class="page recipe-edit-page">
    <view v-if="loading" class="empty-tip">正在加载…</view>

    <EmptyState
      v-else-if="!state.spaceId"
      title="先加入一个空间"
      description="自建菜谱只属于你们的小家，先创建或加入空间吧"
      action-text="去创建 / 加入"
      @action="goSpace"
    />

    <template v-else>
      <view class="page-hero edit-hero">
        <view class="page-hero__top">
          <text class="page-hero__eyebrow">{{ recipeId ? 'EDIT RECIPE' : 'NEW RECIPE' }}</text>
          <text class="edit-mode">{{ recipeId ? '编辑中' : '新建' }}</text>
        </view>
        <view class="page-hero__title">{{ recipeId ? '把这顿饭再打磨一下' : '把拿手菜收进来' }}</view>
        <view class="page-hero__desc">之后选菜、定菜单和生成采购清单都会用到。</view>
      </view>

      <view class="card cover-card">
        <view class="cover-preview" @tap="chooseCover">
          <DishCover :src="form.imageUrl" :name="nameInput" size="72rpx" />
          <view v-if="uploadingCover" class="cover-uploading">
            <text>{{ uploadProgress }}%</text>
          </view>
        </view>
        <view class="cover-text">
          <view class="cover-title">菜品封面</view>
          <view class="muted">
            {{ form.imageUrl ? '已上传，会作为菜品封面' : '支持拍照或从相册选择，JPG / PNG，最大 5MB' }}
          </view>
          <view class="cover-actions">
            <view class="cover-action" @tap="chooseCover">
              {{ uploadingCover ? '上传中…' : (form.imageUrl ? '更换封面' : '拍照 / 相册') }}
            </view>
            <view v-if="form.imageUrl && !uploadingCover" class="cover-remove" @tap="removeCover">删除</view>
          </view>
        </view>
      </view>

      <view class="card">
        <view class="field">
          <text class="field-label">菜名<text class="required">*</text></text>
          <input
            :value="nameInput"
            class="input"
            maxlength="64"
            placeholder="例如：番茄意面"
            @input="onNameInput"
            @blur="onNameInput"
            @confirm="onNameInput"
          />
        </view>

        <view class="field column">
          <text class="field-label">分类<text class="required">*</text></text>
          <view class="cat-row">
            <view
              v-for="cat in categories"
              :key="cat.id"
              class="cat-chip"
              :class="{ active: form.category === cat.name }"
              :data-category="cat.name"
              @tap="onCategoryTap"
            >
              {{ cat.name }}
            </view>
          </view>
          <view v-if="!categories.length" class="muted">还没有分类，请先到选菜页管理分类</view>
        </view>

        <view class="field">
          <text class="field-label">烹饪时长<text class="required">*</text></text>
          <view class="inline-input">
            <input
              v-model="form.cookMinutes"
              class="input small"
              type="number"
              maxlength="3"
              placeholder="30"
            />
            <text class="unit">分钟</text>
          </view>
        </view>

        <view class="field">
          <text class="field-label">基准人数<text class="required">*</text></text>
          <t-stepper v-model:value="form.baseServings" :min="1" :max="4" theme="normal" />
        </view>

        <view class="field column">
          <text class="field-label">简介</text>
          <textarea
            v-model="form.description"
            class="textarea"
            maxlength="500"
            placeholder="简单描述这道菜，例如：酸甜开胃，适合工作日晚餐"
          />
        </view>
      </view>

      <view class="card">
        <view class="between ingredients-head">
          <view class="section-title">食材配方（{{ form.ingredients.length }}）</view>
          <view class="add-ingredient" @tap="addIngredientRow">+ 添加食材</view>
        </view>

        <view v-if="!form.ingredients.length" class="ingredient-empty" @tap="onEmptyIngredientTap">
          <view class="ingredient-empty-plus">+</view>
          <view class="ingredient-empty-title">添加第一种食材</view>
          <view class="muted">从食材库选择，也可以直接新增；想现在就做，可同时存入冰箱</view>
        </view>

        <view v-for="(row, index) in form.ingredients" :key="index" class="ingredient-row">
          <view class="ingredient-select" @tap="openIngredientSheet(index)">
            <view class="ingredient-select-main">
              <text class="picker-name" :class="{ placeholder: !row.name }">
                {{ row.name || '选择食材' }}
              </text>
              <text v-if="row.name" class="ingredient-source" :class="{ stocked: stockOf(row.ingredientId) }">
                {{ rowSource(row) }}
              </text>
            </view>
            <text class="picker-arrow">›</text>
          </view>
          <input
            v-model="row.quantity"
            class="qty-input"
            type="digit"
            maxlength="10"
            placeholder="数量"
          />
          <text v-if="row.unit" class="unit">{{ row.unit }}</text>
          <view class="remove-btn" @tap="removeIngredientRow(index)">删</view>
        </view>

        <view class="ingredient-tip">
          菜谱只保存用量；冰箱库存和保质期单独维护，生成清单时会按用餐人数换算。
        </view>
      </view>

      <view class="card steps-card">
        <view class="between steps-head">
          <view class="section-title">烹饪步骤（可选{{ form.steps.length ? ' · ' + form.steps.length + ' 步' : '' }}）</view>
          <view class="add-step" @tap="addStep">+ 添加步骤</view>
        </view>

        <view v-if="!form.steps.length" class="step-empty" @tap="addStep">
          <view class="step-empty-plus">+</view>
          <view class="step-empty-title">不添加也可以</view>
          <view class="muted">只记录食材，之后可以再补步骤</view>
        </view>

        <view v-for="(step, index) in form.steps" :key="index" class="step-row">
          <view class="step-index">{{ index + 1 }}</view>
          <textarea
            v-model="step.content"
            class="step-input"
            maxlength="500"
            auto-height
            placeholder="例如：番茄切块，鸡蛋打散备用"
          />
          <view class="step-remove" @tap="removeStep(index)">删</view>
        </view>

        <view v-if="form.steps.length" class="add-step-line" @tap="addStep">
          + 添加下一步
        </view>
      </view>

      <view class="bottom-bar">
        <view class="bar-btn">
          <view class="bar-button ghost" hover-class="bar-button-hover" @tap="goBack">取消</view>
        </view>
        <view class="bar-btn">
          <view
            class="bar-button primary"
            :class="{ disabled: saving || uploadingCover }"
            hover-class="bar-button-hover"
            @tap="onSaveTap"
          >
            {{ saving ? '保存中…' : '保存菜品' }}
          </view>
        </view>
      </view>

      <view v-if="ingredientSheetVisible" class="sheet-mask" @tap="closeIngredientSheet">
        <view class="sheet-panel" @tap.stop>
          <view class="sheet-grip"></view>
          <view class="sheet-head">
            <view>
              <view class="sheet-title">{{ sheetMode === 'add' ? '选择食材' : '更换食材' }}</view>
              <view class="sheet-subtitle">
                {{ sheetMode === 'add' ? '可多选，确认后会一次生成多条食材' : '选择一种食材替换当前行' }}
              </view>
            </view>
            <view class="sheet-close" @tap="closeIngredientSheet">×</view>
          </view>

          <view class="sheet-search">
            <text class="sheet-search-icon">⌕</text>
            <input
              v-model="ingredientSearch"
              class="sheet-search-input"
              placeholder="搜索食材"
              confirm-type="search"
            />
          </view>

          <scroll-view class="sheet-list" scroll-y :show-scrollbar="false">
            <view
              v-for="item in visibleIngredients"
              :key="item.id"
              class="sheet-ingredient"
              :class="{ selected: isSelected(item.id) }"
              hover-class="sheet-ingredient-hover"
              @tap="toggleIngredient(item)"
            >
              <view class="sheet-check" :class="{ checked: isSelected(item.id) }">
                {{ isSelected(item.id) ? '✓' : '' }}
              </view>
              <view class="sheet-ingredient-main">
                <text class="sheet-ingredient-name">{{ item.name }}</text>
                <text class="sheet-ingredient-meta">
                  {{ categoryText(item.category) }} · {{ item.unit }}
                </text>
              </view>
              <text v-if="stockOf(item.id)" class="sheet-stock">
                冰箱 {{ stockText(item.id) }}
              </text>
              <text v-else class="sheet-library">食材库</text>
            </view>
            <view v-if="!visibleIngredients.length" class="sheet-empty">
              <text>{{ ingredientSearch ? '没有找到这个食材' : '食材库还是空的' }}</text>
              <text class="sheet-empty-sub">可以直接新增一个</text>
            </view>
          </scroll-view>

          <view class="sheet-footer" hover-class="sheet-footer-hover" @tap="openNewIngredient">
            <text class="sheet-footer-plus">+</text>
            <text>找不到食材？新增食材</text>
          </view>
          <view
            class="sheet-confirm"
            :class="{ disabled: !selectedCount }"
            hover-class="sheet-confirm-hover"
            @tap="confirmIngredientSelection"
          >
            {{ sheetConfirmText }}
          </view>
        </view>
      </view>

      <view v-if="newIngredientVisible" class="modal-mask" @tap="closeNewIngredient">
        <view class="modal-panel" @tap.stop>
          <view class="modal-head">
            <view>
              <view class="modal-title">新增食材</view>
              <view class="modal-subtitle">先放进食材库，也可以顺手存入冰箱</view>
            </view>
            <view class="sheet-close" @tap="closeNewIngredient">×</view>
          </view>

          <view class="new-field">
            <text class="new-label">名称</text>
            <input
              v-model="newIngredient.name"
              class="new-input"
              maxlength="16"
              placeholder="例如：秋葵"
            />
          </view>

          <view class="new-grid">
            <view class="new-field half">
              <text class="new-label">分类</text>
              <picker
                mode="selector"
                :range="ingredientCategoryLabels"
                :value="newCategoryIndex"
                @change="onNewCategoryChange"
              >
                <view class="new-picker">{{ categoryText(newIngredient.category) }} <text>›</text></view>
              </picker>
            </view>
            <view class="new-field half">
              <text class="new-label">单位</text>
              <picker
                mode="selector"
                :range="INGREDIENT_UNITS"
                :value="newUnitIndex"
                @change="onNewUnitChange"
              >
                <view class="new-picker">{{ newIngredient.unit }} <text>›</text></view>
              </picker>
            </view>
          </view>

          <view class="new-toggle">
            <view>
              <view class="new-toggle-title">同时存入冰箱</view>
              <view class="new-toggle-desc">填写库存数量后，马上可以在冰箱里看到</view>
            </view>
            <switch
              :checked="newIngredient.addToFridge"
              color="#6f8f74"
              @change="onAddToFridgeChange"
            />
          </view>

          <view v-if="newIngredient.addToFridge" class="new-stock">
            <view class="new-field">
              <text class="new-label">库存数量</text>
              <view class="new-stock-row">
                <input
                  v-model="newIngredient.quantity"
                  class="new-input"
                  type="digit"
                  placeholder="例如：500"
                />
                <text class="unit">{{ newIngredient.unit }}</text>
              </view>
            </view>
            <view class="new-field">
              <text class="new-label">保质期</text>
              <picker
                mode="date"
                :value="newIngredient.expiryDate || todayString()"
                :start="todayString()"
                @change="onNewExpiryChange"
              >
                <view class="new-picker">
                  {{ newIngredient.expiryDate || '不设置' }} <text>›</text>
                </view>
              </picker>
            </view>
          </view>

          <view class="modal-actions">
            <view class="modal-btn ghost" @tap="closeNewIngredient">取消</view>
            <view class="modal-btn primary" :class="{ disabled: newSaving }" @tap="saveNewIngredient">
              {{ newSaving ? '添加中…' : '添加并选择' }}
            </view>
          </view>
        </view>
      </view>
    </template>
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import request from '../../utils/request'
import { useUserStore } from '../../store/user'
import { handleError, toast } from '../../utils/feedback'
import { uploadRecipeCover } from '../../utils/upload'
import {
  INGREDIENT_CATEGORIES,
  INGREDIENT_CATEGORY_TEXT,
  INGREDIENT_UNITS,
  MAX_RECIPE_STEPS
} from '../../utils/constants'
import EmptyState from '../../components/empty-state/empty-state.vue'
import DishCover from '../../components/dish-cover/dish-cover.vue'

const store = useUserStore()
const state = store.state

const loading = ref(true)
const saving = ref(false)
const uploadingCover = ref(false)
const uploadProgress = ref(0)
const recipeId = ref(null)
const allIngredients = ref([])
const stockMap = ref({})
const nameInput = ref('')

const ingredientSheetVisible = ref(false)
const editingRowIndex = ref(-1)
const ingredientSearch = ref('')
const sheetMode = ref('add')
const selectedIngredientIds = ref([])

const newIngredientVisible = ref(false)
const newSaving = ref(false)
const newCategoryIndex = ref(0)
const newUnitIndex = ref(INGREDIENT_UNITS.indexOf('克'))
const newIngredient = reactive({
  name: '',
  category: 'VEGETABLE',
  unit: '克',
  addToFridge: false,
  quantity: '',
  expiryDate: ''
})

const form = reactive({
  name: '',
  category: '',
  cookMinutes: 30,
  baseServings: 2,
  description: '',
  imageUrl: null,
  ingredients: [],
  steps: []
})

const categories = ref([])
const ingredientCategoryLabels = computed(() => INGREDIENT_CATEGORIES.map((item) => item.label))
const selectedCount = computed(() => selectedIngredientIds.value.length)
const sheetConfirmText = computed(() => {
  if (sheetMode.value === 'replace') {
    return '确定更换'
  }
  return selectedCount.value ? '添加 ' + selectedCount.value + ' 种食材' : '请选择食材'
})
const visibleIngredients = computed(() => {
  const keyword = ingredientSearch.value.trim().toLowerCase()
  return allIngredients.value
    .filter((item) => !keyword || item.name.toLowerCase().includes(keyword))
    .slice()
    .sort((a, b) => {
      const stockA = stockMap.value[a.id] ? 0 : 1
      const stockB = stockMap.value[b.id] ? 0 : 1
      if (stockA !== stockB) {
        return stockA - stockB
      }
      return String(a.name).localeCompare(String(b.name), 'zh-Hans-CN')
    })
})

function ingredientIndex(ingredientId) {
  return allIngredients.value.findIndex((item) => item.id === ingredientId)
}

function buildRow(ingredientId, quantity, fallback) {
  const index = ingredientIndex(ingredientId)
  const ingredient = index >= 0 ? allIngredients.value[index] : fallback
  return {
    ingredientId: ingredient ? (ingredient.id || ingredient.ingredientId) : null,
    name: ingredient ? ingredient.name : '',
    unit: ingredient ? ingredient.unit : '',
    quantity: quantity == null ? '' : String(quantity)
  }
}

function stockOf(ingredientId) {
  return stockMap.value[ingredientId] || null
}

function stockText(ingredientId) {
  const stock = stockOf(ingredientId)
  if (!stock) {
    return ''
  }
  return formatQuantity(stock.quantity) + (stock.unit || '')
}

function rowSource(row) {
  if (!row.name) {
    return ''
  }
  return stockOf(row.ingredientId) ? '冰箱 ' + stockText(row.ingredientId) : '食材库'
}

function formatQuantity(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) {
    return ''
  }
  return String(Number(number.toFixed(2)))
}

function categoryText(value) {
  return INGREDIENT_CATEGORY_TEXT[value] || '其他'
}

function todayString() {
  const date = new Date()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return date.getFullYear() + '-' + month + '-' + day
}

function onEmptyIngredientTap() {
  addIngredientRow()
}

function chooseCover() {
  if (uploadingCover.value || saving.value) {
    return
  }
  uni.chooseImage({
    count: 1,
    sizeType: ['compressed'],
    sourceType: ['camera', 'album'],
    success: (res) => {
      const filePath = res.tempFilePaths && res.tempFilePaths[0]
      if (filePath) {
        uploadCover(filePath)
      }
    }
  })
}

async function uploadCover(filePath) {
  uploadingCover.value = true
  uploadProgress.value = 0
  try {
    const data = await uploadRecipeCover(filePath, (progress) => {
      uploadProgress.value = progress
    })
    form.imageUrl = data.url
    toast('菜品封面已上传')
  } catch (err) {
    handleError(err, '上传封面失败')
  } finally {
    uploadingCover.value = false
  }
}

function removeCover() {
  if (!uploadingCover.value) {
    form.imageUrl = null
  }
}

function onNameInput(event) {
  const value = event && event.detail ? event.detail.value : nameInput.value
  nameInput.value = value == null ? '' : String(value)
  form.name = nameInput.value
}

function onCategoryTap(event) {
  const dataset = event.currentTarget && event.currentTarget.dataset
  if (dataset && dataset.category !== undefined) {
    form.category = dataset.category
  }
}

function removeIngredientRow(index) {
  form.ingredients.splice(index, 1)
}

function addStep() {
  if (form.steps.length >= MAX_RECIPE_STEPS) {
    toast('最多添加 ' + MAX_RECIPE_STEPS + ' 步')
    return
  }
  form.steps.push({ content: '' })
}

function removeStep(index) {
  form.steps.splice(index, 1)
}

function addIngredientRow() {
  openIngredientSheet()
}

function openIngredientSheet(index) {
  const replace = Number.isInteger(index)
  sheetMode.value = replace ? 'replace' : 'add'
  editingRowIndex.value = replace ? index : -1
  const current = replace ? form.ingredients[index] : null
  selectedIngredientIds.value = current && current.ingredientId ? [current.ingredientId] : []
  ingredientSearch.value = ''
  ingredientSheetVisible.value = true
}

function closeIngredientSheet() {
  ingredientSheetVisible.value = false
  editingRowIndex.value = -1
  selectedIngredientIds.value = []
}

function isSelected(ingredientId) {
  return selectedIngredientIds.value.includes(ingredientId)
}

function toggleIngredient(ingredient) {
  if (sheetMode.value === 'replace') {
    selectedIngredientIds.value = [ingredient.id]
    return
  }
  if (isSelected(ingredient.id)) {
    selectedIngredientIds.value = selectedIngredientIds.value.filter((id) => id !== ingredient.id)
  } else {
    selectedIngredientIds.value = selectedIngredientIds.value.concat(ingredient.id)
  }
}

function confirmIngredientSelection() {
  if (!selectedCount.value) {
    toast('请选择食材')
    return
  }
  const selected = selectedIngredientIds.value
    .map((id) => allIngredients.value.find((item) => item.id === id))
    .filter(Boolean)
  if (!selected.length) {
    toast('请选择食材')
    return
  }

  if (sheetMode.value === 'replace') {
    const index = editingRowIndex.value
    if (index < 0 || !form.ingredients[index]) {
      closeIngredientSheet()
      return
    }
    const ingredient = selected[0]
    const duplicated = form.ingredients.some(
      (row, rowIndex) => rowIndex !== index && row.ingredientId === ingredient.id
    )
    if (duplicated) {
      toast('这种食材已经添加过了')
      return
    }
    const quantity = form.ingredients[index].quantity
    form.ingredients[index] = buildRow(ingredient.id, quantity, ingredient)
    closeIngredientSheet()
    return
  }

  let added = 0
  let duplicated = 0
  for (const ingredient of selected) {
    if (form.ingredients.some((row) => row.ingredientId === ingredient.id)) {
      duplicated += 1
      continue
    }
    form.ingredients.push(buildRow(ingredient.id, '', ingredient))
    added += 1
  }
  if (!added) {
    toast('这些食材都已经添加过了')
    return
  }
  closeIngredientSheet()
  if (duplicated) {
    toast('已添加 ' + added + ' 种，' + duplicated + ' 种重复已跳过')
  }
}

function upsertIngredient(ingredient) {
  const index = ingredientIndex(ingredient.id)
  if (index >= 0) {
    allIngredients.value[index] = { ...allIngredients.value[index], ...ingredient }
  } else {
    allIngredients.value.push(ingredient)
  }
}

function openNewIngredient() {
  Object.assign(newIngredient, {
    name: '',
    category: 'VEGETABLE',
    unit: '克',
    addToFridge: false,
    quantity: '',
    expiryDate: ''
  })
  newCategoryIndex.value = INGREDIENT_CATEGORIES.findIndex((item) => item.value === 'VEGETABLE')
  newUnitIndex.value = INGREDIENT_UNITS.indexOf('克')
  newIngredientVisible.value = true
}

function closeNewIngredient() {
  if (!newSaving.value) {
    newIngredientVisible.value = false
  }
}

function onAddToFridgeChange(event) {
  newIngredient.addToFridge = Boolean(event.detail.value)
}

function onNewCategoryChange(event) {
  newCategoryIndex.value = Number(event.detail.value)
  const category = INGREDIENT_CATEGORIES[newCategoryIndex.value]
  if (category) {
    newIngredient.category = category.value
  }
}

function onNewUnitChange(event) {
  newUnitIndex.value = Number(event.detail.value)
  newIngredient.unit = INGREDIENT_UNITS[newUnitIndex.value] || '克'
}

function onNewExpiryChange(event) {
  newIngredient.expiryDate = event.detail.value
}

async function saveNewIngredient() {
  if (newSaving.value) {
    return
  }
  const name = String(newIngredient.name || '').trim()
  if (!name) {
    toast('请填写食材名称')
    return
  }
  if (!newIngredient.category || !newIngredient.unit) {
    toast('请选择分类和单位')
    return
  }
  const stockQuantity = Number(newIngredient.quantity)
  if (newIngredient.addToFridge && !(stockQuantity > 0)) {
    toast('请填写大于 0 的库存数量')
    return
  }
  newSaving.value = true
  try {
    let ingredient
    if (newIngredient.addToFridge) {
      const item = await request.post('/fridge/items', {
        ingredientName: name,
        category: newIngredient.category,
        unit: newIngredient.unit,
        pantry: false,
        quantity: stockQuantity,
        expiryDate: newIngredient.expiryDate || null
      })
      ingredient = {
        id: item.ingredientId,
        name: item.name,
        category: item.category,
        unit: item.unit
      }
      stockMap.value = { ...stockMap.value, [item.ingredientId]: item }
    } else {
      ingredient = await request.post('/ingredients', {
        name,
        category: newIngredient.category,
        unit: newIngredient.unit,
        pantry: false
      })
    }
    upsertIngredient(ingredient)
    newIngredientVisible.value = false
    toggleIngredient(ingredient)
    toast('食材已加入待选')
  } catch (err) {
    handleError(err, '新增食材失败')
  } finally {
    newSaving.value = false
  }
}

async function loadIngredients() {
  const [ingredients, overview] = await Promise.all([
    request.get('/ingredients'),
    request.get('/fridge')
  ])
  allIngredients.value = ingredients || []
  const stocks = {}
  for (const item of overview.items || []) {
    stocks[item.ingredientId] = item
  }
  stockMap.value = stocks
}

async function loadCategories() {
  categories.value = await request.get('/recipe-categories')
}

async function loadRecipe() {
  if (!recipeId.value) {
    return
  }
  const detail = await request.get('/recipes/' + recipeId.value)
  nameInput.value = detail.name || ''
  form.name = nameInput.value
  form.category = detail.category || ''
  form.cookMinutes = detail.cookMinutes == null ? 30 : detail.cookMinutes
  form.baseServings = detail.baseServings || 2
  form.description = detail.description || ''
  form.imageUrl = detail.imageUrl || null
  form.steps = (detail.steps || []).map((step) => ({ content: step.content || '' }))
  const knownIds = new Set(allIngredients.value.map((item) => item.id))
  const missing = (detail.ingredients || [])
    .filter((item) => !knownIds.has(item.ingredientId))
    .filter((item, index, list) =>
      list.findIndex((row) => row.ingredientId === item.ingredientId) === index
    )
    .map((item) => ({ id: item.ingredientId, name: item.name, unit: item.unit }))
  if (missing.length) {
    allIngredients.value = allIngredients.value.concat(missing)
  }
  form.ingredients = (detail.ingredients || []).map((item) =>
    buildRow(item.ingredientId, item.quantity, item)
  )
}

async function init() {
  try {
    await store.bootstrap()
    if (!state.spaceId) {
      return
    }
    await Promise.all([loadIngredients(), loadCategories()])
    await loadRecipe()
    if (!categories.value.some((item) => item.name === form.category)) {
      form.category = categories.value.length ? categories.value[0].name : ''
    }
    uni.setNavigationBarTitle({
      title: recipeId.value ? '编辑菜品' : '添加菜品'
    })
  } catch (err) {
    handleError(err, '加载菜品失败')
  } finally {
    loading.value = false
  }
}

function normalizeName(value) {
  return String(value || '').replace(/[\u200B-\u200D\uFEFF]/g, '').trim()
}

function validate() {
  if (!normalizeName(nameInput.value)) {
    toast('请填写菜名')
    return false
  }
  if (!form.category) {
    toast('请选择分类')
    return false
  }
  const cookMinutes = Number(form.cookMinutes)
  if (!Number.isInteger(cookMinutes) || cookMinutes < 1 || cookMinutes > 240) {
    toast('烹饪时长必须在 1-240 分钟之间')
    return false
  }
  if (!form.ingredients.length) {
    toast('至少添加一种食材')
    return false
  }
  const seen = new Set()
  for (const row of form.ingredients) {
    if (!row.ingredientId || seen.has(row.ingredientId)) {
      toast('请选择有效的食材，且不能重复')
      return false
    }
    seen.add(row.ingredientId)
    const quantity = Number(row.quantity)
    if (!(quantity > 0)) {
      toast('食材数量必须大于 0')
      return false
    }
  }
  return true
}

function normalizedSteps() {
  return form.steps
    .map((step) => String(step.content || '').trim())
    .filter(Boolean)
    .map((content) => ({ content }))
}

async function save() {
  if (saving.value || uploadingCover.value || !validate()) {
    return
  }
  saving.value = true
  try {
    const payload = {
      name: normalizeName(nameInput.value),
      category: form.category,
      cookMinutes: Number(form.cookMinutes),
      baseServings: Number(form.baseServings),
      description: form.description.trim() || null,
      imageUrl: form.imageUrl || null,
      ingredients: form.ingredients.map((row) => ({
        ingredientId: row.ingredientId,
        quantity: Number(row.quantity)
      })),
      steps: normalizedSteps()
    }
    const data = recipeId.value
      ? await request.put('/recipes/' + recipeId.value, payload)
      : await request.post('/recipes', payload)
    uni.setStorageSync('eatwhat_recipes_dirty', 1)
    toast(recipeId.value ? '菜品已更新' : '菜品已创建')
    if (recipeId.value) {
      uni.setStorageSync('eatwhat_recipe_detail_dirty', 1)
      uni.navigateBack()
    } else {
      uni.redirectTo({ url: '/pages/recipe-detail/index?id=' + data.id })
    }
  } catch (err) {
    handleError(err, '保存菜品失败')
  } finally {
    saving.value = false
  }
}

function onSaveTap() {
  if (uploadingCover.value) {
    toast('封面正在上传，请稍候')
    return
  }
  if (!saving.value) {
    save()
  }
}

function goBack() {
  const pages = getCurrentPages()
  if (pages.length > 1) {
    uni.navigateBack()
  } else {
    uni.switchTab({ url: '/pages/recipes/index' })
  }
}

function goSpace() {
  uni.switchTab({ url: '/pages/space/index' })
}

onLoad((options) => {
  const id = Number(options && options.id)
  if (Number.isInteger(id) && id > 0) {
    recipeId.value = id
  }
  init()
})

</script>

<style scoped>
.edit-mode {
  font-size: 21rpx;
  color: rgba(241, 235, 220, 0.66);
}

.cover-card {
  display: flex;
  align-items: center;
  gap: 24rpx;
  background: #fffdf9;
}

.recipe-edit-page {
  overflow-x: hidden;
}

.cover-preview {
  position: relative;
  width: 150rpx;
  height: 110rpx;
  border-radius: 18rpx;
  overflow: hidden;
  flex-shrink: 0;
}

.cover-uploading {
  position: absolute;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  background: rgba(29, 49, 35, 0.62);
  color: #fffdf9;
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: Georgia, 'Times New Roman', serif;
  font-size: 26rpx;
}

.cover-actions {
  display: flex;
  align-items: center;
  gap: 18rpx;
  margin-top: 12rpx;
}

.cover-action {
  font-size: 21rpx;
  color: #5f7d64;
}

.cover-remove {
  font-size: 21rpx;
  color: #b06a5c;
}

.cover-text {
  flex: 1;
  min-width: 0;
}

.cover-title {
  font-size: 28rpx;
  font-weight: 600;
  color: #33382f;
  margin-bottom: 8rpx;
}

.field {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20rpx;
  padding: 22rpx 0;
  border-bottom: 1rpx solid #f2ecdf;
}

.field.column {
  display: block;
}

.field:last-child {
  border-bottom: none;
}

.field-label {
  width: 150rpx;
  font-size: 26rpx;
  color: #6f6f66;
  flex-shrink: 0;
}

.field.column .field-label {
  width: auto;
}

.required {
  color: #c47562;
  font-size: 24rpx;
  margin-left: 4rpx;
}

.input {
  flex: 1;
  min-width: 0;
  height: 76rpx;
  padding: 0 20rpx;
  background: #f6f2ea;
  border: 1rpx solid transparent;
  border-radius: 14rpx;
  font-size: 27rpx;
  color: #2f332f;
  text-align: left;
  transition: border-color 0.2s ease, background 0.2s ease;
}

.input:focus {
  background: #fffdf9;
  border-color: #b7c9b9;
}

.field.column .input {
  width: 100%;
  margin-top: 16rpx;
  text-align: left;
}

.input.small {
  width: 140rpx;
  flex: none;
  text-align: center;
}

.inline-input {
  display: flex;
  align-items: center;
  gap: 12rpx;
}

.unit {
  font-size: 24rpx;
  color: #9a9a8f;
  flex-shrink: 0;
}

.textarea {
  width: 100%;
  height: 160rpx;
  margin-top: 16rpx;
  padding: 18rpx 20rpx;
  background: #f6f2ea;
  border: 1rpx solid transparent;
  border-radius: 14rpx;
  font-size: 26rpx;
  color: #2f332f;
  box-sizing: border-box;
  transition: border-color 0.2s ease, background 0.2s ease;
}

.textarea:focus {
  background: #fffdf9;
  border-color: #b7c9b9;
}

.cat-row {
  display: flex;
  flex-wrap: wrap;
  gap: 14rpx;
  margin-top: 16rpx;
}

.cat-chip {
  padding: 10rpx 24rpx;
  border-radius: 999rpx;
  background: #f6f2ea;
  color: #6f6f66;
  font-size: 24rpx;
  border: 1rpx solid transparent;
}

.cat-chip.active {
  background: #e7efe6;
  border-color: #b7c9b9;
  color: #4f7355;
  font-weight: 600;
}

.ingredients-head {
  margin-bottom: 8rpx;
}

.add-ingredient {
  color: #6f8f74;
  font-size: 24rpx;
  font-weight: 600;
}

.ingredient-empty {
  margin-top: 12rpx;
  padding: 34rpx 24rpx;
  border: 2rpx dashed #d8d0c0;
  border-radius: 18rpx;
  background: #fbf8f1;
  text-align: center;
}

.ingredient-empty-plus {
  width: 64rpx;
  height: 64rpx;
  line-height: 60rpx;
  margin: 0 auto 14rpx;
  border-radius: 50%;
  background: #e7efe6;
  color: #5f7d64;
  font-size: 40rpx;
  font-weight: 300;
}

.ingredient-empty-title {
  font-size: 28rpx;
  font-weight: 600;
  color: #4f554d;
  margin-bottom: 8rpx;
}

.ingredient-row {
  display: flex;
  align-items: center;
  gap: 12rpx;
  padding: 18rpx 0;
  border-bottom: 1rpx solid #f2ecdf;
}

.ingredient-row:last-of-type {
  border-bottom: none;
}

.ingredient-select {
  flex: 1;
  min-width: 0;
  height: 72rpx;
  padding: 8rpx 16rpx;
  border-radius: 12rpx;
  background: #f6f2ea;
  display: flex;
  align-items: center;
  justify-content: space-between;
  box-sizing: border-box;
}

.ingredient-select-main {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2rpx;
}

.picker-name {
  font-size: 25rpx;
  color: #33382f;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.picker-name.placeholder {
  color: #b0aa9c;
}

.ingredient-source {
  font-size: 17rpx;
  color: #a09a8b;
  line-height: 1.2;
}

.ingredient-source.stocked {
  color: #6f8f74;
}

.picker-arrow {
  color: #a4a499;
  font-size: 30rpx;
  margin-left: 10rpx;
  line-height: 1;
}

.qty-input {
  width: 110rpx;
  height: 64rpx;
  padding: 0 12rpx;
  border-radius: 12rpx;
  background: #f6f2ea;
  font-size: 25rpx;
  text-align: center;
}

.remove-btn {
  font-size: 22rpx;
  color: #b06a5c;
  padding: 8rpx;
}

.ingredient-tip {
  margin-top: 18rpx;
  font-size: 22rpx;
  color: #a4a499;
  line-height: 1.6;
}

.steps-head {
  margin-bottom: 8rpx;
}

.add-step {
  font-size: 23rpx;
  color: #5f7d63;
  font-weight: 600;
  padding: 8rpx 0 8rpx 14rpx;
}

.step-empty {
  margin-top: 18rpx;
  padding: 34rpx 24rpx;
  border: 1rpx dashed #d9d0bf;
  border-radius: 18rpx;
  text-align: center;
  background: #fbf8f1;
}

.step-empty-plus {
  color: #8aa18b;
  font-size: 42rpx;
  line-height: 1;
}

.step-empty-title {
  margin-top: 8rpx;
  font-size: 27rpx;
  font-weight: 600;
  color: #4f6553;
}

.step-empty .muted {
  margin-top: 6rpx;
  display: block;
}

.step-row {
  display: flex;
  align-items: flex-start;
  gap: 12rpx;
  padding: 18rpx 0;
  border-bottom: 1rpx solid #f0e9dc;
}

.step-row:last-of-type {
  border-bottom: none;
}

.step-index {
  flex: 0 0 44rpx;
  width: 44rpx;
  height: 44rpx;
  margin-top: 8rpx;
  border-radius: 50%;
  background: #e8f0e9;
  color: #47624d;
  font-size: 22rpx;
  font-weight: 700;
  line-height: 44rpx;
  text-align: center;
}

.step-input {
  flex: 1;
  min-width: 0;
  min-height: 76rpx;
  padding: 14rpx 16rpx;
  border: 1rpx solid #e8dfd0;
  border-radius: 14rpx;
  background: #fbf8f1;
  color: #303b32;
  font-size: 26rpx;
  line-height: 1.55;
  box-sizing: border-box;
}

.step-remove {
  flex: 0 0 auto;
  padding: 16rpx 2rpx 8rpx 8rpx;
  color: #b06a5c;
  font-size: 21rpx;
}

.add-step-line {
  margin-top: 8rpx;
  padding: 18rpx 0 4rpx;
  text-align: center;
  color: #5f7d63;
  font-size: 24rpx;
  font-weight: 600;
}

.bar-btn {
  flex: 1;
  min-width: 0;
}

.bar-button {
  height: 88rpx;
  line-height: 88rpx;
  text-align: center;
  border-radius: 14rpx;
  font-size: 28rpx;
  font-weight: 600;
  transition: opacity 0.15s ease, transform 0.15s ease;
}

.bar-button.ghost {
  background: #fffdf9;
  border: 1rpx solid #d9d2c4;
  color: #4f554d;
}

.bar-button.primary {
  background: #6f8f74;
  color: #fffdf9;
  box-shadow: 0 8rpx 18rpx rgba(95, 125, 100, 0.2);
}

.bar-button.disabled {
  opacity: 0.55;
  box-shadow: none;
}

.bar-button-hover {
  opacity: 0.84;
  transform: translateY(1rpx);
}

.sheet-mask {
  position: fixed;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  z-index: 200;
  background: rgba(27, 36, 29, 0.42);
  display: flex;
  align-items: flex-end;
}

.sheet-panel {
  width: 100%;
  max-height: 84vh;
  padding: 14rpx 28rpx calc(20rpx + env(safe-area-inset-bottom));
  border-radius: 32rpx 32rpx 0 0;
  background: #fbf8f1;
  box-sizing: border-box;
  box-shadow: 0 -20rpx 50rpx rgba(30, 40, 30, 0.12);
}

.sheet-grip {
  width: 64rpx;
  height: 6rpx;
  margin: 0 auto 20rpx;
  border-radius: 999rpx;
  background: #d8d0c0;
}

.sheet-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20rpx;
}

.sheet-title {
  font-size: 34rpx;
  font-weight: 700;
  color: #2e352e;
}

.sheet-subtitle {
  margin-top: 6rpx;
  font-size: 21rpx;
  color: #9a9588;
}

.sheet-close {
  width: 54rpx;
  height: 54rpx;
  line-height: 50rpx;
  text-align: center;
  border-radius: 50%;
  background: #f0eadf;
  color: #7e7869;
  font-size: 34rpx;
  flex-shrink: 0;
}

.sheet-search {
  display: flex;
  align-items: center;
  gap: 10rpx;
  height: 72rpx;
  margin-top: 22rpx;
  padding: 0 18rpx;
  border-radius: 14rpx;
  background: #f1ebe0;
  border: 1rpx solid rgba(125, 105, 70, 0.08);
}

.sheet-search-icon {
  color: #a39b8a;
  font-size: 30rpx;
}

.sheet-search-input {
  flex: 1;
  min-width: 0;
  font-size: 25rpx;
  color: #343a32;
}

.sheet-list {
  height: 480rpx;
  margin-top: 14rpx;
}

.sheet-ingredient {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14rpx;
  padding: 20rpx 4rpx;
  border-bottom: 1rpx solid #ece4d6;
}

.sheet-ingredient.selected {
  background: #f4f7ef;
}

.sheet-check {
  width: 34rpx;
  height: 34rpx;
  line-height: 32rpx;
  flex-shrink: 0;
  text-align: center;
  border-radius: 50%;
  border: 1rpx solid #cfc6b6;
  background: #fffdf9;
  color: #fffdf9;
  font-size: 20rpx;
  box-sizing: border-box;
}

.sheet-check.checked {
  border-color: #6f8f74;
  background: #6f8f74;
}

.sheet-ingredient-hover {
  opacity: 0.72;
}

.sheet-ingredient-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4rpx;
}

.sheet-ingredient-name {
  font-size: 29rpx;
  font-weight: 600;
  color: #343a32;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sheet-ingredient-meta {
  font-size: 20rpx;
  color: #9b9586;
}

.sheet-stock {
  flex-shrink: 0;
  padding: 6rpx 12rpx;
  border-radius: 8rpx;
  font-size: 19rpx;
  color: #5b795f;
  background: #e9f0e2;
}

.sheet-library {
  flex-shrink: 0;
  font-size: 19rpx;
  color: #aaa294;
}

.sheet-empty {
  padding: 80rpx 20rpx;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8rpx;
  font-size: 25rpx;
  color: #8f8a7e;
}

.sheet-empty-sub {
  font-size: 21rpx;
  color: #b1a99a;
}

.sheet-footer {
  height: 88rpx;
  margin-top: 10rpx;
  border-radius: 14rpx;
  border: 1rpx dashed #c9beaa;
  background: #f8f1e5;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10rpx;
  font-size: 24rpx;
  color: #5f735f;
  font-weight: 600;
}

.sheet-footer-hover {
  background: #f1e8d9;
}

.sheet-footer-plus {
  font-size: 30rpx;
  font-weight: 300;
}

.sheet-confirm {
  height: 84rpx;
  line-height: 84rpx;
  margin-top: 14rpx;
  border-radius: 14rpx;
  background: #6f8f74;
  color: #fffdf9;
  text-align: center;
  font-size: 27rpx;
  font-weight: 600;
  box-shadow: 0 8rpx 18rpx rgba(95, 125, 100, 0.2);
}

.sheet-confirm.disabled {
  opacity: 0.45;
  box-shadow: none;
}

.sheet-confirm-hover {
  opacity: 0.85;
}

.modal-mask {
  position: fixed;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  z-index: 300;
  padding: 40rpx 28rpx;
  background: rgba(27, 36, 29, 0.5);
  display: flex;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
}

.modal-panel {
  width: 100%;
  max-height: 88vh;
  overflow-y: auto;
  padding: 28rpx;
  border-radius: 28rpx;
  background: #fdfaf3;
  box-sizing: border-box;
  box-shadow: 0 24rpx 60rpx rgba(27, 36, 29, 0.2);
}

.modal-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 18rpx;
}

.modal-title {
  font-size: 34rpx;
  font-weight: 700;
  color: #2e352e;
}

.modal-subtitle {
  margin-top: 6rpx;
  font-size: 21rpx;
  color: #9a9588;
}

.new-field {
  margin-top: 22rpx;
}

.new-field.half {
  flex: 1;
  min-width: 0;
}

.new-label {
  display: block;
  margin-bottom: 8rpx;
  font-size: 21rpx;
  color: #8d887b;
}

.new-input {
  width: 100%;
  height: 68rpx;
  padding: 0 16rpx;
  border-radius: 12rpx;
  background: #f3ede2;
  border: 1rpx solid transparent;
  font-size: 25rpx;
  color: #343a32;
  box-sizing: border-box;
}

.new-grid {
  display: flex;
  gap: 16rpx;
}

.new-picker {
  height: 68rpx;
  line-height: 68rpx;
  padding: 0 16rpx;
  border-radius: 12rpx;
  background: #f3ede2;
  font-size: 25rpx;
  color: #343a32;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.new-picker text {
  color: #a49d8e;
  font-size: 28rpx;
}

.new-toggle {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20rpx;
  margin-top: 26rpx;
  padding: 18rpx 0;
  border-top: 1rpx solid #ece4d6;
  border-bottom: 1rpx solid #ece4d6;
}

.new-toggle-title {
  font-size: 26rpx;
  font-weight: 600;
  color: #3f473e;
}

.new-toggle-desc {
  margin-top: 5rpx;
  font-size: 20rpx;
  color: #a29c8d;
}

.new-stock-row {
  display: flex;
  align-items: center;
  gap: 12rpx;
}

.new-stock-row .new-input {
  flex: 1;
}

.modal-actions {
  display: flex;
  gap: 16rpx;
  margin-top: 30rpx;
}

.modal-btn {
  flex: 1;
  height: 80rpx;
  line-height: 80rpx;
  border-radius: 14rpx;
  text-align: center;
  font-size: 26rpx;
  font-weight: 600;
}

.modal-btn.ghost {
  background: #f3ede2;
  color: #6f6a5e;
}

.modal-btn.primary {
  background: #6f8f74;
  color: #fffdf9;
  box-shadow: 0 8rpx 18rpx rgba(95, 125, 100, 0.2);
}

.modal-btn.disabled {
  opacity: 0.55;
}

</style>
