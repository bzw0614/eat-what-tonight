<script>
import { useUserStore } from './store/user'

export default {
  onLaunch() {
    useUserStore()
      .bootstrap()
      .catch(() => {
        // 页面 onShow 会再次尝试，这里不打断启动
      })
  }
}
</script>

<style>
@import './styles/theme.css';

page {
  background: #f4efe5;
  color: #29312b;
  font-size: 28rpx;
  font-family: -apple-system, BlinkMacSystemFont, 'PingFang SC', 'Microsoft YaHei', sans-serif;
  line-height: 1.5;
}

view,
text,
image,
button,
input,
textarea {
  box-sizing: border-box;
}

.page {
  padding: 20rpx 26rpx 180rpx;
}

.card {
  background: #fffdf9;
  border: 1rpx solid #ebe3d5;
  border-radius: 28rpx;
  padding: 28rpx;
  margin-bottom: 22rpx;
  box-shadow: 0 10rpx 28rpx rgba(74, 65, 50, 0.045);
}

.page-hero {
  position: relative;
  overflow: hidden;
  margin: 4rpx 0 24rpx;
  padding: 30rpx;
  border-radius: 32rpx;
  color: #f8f4e9;
  background:
    radial-gradient(circle at 92% 8%, rgba(190, 215, 176, 0.24), rgba(190, 215, 176, 0) 42%),
    linear-gradient(145deg, #1e3528 0%, #2b4935 62%, #385b42 100%);
  box-shadow: 0 18rpx 40rpx rgba(30, 52, 39, 0.18);
}

.page-hero__top {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
}

.page-hero__eyebrow {
  font-size: 18rpx;
  letter-spacing: 5rpx;
  color: rgba(241, 235, 220, 0.46);
}

.page-hero__title {
  position: relative;
  z-index: 1;
  margin-top: 22rpx;
  font-size: 48rpx;
  line-height: 1.2;
  font-weight: 700;
  letter-spacing: -1rpx;
  color: #fbf7ec;
}

.page-hero__desc {
  position: relative;
  z-index: 1;
  margin-top: 12rpx;
  font-size: 24rpx;
  line-height: 1.65;
  color: rgba(241, 235, 220, 0.68);
}

.page-hero__meta {
  position: relative;
  z-index: 1;
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
  margin-top: 24rpx;
  padding-top: 20rpx;
  border-top: 1rpx solid rgba(241, 235, 220, 0.12);
}

.hero-pill {
  padding: 8rpx 18rpx;
  border-radius: 999rpx;
  font-size: 21rpx;
  color: rgba(241, 235, 220, 0.72);
  background: rgba(255, 253, 249, 0.08);
  border: 1rpx solid rgba(255, 253, 249, 0.1);
}

.hero-pill.strong {
  color: #29412f;
  background: #dce9d3;
  border-color: #dce9d3;
  font-weight: 600;
}

.page-hero .hero-btn {
  padding: 12rpx 24rpx;
  border-radius: 999rpx;
  background: #dce9d3;
  color: #29412f;
  font-size: 23rpx;
  font-weight: 600;
}

.page-intro {
  padding: 10rpx 6rpx 24rpx;
}

.page-intro__eyebrow {
  font-size: 17rpx;
  letter-spacing: 4rpx;
  color: #a29c8d;
}

.page-intro__title {
  margin-top: 8rpx;
  font-size: 42rpx;
  line-height: 1.25;
  font-weight: 700;
  letter-spacing: -1rpx;
  color: #29312b;
}

.page-intro__desc {
  margin-top: 10rpx;
  font-size: 24rpx;
  line-height: 1.65;
  color: #8d897d;
}

.page-note {
  margin: 38rpx 4rpx 0;
  padding: 26rpx 4rpx 8rpx;
  display: flex;
  flex-direction: column;
  gap: 6rpx;
}

.page-note-rule {
  width: 42rpx;
  height: 3rpx;
  margin-bottom: 12rpx;
  border-radius: 4rpx;
  background: #b5c6ad;
}

.page-note-kicker {
  font-size: 16rpx;
  letter-spacing: 3rpx;
  color: #a6a092;
}

.page-note-text {
  margin-top: 4rpx;
  font-family: Georgia, 'Times New Roman', 'Songti SC', serif;
  font-size: 28rpx;
  color: #5f6f5d;
}

.row {
  display: flex;
  align-items: center;
}

.between {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.muted {
  color: #8d897d;
  font-size: 24rpx;
}

.title {
  font-size: 36rpx;
  font-weight: 700;
  letter-spacing: -0.5rpx;
  color: #29312b;
}

.subtitle {
  font-size: 26rpx;
  color: #6f6f66;
}

.section-title {
  font-size: 29rpx;
  font-weight: 700;
  margin: 6rpx 0 20rpx;
  display: flex;
  align-items: center;
  gap: 10rpx;
}

.section-title::before {
  content: '';
  width: 6rpx;
  height: 24rpx;
  border-radius: 6rpx;
  background: #294634;
}

.tag-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
}

.bottom-bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  padding: 18rpx 26rpx calc(18rpx + env(safe-area-inset-bottom));
  background: rgba(255, 253, 249, 0.97);
  border-top: 1rpx solid #e9e1d3;
  display: flex;
  align-items: center;
  gap: 18rpx;
  z-index: 20;
  box-shadow: 0 -12rpx 32rpx rgba(74, 65, 50, 0.05);
}

.bottom-bar .grow {
  flex: 1;
}

.bottom-action {
  flex: 1;
  min-width: 0;
  height: 80rpx;
  line-height: 80rpx;
  padding: 0 26rpx;
  border-radius: 18rpx;
  text-align: center;
  font-size: 27rpx;
  font-weight: 600;
  box-sizing: border-box;
  transition: opacity 0.15s ease, transform 0.15s ease;
}

.bottom-action.primary {
  background: #294634;
  color: #fffdf9;
  box-shadow: 0 10rpx 22rpx rgba(41, 70, 52, 0.2);
}

.bottom-action.ghost {
  background: #fffdf9;
  border: 1rpx solid #d9d2c4;
  color: #4f554d;
}

.bottom-action.disabled {
  opacity: 0.55;
  box-shadow: none;
}

.bottom-action.small {
  flex: none;
  height: 64rpx;
  line-height: 64rpx;
  padding: 0 24rpx;
  font-size: 24rpx;
}

.bottom-action-hover {
  opacity: 0.84;
  transform: translateY(1rpx);
}

.recipe-grid {
  display: flex;
  flex-wrap: wrap;
  margin: 0 -10rpx;
}

.recipe-grid .grid-item {
  width: 50%;
  padding: 0 10rpx 20rpx;
  box-sizing: border-box;
  min-width: 0;
}

.divider {
  height: 1rpx;
  background: #eee7da;
  margin: 20rpx 0;
}

.empty-tip {
  text-align: center;
  color: #9a9a8f;
  padding: 60rpx 20rpx;
  font-size: 26rpx;
}

.fade-in {
  animation: fade-in 0.25s ease;
}

@keyframes fade-in {
  from {
    opacity: 0;
    transform: translateY(8rpx);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
</style>
