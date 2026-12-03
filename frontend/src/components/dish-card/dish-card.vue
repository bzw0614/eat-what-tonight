<template>
  <!-- 不要使用 tap 作为自定义事件名：小程序中原生 tap 冒泡会与自定义事件同名 -->
  <view class="recipe-card" :class="{ selected }" @tap="$emit('open', recipe)">
    <view class="thumb">
      <DishCover :src="recipe.imageUrl" :name="recipe.name" />
      <view class="cat-pill">{{ categoryText }}</view>
      <view v-if="recipe.cookMinutes" class="time-tag">{{ recipe.cookMinutes }} 分钟</view>
    </view>
    <view class="body">
      <view class="name">{{ recipe.name }}</view>
      <view class="meta">
        <text v-if="recipe.baseServings">{{ recipe.baseServings }} 人份</text>
        <text v-else>私房菜</text>
        <text v-if="recipe.status === 'DISABLED'" class="badge off">已停用</text>
      </view>
      <view class="footer">
        <text class="count">{{ countText }}</text>
        <view
          v-if="canAdd"
          class="add-btn"
          :class="{ on: selected }"
          @tap.stop="onAdd"
        >
          {{ addText }}
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed } from 'vue'
import DishCover from '../dish-cover/dish-cover.vue'

const props = defineProps({
  recipe: { type: Object, required: true },
  selected: { type: Boolean, default: false },
  showAdd: { type: Boolean, default: true }
})

const emit = defineEmits(['open', 'add'])

const categoryText = computed(() => props.recipe.category || '其他')
const canAdd = computed(() => Boolean(props.showAdd && props.recipe.status !== 'DISABLED'))
const addText = computed(() => (props.selected ? '已选' : '+ 加入'))
const countText = computed(() => {
  const raw = props.recipe.ingredientCount
  if (typeof raw === 'number' && Number.isFinite(raw) && raw >= 0) {
    return raw + ' 种食材'
  }
  if (typeof raw === 'string' && raw.trim() !== '') {
    const parsed = Number(raw)
    if (Number.isFinite(parsed) && parsed >= 0) {
      return parsed + ' 种食材'
    }
  }
  // 兼容历史脏数据把数量写成 boolean 的情况；有配方数组时直接按数组长度展示
  if (Array.isArray(props.recipe.ingredients)) {
    return props.recipe.ingredients.length + ' 种食材'
  }
  return '食材'
})

function onAdd() {
  emit('add', props.recipe)
}
</script>

<style scoped>
.recipe-card {
  background: #fffdf9;
  border-radius: 26rpx;
  overflow: hidden;
  border: 1rpx solid #ebe3d5;
  box-shadow: 0 10rpx 26rpx rgba(74, 65, 50, 0.045);
}

.recipe-card.selected {
  border-color: #294634;
  box-shadow: 0 12rpx 30rpx rgba(41, 70, 52, 0.14);
}

.thumb {
  position: relative;
  width: 100%;
  height: 210rpx;
  background: #efe8db;
  overflow: hidden;
}

.cat-pill {
  position: absolute;
  left: 12rpx;
  top: 12rpx;
  padding: 4rpx 12rpx;
  border-radius: 999rpx;
  background: rgba(255, 253, 249, 0.82);
  color: #4f5c4f;
  font-size: 18rpx;
  backdrop-filter: blur(4rpx);
}

.time-tag {
  position: absolute;
  right: 12rpx;
  bottom: 12rpx;
  padding: 4rpx 13rpx;
  border-radius: 999rpx;
  background: rgba(30, 45, 34, 0.66);
  color: #fffdf9;
  font-size: 19rpx;
}

.body {
  padding: 18rpx 18rpx 18rpx;
}

.name {
  font-size: 30rpx;
  font-weight: 700;
  color: #29312b;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  letter-spacing: -0.5rpx;
}

.meta {
  margin-top: 6rpx;
  font-size: 21rpx;
  color: #8d897d;
}

.badge {
  margin-left: 8rpx;
  padding: 2rpx 10rpx;
  border-radius: 999rpx;
  font-size: 18rpx;
}

.badge.off {
  background: #f1ece2;
  color: #9a9a8f;
}

.footer {
  margin-top: 15rpx;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.count {
  font-size: 21rpx;
  color: #9a9588;
  letter-spacing: 0;
}

.add-btn {
  padding: 6rpx 17rpx;
  border-radius: 999rpx;
  background: #e4eee5;
  color: #3f5f46;
  font-size: 21rpx;
  font-weight: 600;
}

.add-btn.on {
  background: #294634;
  color: #fffdf9;
}
</style>
