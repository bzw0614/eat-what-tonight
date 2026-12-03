<template>
  <view class="page space-page">
    <template v-if="space">
      <view class="page-hero space-hero">
        <view class="page-hero__top">
          <text class="page-hero__eyebrow">OUR HOME</text>
          <text class="space-role">{{ roleText }}</text>
        </view>
        <view class="page-hero__title">{{ space.name }}</view>
        <view class="page-hero__desc">{{ space.memberCount }} / {{ space.maxMembers }} 位成员，一起决定今晚吃什么。</view>

        <view class="invite-box">
          <view class="invite-left">
            <text class="invite-label">邀请码</text>
            <text class="invite-code">{{ space.inviteCode }}</text>
          </view>
          <view class="copy-btn" hover-class="copy-btn-hover" @tap="copyCode">复制</view>
        </view>
        <view class="invite-tip">把邀请码发给 TA，对方在「我们」页面输入即可加入</view>
      </view>

      <view class="card profile-card">
        <view class="section-title">我的资料</view>
        <view class="profile-desc">选择微信头像和昵称，加入空间后对方才能看到你。</view>
        <view class="profile-row">
          <button class="avatar-picker" open-type="chooseAvatar" @chooseavatar="onChooseAvatar">
            <image
              v-if="avatarPreview"
              class="profile-avatar"
              :src="avatarSrc(avatarPreview)"
              mode="aspectFill"
            />
            <view v-else class="profile-avatar profile-avatar--empty">头像</view>
          </button>
          <input
            v-model="nicknameDraft"
            class="profile-input"
            type="nickname"
            maxlength="32"
            placeholder="微信昵称"
          />
        </view>
        <view class="space-action outline" :class="{ disabled: saving }" @tap="saveProfile">
          {{ saving ? '保存中…' : '保存资料' }}
        </view>
      </view>

      <view class="card">
        <view class="section-title">成员</view>
        <view v-for="member in space.members" :key="member.userId" class="member-row">
          <image
            v-if="member.avatarUrl"
            class="avatar"
            :src="avatarSrc(member.avatarUrl)"
            mode="aspectFill"
          />
          <view v-else class="avatar avatar-text">{{ avatarLetter(member) }}</view>
          <view class="member-info">
            <view class="member-name">{{ memberName(member) }}</view>
            <view class="member-role">{{ MEMBER_ROLE_TEXT[member.memberRole] || '成员' }}</view>
          </view>
          <t-tag
            v-if="member.userId === state.user.id"
            theme="success"
            variant="light"
            size="small"
          >
            我
          </t-tag>
          <view
            v-else-if="state.memberRole === 'CREATOR'"
            class="member-remove"
            hover-class="member-remove-hover"
            @tap="removeMember(member)"
          >移除</view>
        </view>
      </view>

      <view class="card menu-card">
        <t-cell-group>
          <t-cell title="爱的小金库" arrow @click="goWallet" />
          <t-cell title="最近晚餐" arrow @click="goHistory" />
          <t-cell title="刷新空间状态" arrow @click="refresh" />
        </t-cell-group>
      </view>

      <view class="card danger-card">
        <view class="space-action danger" :class="{ disabled: leaving }" @tap="leaveSpace">
          {{ leaving ? '退出中…' : '退出空间' }}
        </view>
        <view class="danger-tip">
          退出后你将失去这个空间的访问权限；如果你是最后一名成员，空间与全部数据会被删除，且不可恢复。
        </view>
      </view>
    </template>

    <template v-else>
      <view class="page-intro">
        <text class="page-intro__eyebrow">YOUR HOME</text>
        <view class="page-intro__title">先创建你们的小家</view>
        <view class="page-intro__desc">一个空间最多两个人，菜单和清单实时共享。</view>
      </view>

      <view class="card profile-card">
        <view class="section-title">我的资料</view>
        <view class="profile-desc">创建或加入前，先选择微信头像并填写昵称。</view>
        <view class="profile-row">
          <button class="avatar-picker" open-type="chooseAvatar" @chooseavatar="onChooseAvatar">
            <image
              v-if="avatarPreview"
              class="profile-avatar"
              :src="avatarSrc(avatarPreview)"
              mode="aspectFill"
            />
            <view v-else class="profile-avatar profile-avatar--empty">头像</view>
          </button>
          <input
            v-model="nicknameDraft"
            class="profile-input"
            type="nickname"
            maxlength="32"
            placeholder="微信昵称"
          />
        </view>
        <view class="space-action outline" :class="{ disabled: saving }" @tap="saveProfile">
          {{ saving ? '保存中…' : '保存资料' }}
        </view>
      </view>

      <view class="card">
        <view class="section-title">创建空间</view>
        <input
          v-model="spaceName"
          class="input"
          maxlength="20"
          placeholder="给空间起个名字（可选）"
        />
        <view class="space-action primary" :class="{ disabled: creating }" @tap="createSpace">
          {{ creating ? '创建中…' : '创建我们的小家' }}
        </view>
      </view>

      <view class="card">
        <view class="section-title">已有邀请码</view>
        <input
          v-model="inviteCode"
          class="input invite-input"
          maxlength="6"
          placeholder="输入 6 位邀请码"
        />
        <view class="space-action outline" :class="{ disabled: joining }" @tap="joinSpace">
          {{ joining ? '加入中…' : '加入 TA 的空间' }}
        </view>
      </view>
    </template>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onShow, onPullDownRefresh } from '@dcloudio/uni-app'
import request from '../../utils/request'
import config from '../../config'
import { useUserStore } from '../../store/user'
import { MEMBER_ROLE_TEXT } from '../../utils/constants'
import { handleError, toast, confirm } from '../../utils/feedback'
import { loginWithProfile } from '../../utils/auth'
import { uploadAvatar } from '../../utils/upload'

const store = useUserStore()
const state = store.state

const space = ref(null)
const spaceName = ref('')
const inviteCode = ref('')
const creating = ref(false)
const joining = ref(false)
const leaving = ref(false)
const removing = ref(false)
const saving = ref(false)
const nicknameDraft = ref((state.user && state.user.nickname) || '')
const avatarPreview = ref((state.user && state.user.avatarUrl) || '')
const avatarLocal = ref('')

const roleText = computed(() => MEMBER_ROLE_TEXT[state.memberRole] || '成员')

function avatarSrc(url) {
  if (url && url.startsWith('/uploads/')) {
    return config.ASSET_BASE_URL + url
  }
  return url
}

function memberName(member) {
  if (member.nickname) {
    return member.nickname
  }
  return state.user && member.userId === state.user.id ? '我' : '对方'
}

function avatarLetter(member) {
  return memberName(member).slice(0, 1)
}

function onChooseAvatar(event) {
  const url = event && event.detail && event.detail.avatarUrl
  if (url) {
    avatarLocal.value = url
    avatarPreview.value = url
  }
}

async function ensureProfile() {
  if (saving.value) {
    return false
  }
  const nickname = (nicknameDraft.value || '').trim()
  if (!nickname) {
    toast('请填写微信昵称')
    return false
  }
  if (!avatarPreview.value) {
    toast('请选择微信头像')
    return false
  }
  saving.value = true
  try {
    let avatarUrl = avatarPreview.value
    if (avatarLocal.value) {
      const uploaded = await uploadAvatar(avatarLocal.value)
      avatarUrl = uploaded.url
    }
    await loginWithProfile({ nickname, avatarUrl })
    await store.bootstrap(true)
    avatarLocal.value = ''
    avatarPreview.value = avatarUrl
    nicknameDraft.value = nickname
    return true
  } catch (err) {
    handleError(err, '保存资料失败')
    return false
  } finally {
    saving.value = false
  }
}

async function saveProfile() {
  if (await ensureProfile()) {
    await loadSpace()
    toast('资料已更新')
  }
}

async function loadSpace() {
  try {
    await store.bootstrap()
    if (state.user) {
      if (!nicknameDraft.value) {
        nicknameDraft.value = state.user.nickname || ''
      }
      if (!avatarLocal.value && !avatarPreview.value) {
        avatarPreview.value = state.user.avatarUrl || ''
      }
    }
    if (!state.spaceId) {
      space.value = null
      return
    }
    space.value = await request.get('/spaces/current')
  } catch (err) {
    if (err.code === 40403) {
      // 被移除或空间已解散：同步清理本地空间状态
      space.value = null
      await store.refresh().catch(() => {})
      return
    }
    handleError(err, '加载空间失败')
  } finally {
    uni.stopPullDownRefresh()
  }
}

async function refresh() {
  await store.refresh().catch(() => {})
  await loadSpace()
  toast('已刷新')
}

async function createSpace() {
  if (creating.value) {
    return
  }
  if (spaceName.value && spaceName.value.trim().length > 20) {
    toast('空间名不能超过 20 个字')
    return
  }
  if (!(await ensureProfile())) {
    return
  }
  creating.value = true
  try {
    await request.post('/spaces', { name: spaceName.value.trim() || null })
    await store.refresh()
    await loadSpace()
    toast('空间创建成功')
  } catch (err) {
    handleError(err, '创建空间失败')
  } finally {
    creating.value = false
  }
}

async function joinSpace() {
  if (joining.value) {
    return
  }
  const code = (inviteCode.value || '').trim().toUpperCase()
  if (code.length !== 6) {
    toast('请输入 6 位邀请码')
    return
  }
  if (!(await ensureProfile())) {
    return
  }
  joining.value = true
  try {
    await request.post('/spaces/join', { inviteCode: code })
    await store.refresh()
    await loadSpace()
    toast('加入成功')
  } catch (err) {
    if (err.code === 40901) {
      toast('这个空间已经满了')
    } else if (err.code === 40902) {
      toast('你已经在一个空间里了')
    } else if (err.code === 40402) {
      toast('邀请码无效，请检查后重试')
    } else {
      handleError(err, '加入空间失败')
    }
  } finally {
    joining.value = false
  }
}

async function removeMember(member) {
  if (removing.value) {
    return
  }
  const name = member.nickname || '对方'
  const ok = await confirm('移除 ' + name + '？移除后对方将无法访问这个空间，邀请码会更新。')
  if (!ok) {
    return
  }
  removing.value = true
  try {
    space.value = await request.del('/spaces/members/' + member.userId)
    toast('已移除')
  } catch (err) {
    handleError(err, '移除失败')
  } finally {
    removing.value = false
  }
}

async function leaveSpace() {
  if (leaving.value) {
    return
  }
  const last = !space.value || space.value.memberCount <= 1
  let message = '退出后需要重新输入邀请码才能回到这个空间。确定退出吗？'
  if (last) {
    message = '你是最后一名成员，退出后空间和全部数据会被删除，且不可恢复。确定退出吗？'
  } else if (state.memberRole === 'CREATOR') {
    message = '退出后对方会成为创建者，你的访问权限立即失效。确定退出吗？'
  }
  const ok = await confirm(message)
  if (!ok) {
    return
  }
  leaving.value = true
  try {
    await request.post('/spaces/leave')
    await store.refresh()
    await loadSpace()
    toast(last ? '已退出，空间已删除' : '已退出空间')
  } catch (err) {
    handleError(err, '退出失败')
  } finally {
    leaving.value = false
  }
}

function copyCode() {
  if (!space.value) {
    return
  }
  uni.setClipboardData({
    data: space.value.inviteCode,
    success: () => toast('邀请码已复制')
  })
}

function goHistory() {
  uni.navigateTo({ url: '/pages/history/index' })
}

function goWallet() {
  uni.navigateTo({ url: '/pages/wallet/index' })
}

onShow(loadSpace)
onPullDownRefresh(loadSpace)
</script>

<style scoped>
.space-hero .space-role {
  font-size: 20rpx;
  color: rgba(241, 235, 220, 0.56);
}

.profile-desc {
  margin: -4rpx 0 18rpx;
  color: #8d897d;
  font-size: 23rpx;
  line-height: 1.6;
}

.profile-row {
  display: flex;
  align-items: center;
  gap: 20rpx;
  margin-bottom: 18rpx;
}

.avatar-picker {
  width: 92rpx;
  height: 92rpx;
  padding: 0;
  margin: 0;
  border: 0;
  border-radius: 50%;
  background: transparent;
  line-height: 1;
  overflow: hidden;
}

.avatar-picker::after {
  border: 0;
}

.profile-avatar {
  width: 92rpx;
  height: 92rpx;
  border-radius: 50%;
  background: #e8f0e9;
}

.profile-avatar--empty {
  display: flex;
  align-items: center;
  justify-content: center;
  color: #6f8f74;
  font-size: 22rpx;
}

.profile-input {
  flex: 1;
  height: 76rpx;
  padding: 0 22rpx;
  border-radius: 16rpx;
  background: #f8f5ee;
  color: #29312b;
  font-size: 26rpx;
}

.invite-box {
  position: relative;
  z-index: 1;
  margin-top: 26rpx;
  padding: 20rpx 22rpx;
  border-radius: 20rpx;
  background: rgba(255, 253, 249, 0.08);
  border: 1rpx solid rgba(255, 253, 249, 0.12);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
}

.invite-left {
  display: flex;
  align-items: baseline;
  gap: 18rpx;
}

.invite-label {
  font-size: 21rpx;
  color: rgba(241, 235, 220, 0.5);
}

.invite-code {
  font-size: 38rpx;
  font-weight: 700;
  letter-spacing: 7rpx;
  color: #dce9d3;
  font-family: 'Courier New', monospace;
}

.copy-btn {
  flex-shrink: 0;
  padding: 9rpx 22rpx;
  border-radius: 999rpx;
  background: #dce9d3;
  color: #29412f;
  font-size: 22rpx;
  font-weight: 600;
}

.copy-btn-hover {
  opacity: 0.8;
}

.invite-tip {
  position: relative;
  z-index: 1;
  margin-top: 14rpx;
  font-size: 21rpx;
  color: rgba(241, 235, 220, 0.46);
  line-height: 1.6;
}

.member-row {
  display: flex;
  align-items: center;
  gap: 20rpx;
  padding: 18rpx 0;
  border-bottom: 1rpx solid #f2ecdf;
}

.member-row:last-child {
  border-bottom: none;
}

.avatar {
  width: 84rpx;
  height: 84rpx;
  border-radius: 50%;
  background: #e7efe6;
}

.avatar-text {
  display: flex;
  align-items: center;
  justify-content: center;
  color: #4f7355;
  font-size: 34rpx;
  font-weight: 600;
}

.member-info {
  flex: 1;
}

.member-name {
  font-size: 29rpx;
  color: #33382f;
}

.member-role {
  margin-top: 4rpx;
  font-size: 22rpx;
  color: #9a9a8f;
}

.input {
  width: 100%;
  height: 88rpx;
  padding: 0 24rpx;
  margin-bottom: 24rpx;
  border-radius: 16rpx;
  background: #f5f0e6;
  font-size: 28rpx;
  color: #2f332f;
}

.invite-input {
  letter-spacing: 6rpx;
  text-transform: uppercase;
}

.space-action {
  width: 100%;
  height: 88rpx;
  line-height: 88rpx;
  border-radius: 18rpx;
  text-align: center;
  font-size: 27rpx;
  font-weight: 600;
  box-sizing: border-box;
}

.space-action.primary {
  background: #294634;
  color: #fffdf9;
  box-shadow: 0 10rpx 22rpx rgba(41, 70, 52, 0.16);
}

.space-action.outline {
  background: #fffdf9;
  border: 1rpx solid #d9d2c4;
  color: #4f554d;
}

.space-action.disabled {
  opacity: 0.55;
  box-shadow: none;
}

.menu-card {
  padding: 4rpx 0;
  overflow: hidden;
}

.member-remove {
  flex-shrink: 0;
  padding: 8rpx 20rpx;
  border-radius: 999rpx;
  border: 1rpx solid #e3c9bd;
  color: #a4573f;
  font-size: 22rpx;
}

.member-remove-hover {
  background: #fbf0ea;
}

.danger-card {
  margin-top: 20rpx;
}

.space-action.danger {
  background: #fff7f3;
  border: 1rpx solid #e3c9bd;
  color: #a4573f;
}

.danger-tip {
  margin-top: 14rpx;
  font-size: 21rpx;
  line-height: 1.6;
  color: #9a9a8f;
}
</style>
