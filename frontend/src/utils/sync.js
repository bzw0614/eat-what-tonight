/**
 * 页面级轮询：页面可见时按固定间隔执行静默刷新，隐藏时停止。
 *
 * 微信小程序没有常驻连接，两人数据同步采用轻量轮询：
 * 每次只刷新当前页面正在展示的数据，失败静默跳过，不打断用户操作。
 * 调用方在 onShow 里 startSync(task, key)，在 onHide / onUnload 里 stopSync(key)；
 * key 用来避免页面切换时旧页面的 onHide 误停新页面的轮询。
 */
const DEFAULT_INTERVAL = 10000

let timer = null
let running = false
let busy = false
let owner = null

/**
 * 开始轮询。task 抛出的异常会被吞掉，避免网络抖动时弹错误提示。
 */
export function startSync(task, key = 'default', interval = DEFAULT_INTERVAL) {
  stopSync()
  owner = key
  running = true
  timer = setInterval(async () => {
    if (!running || busy) {
      return
    }
    busy = true
    try {
      await task()
    } catch (err) {
      // 空间不存在（被移除 / 空间已解散）时停止轮询，其余失败静默重试
      if (err && err.code === 40403) {
        stopSync()
      }
    } finally {
      busy = false
    }
  }, interval)
}

/**
 * 停止轮询；传入 key 时只停止自己启动的那一个。
 */
export function stopSync(key) {
  if (key && owner !== key) {
    return
  }
  owner = null
  running = false
  busy = false
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}
