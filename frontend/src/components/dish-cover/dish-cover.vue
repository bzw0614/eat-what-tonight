<template>
  <view class="dish-cover">
    <image
      v-if="showImage"
      class="dish-cover__image"
      :src="imageSrc"
      :mode="mode"
      lazy-load
      @error="onImageError"
    />
    <view
      v-else
      class="dish-cover__fallback"
      :style="{ backgroundColor: tone.background }"
    >
      <text
        class="dish-cover__char"
        :style="{ color: tone.color, fontSize: size }"
      >
        {{ initial }}
      </text>
    </view>
  </view>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import config from '../../config'

/**
 * 菜品封面：有图片时显示图片，没有图片或加载失败时显示菜名首字。
 * 后续接入图片上传后，只要把 imageUrl 传给 src 即可，无需改页面。
 */
const props = defineProps({
  src: { type: String, default: '' },
  name: { type: String, default: '' },
  mode: { type: String, default: 'aspectFill' },
  size: { type: String, default: '56rpx' }
})

const failed = ref(false)

watch(
  () => props.src,
  () => {
    failed.value = false
  }
)

const imageSrc = computed(() => {
  const value = (props.src || '').trim()
  if (value.startsWith('/uploads/')) {
    return config.ASSET_BASE_URL + value
  }
  return value
})
const showImage = computed(() => !!imageSrc.value && !failed.value)
const initial = computed(() => {
  const text = (props.name || '').trim()
  return text ? Array.from(text)[0] : '菜'
})

const PALETTE = [
  { background: '#E8D3B9', color: '#6B4E32' },
  { background: '#DCC5BA', color: '#6A4740' },
  { background: '#CFDEC3', color: '#4E6547' },
  { background: '#E5D7AF', color: '#6D5A2E' },
  { background: '#D8C9D2', color: '#5D4A57' },
  { background: '#C9D6D9', color: '#3F5C63' }
]

const tone = computed(() => {
  let sum = 0
  for (const char of initial.value) {
    sum += char.codePointAt(0) || 0
  }
  return PALETTE[sum % PALETTE.length]
})

function onImageError() {
  failed.value = true
}
</script>

<style scoped>
.dish-cover {
  width: 100%;
  height: 100%;
  overflow: hidden;
  background: #efe8db;
}

.dish-cover__image {
  display: block;
  width: 100%;
  height: 100%;
}

.dish-cover__fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}

.dish-cover__char {
  font-weight: 700;
  line-height: 1;
}
</style>
