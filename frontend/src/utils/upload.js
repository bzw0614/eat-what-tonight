import config from '../config'
import { ensureLogin } from './auth'
import { clearToken, getToken } from './token'

/**
 * 菜品封面上传到后端本地磁盘。
 * 返回后端保存的公开相对路径，例如 /uploads/recipes/69/20261108/xxx.jpg。
 */
export function uploadRecipeCover(filePath, onProgress, retry = true) {
  return new Promise((resolve, reject) => {
    const token = getToken()
    if (!token) {
      reject({ status: 401, code: 40101, message: '登录已过期，请重新登录' })
      return
    }
    const task = uni.uploadFile({
      url: config.BASE_URL + '/uploads/recipe-cover',
      filePath,
      name: 'file',
      header: {
        Authorization: 'Bearer ' + token
      },
      success: async (res) => {
        let body = {}
        try {
          body = typeof res.data === 'string' ? JSON.parse(res.data) : (res.data || {})
        } catch (err) {
          body = {}
        }
        if (res.statusCode === 200 && body.code === 0) {
          resolve(body.data)
          return
        }
        if ((res.statusCode === 401 || body.code === 40101) && retry) {
          try {
            clearToken()
            await ensureLogin(true)
            resolve(await uploadRecipeCover(filePath, onProgress, false))
          } catch (err) {
            reject(err)
          }
          return
        }
        reject({
          status: res.statusCode,
          code: body.code,
          message: body.message || '图片上传失败'
        })
      },
      fail: () => reject({ status: 0, code: -1, message: '网络异常，请检查网络后重试' })
    })
    if (task && task.onProgressUpdate && typeof onProgress === 'function') {
      task.onProgressUpdate((event) => {
        onProgress(event.progress || 0)
      })
    }
  })
}

export function uploadAvatar(filePath) {
  return new Promise((resolve, reject) => {
    const token = getToken()
    if (!token) {
      reject({ status: 401, code: 40101, message: '登录已过期，请重新登录' })
      return
    }
    uni.uploadFile({
      url: config.BASE_URL + '/uploads/avatar',
      filePath,
      name: 'file',
      header: {
        Authorization: 'Bearer ' + token
      },
      success: async (res) => {
        let body = {}
        try {
          body = typeof res.data === 'string' ? JSON.parse(res.data) : (res.data || {})
        } catch (err) {
          body = {}
        }
        if (res.statusCode === 200 && body.code === 0) {
          resolve(body.data)
          return
        }
        if ((res.statusCode === 401 || body.code === 40101) && getToken()) {
          clearToken()
          try {
            await ensureLogin(true)
            resolve(await uploadAvatar(filePath))
          } catch (err) {
            reject(err)
          }
          return
        }
        reject({
          status: res.statusCode,
          code: body.code,
          message: body.message || '头像上传失败'
        })
      },
      fail: () => reject({ status: 0, code: -1, message: '网络异常，头像上传失败' })
    })
  })
}

export default {
  uploadRecipeCover,
  uploadAvatar
}