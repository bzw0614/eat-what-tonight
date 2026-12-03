const BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://127.0.0.1:8080/api/v1'
const API_ORIGIN = BASE_URL.replace(/\/api\/v1\/?$/, '')
const ASSET_BASE_URL = import.meta.env.VITE_ASSET_BASE_URL || API_ORIGIN
const MOCK_LOGIN = String(import.meta.env.VITE_MOCK_LOGIN) === 'true'
const MOCK_CODE = import.meta.env.VITE_MOCK_CODE || 'mock:user-a'
const WX_TMPL_CHORE_CONFIRM = import.meta.env.VITE_WX_TMPL_CHORE_CONFIRM || ''
const WX_TMPL_COUPON_ACCEPT = import.meta.env.VITE_WX_TMPL_COUPON_ACCEPT || ''
const WX_TMPL_COUPON_COMPLETE = import.meta.env.VITE_WX_TMPL_COUPON_COMPLETE || ''

export default {
  BASE_URL,
  ASSET_BASE_URL,
  MOCK_LOGIN,
  MOCK_CODE,
  WX_TMPL_CHORE_CONFIRM,
  WX_TMPL_COUPON_ACCEPT,
  WX_TMPL_COUPON_COMPLETE
}
