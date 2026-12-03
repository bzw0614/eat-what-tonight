import { reactive } from 'vue'
import request from '../utils/request'
import { ensureLogin } from '../utils/auth'
import { clearToken } from '../utils/token'

const state = reactive({
  user: null,
  spaceId: null,
  spaceName: null,
  memberRole: null,
  loaded: false
})

let bootPromise = null

function applyMe(me) {
  state.user = {
    id: me.id,
    nickname: me.nickname,
    avatarUrl: me.avatarUrl
  }
  state.spaceId = me.spaceId
  state.spaceName = me.spaceName
  state.memberRole = me.memberRole
  state.loaded = true
  return state
}

async function loadMe() {
  const me = await request.get('/users/me')
  return applyMe(me)
}

export function useUserStore() {
  return {
    state,
    /**
     * 启动时调用：确保登录并拉取用户/空间。并发调用共用同一个 Promise。
     */
    bootstrap(force = false) {
      if (state.loaded && !force) {
        return Promise.resolve(state)
      }
      if (!bootPromise) {
        bootPromise = (async () => {
          await ensureLogin()
          return loadMe()
        })().finally(() => {
          bootPromise = null
        })
      }
      return bootPromise
    },
    refresh() {
      return loadMe()
    },
    logout() {
      clearToken()
      state.user = null
      state.spaceId = null
      state.spaceName = null
      state.memberRole = null
      state.loaded = false
    }
  }
}
