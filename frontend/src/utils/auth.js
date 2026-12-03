import config from '../config'
import { getToken, setToken } from './token'

let pending = null

function uniLogin() {
  return new Promise((resolve, reject) => {
    uni.login({
      provider: 'weixin',
      success: (res) => (res.code ? resolve(res.code) : reject({ message: '微信登录未返回 code' })),
      fail: () => reject({ message: '微信登录失败，请稍后重试' })
    })
  })
}

function loginRequest(code, profile = {}) {
  return new Promise((resolve, reject) => {
    uni.request({
      url: config.BASE_URL + '/auth/login',
      method: 'POST',
      data: {
        code,
        nickname: profile.nickname,
        avatarUrl: profile.avatarUrl
      },
      header: { 'Content-Type': 'application/json' },
      timeout: 30000,
      success: (res) => {
        const body = res.data || {}
        if (res.statusCode === 200 && body.code === 0) {
          setToken(body.data.token)
          resolve(body.data)
          return
        }
        reject({ status: res.statusCode, code: body.code, message: body.message || '登录失败' })
      },
      fail: () => reject({ status: 0, code: -1, message: '网络异常，登录失败' })
    })
  })
}

/**
 * 确保有登录态：已有 token 直接返回；否则 uni.login + /auth/login。
 * 并发调用共用同一个 Promise，避免重复登录。
 */
export function ensureLogin(force = false) {
  if (!force && getToken()) {
    return Promise.resolve(getToken())
  }
  if (!pending) {
    pending = (async () => {
      const code = config.MOCK_LOGIN ? config.MOCK_CODE : await uniLogin()
      const data = await loginRequest(code)
      return data.token
    })().finally(() => {
      pending = null
    })
  }
  return pending
}

/**
 * 用户主动授权微信资料后重新登录，让后端保存头像和昵称。
 */
export async function loginWithProfile(profile) {
  const code = config.MOCK_LOGIN ? config.MOCK_CODE : await uniLogin()
  return loginRequest(code, profile)
}
