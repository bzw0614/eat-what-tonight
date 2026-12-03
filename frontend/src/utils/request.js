import config from '../config'
import { getToken, clearToken } from './token'
import { ensureLogin } from './auth'

/**
 * uni.request 封装：统一 baseUrl / token / 错误结构；
 * 40101 时清 token，重新登录并重试一次。
 */
export function request({ url, method = 'GET', data, retry = true }) {
  return new Promise((resolve, reject) => {
    const token = getToken()
    const header = { 'Content-Type': 'application/json' }
    if (token) {
      header.Authorization = 'Bearer ' + token
    }
    uni.request({
      url: config.BASE_URL + url,
      method,
      data,
      header,
      timeout: 10000,
      success: async (res) => {
        const body = res.data || {}
        if (res.statusCode === 200 && body.code === 0) {
          resolve(body.data)
          return
        }
        if ((res.statusCode === 401 || body.code === 40101) && retry) {
          try {
            clearToken()
            await ensureLogin(true)
            resolve(await request({ url, method, data, retry: false }))
          } catch (err) {
            reject(err)
          }
          return
        }
        if (res.statusCode === 401) {
          clearToken()
        }
        reject({
          status: res.statusCode,
          code: body.code,
          message: body.message || '请求失败',
          data: body.data
        })
      },
      fail: () => reject({ status: 0, code: -1, message: '网络异常，请检查网络后重试' })
    })
  })
}

export default {
  get(url, data) {
    return request({ url, method: 'GET', data })
  },
  post(url, data) {
    return request({ url, method: 'POST', data })
  },
  put(url, data) {
    return request({ url, method: 'PUT', data })
  },
  patch(url, data) {
    return request({ url, method: 'PATCH', data })
  },
  del(url, data) {
    return request({ url, method: 'DELETE', data })
  }
}
