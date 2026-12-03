export function toast(title, icon = 'none') {
  uni.showToast({ title: String(title || ''), icon, duration: 2000 })
}

export function confirm(content, title = '提示') {
  return new Promise((resolve) => {
    uni.showModal({
      title,
      content,
      confirmColor: '#6f8f74',
      success: (res) => resolve(!!res.confirm),
      fail: () => resolve(false)
    })
  })
}

export function loading(title = '加载中') {
  uni.showLoading({ title, mask: true })
}

export function hideLoading() {
  uni.hideLoading()
}

export function handleError(err, fallback = '操作失败') {
  if (err && err.code === 40101) {
    toast('登录已过期，请重新进入')
    return
  }
  toast((err && err.message) || fallback)
}
