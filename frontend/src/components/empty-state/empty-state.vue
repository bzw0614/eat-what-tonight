<template>
  <view class="empty-state">
    <view class="empty-art">
      <view class="plate"></view>
      <view class="leaf leaf-one"></view>
      <view class="leaf leaf-two"></view>
    </view>
    <view class="empty-title">{{ title }}</view>
    <view v-if="description" class="empty-desc">{{ description }}</view>
    <t-button v-if="actionText" theme="primary" size="small" @click="$emit('action')">
      {{ actionText }}
    </t-button>
  </view>
</template>

<script setup>
defineProps({
  title: { type: String, default: '这里还空着' },
  description: { type: String, default: '' },
  actionText: { type: String, default: '' }
})

defineEmits(['action'])
</script>

<style scoped>
.empty-state {
  width: 100%;
  max-width: 100%;
  box-sizing: border-box;
  padding: 56rpx 34rpx 52rpx;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  background: #fffdf9;
  border: 1rpx solid #ebe3d5;
  border-radius: 28rpx;
  box-shadow: 0 10rpx 28rpx rgba(74, 65, 50, 0.045);
}

.empty-art {
  position: relative;
  width: 150rpx;
  height: 120rpx;
  margin-bottom: 24rpx;
}

.plate {
  position: absolute;
  left: 12rpx;
  bottom: 4rpx;
  width: 126rpx;
  height: 58rpx;
  border: 3rpx solid #cbd8c8;
  border-top: none;
  border-radius: 0 0 80rpx 80rpx;
  background: #f4f8f2;
}

.plate::after {
  content: '';
  position: absolute;
  left: -14rpx;
  top: -4rpx;
  width: 154rpx;
  height: 3rpx;
  border-radius: 3rpx;
  background: #cbd8c8;
}

.leaf {
  position: absolute;
  width: 30rpx;
  height: 16rpx;
  border-radius: 30rpx 2rpx 30rpx 2rpx;
  background: #a9c0aa;
}

.leaf-one {
  left: 42rpx;
  top: 20rpx;
  transform: rotate(-24deg);
}

.leaf-two {
  left: 82rpx;
  top: 8rpx;
  transform: rotate(28deg);
  background: #c9b98d;
}

.empty-title {
  width: 100%;
  font-size: 31rpx;
  font-weight: 700;
  color: #29312b;
}

.empty-desc {
  width: 100%;
  max-width: 560rpx;
  margin: 12rpx 0 28rpx;
  font-size: 24rpx;
  color: #928e82;
  line-height: 1.7;
  word-break: break-word;
}
</style>
