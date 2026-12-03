<template>
  <view class="page category-page">
    <view class="page-intro">
      <text class="page-intro__eyebrow">KITCHEN SETUP</text>
      <view class="page-intro__title">整理你们的菜谱分类</view>
      <view class="page-intro__desc">分类只属于你们的小家，删除前需要先清空该分类下的菜品。</view>
    </view>

    <view class="card">
      <view class="section-title">现有分类</view>
      <view v-if="loading" class="empty-tip">正在加载…</view>
      <view v-else-if="!categories.length" class="empty-tip">还没有分类</view>
      <view v-for="cat in categories" :key="cat.id" class="category-row">
        <view class="category-name">{{ cat.name }}</view>
        <view class="delete-btn" hover-class="delete-hover" @tap="remove(cat)">删除</view>
      </view>
    </view>

    <view class="card">
      <view class="section-title">新增分类</view>
      <view class="add-row">
        <input
          v-model="name"
          class="name-input"
          maxlength="8"
          placeholder="例如：烘焙、下饭菜"
          @confirm="add"
        />
        <view class="add-btn" hover-class="add-hover" @tap="add">添加</view>
      </view>
      <view class="tip">分类名称 1–8 个字；至少保留一个分类。</view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import request from '../../utils/request'
import { useUserStore } from '../../store/user'
import { confirm, handleError, toast } from '../../utils/feedback'

const store = useUserStore()
const state = store.state

const categories = ref([])
const name = ref('')
const loading = ref(true)
const saving = ref(false)

async function load() {
  try {
    await store.bootstrap()
    if (!state.spaceId) {
      categories.value = []
      return
    }
    categories.value = await request.get('/recipe-categories')
  } catch (err) {
    handleError(err, '加载分类失败')
  } finally {
    loading.value = false
  }
}

function markRecipesDirty() {
  uni.setStorageSync('eatwhat_recipes_dirty', 1)
}

async function add() {
  if (saving.value) {
    return
  }
  const value = name.value.trim()
  if (!value) {
    toast('请输入分类名称')
    return
  }
  saving.value = true
  try {
    await request.post('/recipe-categories', { name: value })
    name.value = ''
    await load()
    markRecipesDirty()
    toast('分类已添加')
  } catch (err) {
    handleError(err, '添加分类失败')
  } finally {
    saving.value = false
  }
}

async function remove(category) {
  if (saving.value) {
    return
  }
  const ok = await confirm('确定删除「' + category.name + '」分类？')
  if (!ok) {
    return
  }
  saving.value = true
  try {
    await request.del('/recipe-categories/' + category.id)
    await load()
    markRecipesDirty()
    toast('分类已删除')
  } catch (err) {
    handleError(err, '删除分类失败')
  } finally {
    saving.value = false
  }
}

onShow(() => {
  load()
})
</script>

<style scoped>
.category-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 24rpx 0;
  border-bottom: 1rpx solid #f2ecdf;
}

.category-row:last-of-type {
  border-bottom: none;
}

.category-name {
  font-size: 28rpx;
  color: #33382f;
}

.delete-btn {
  padding: 6rpx 20rpx;
  border-radius: 999rpx;
  border: 1rpx solid #e5c4bc;
  color: #b06a5c;
  font-size: 23rpx;
}

.delete-hover {
  opacity: 0.65;
}

.add-row {
  display: flex;
  align-items: center;
  gap: 16rpx;
  margin-top: 18rpx;
}

.name-input {
  flex: 1;
  min-width: 0;
  height: 76rpx;
  padding: 0 20rpx;
  border-radius: 14rpx;
  background: #f6f2ea;
  font-size: 26rpx;
  color: #2f332f;
}

.add-btn {
  flex-shrink: 0;
  height: 76rpx;
  line-height: 76rpx;
  padding: 0 30rpx;
  border-radius: 14rpx;
  background: #6f8f74;
  color: #fffdf9;
  font-size: 26rpx;
  font-weight: 600;
}

.add-hover {
  opacity: 0.82;
}

.tip {
  margin-top: 18rpx;
  font-size: 22rpx;
  color: #8a8a7e;
  line-height: 1.6;
}
</style>
