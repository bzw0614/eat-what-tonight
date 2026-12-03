import config from '../config'
import request from './request'

const TEMPLATE_IDS = [...new Set([
  config.WX_TMPL_CHORE_CONFIRM,
  config.WX_TMPL_COUPON_ACCEPT,
  config.WX_TMPL_COUPON_COMPLETE
].filter(Boolean))]

export function hasWechatTemplates() {
  return TEMPLATE_IDS.length > 0
}

/**
 * 必须在用户点击事件中调用。
 * 用户拒绝授权不影响主流程，后端仍会写入站内通知。
 */
export function requestNotificationSubscription() {
  if (!TEMPLATE_IDS.length) {
    return Promise.resolve({ configured: false, accepted: [] })
  }
  if (typeof uni.requestSubscribeMessage !== 'function') {
    return Promise.resolve({ configured: true, supported: false, accepted: [] })
  }
  return new Promise((resolve) => {
    uni.requestSubscribeMessage({
      tmplIds: TEMPLATE_IDS,
      success: async (result) => {
        const accepted = TEMPLATE_IDS.filter((id) => result[id] === 'accept')
        if (accepted.length) {
          try {
            await request.post('/notifications/subscriptions', { templateIds: accepted })
          } catch (err) {
            // 订阅记录失败不阻断劳动/卡券操作
          }
        }
        resolve({ configured: true, supported: true, accepted })
      },
      fail: (err) => resolve({
        configured: true,
        supported: true,
        accepted: [],
        error: (err && err.errMsg) || 'requestSubscribeMessage fail'
      })
    })
  })
}
