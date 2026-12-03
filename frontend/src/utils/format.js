function pad(value) {
  return value < 10 ? '0' + value : '' + value
}

export function todayString(date = new Date()) {
  return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate())
}

export function weekdayText(dateStr) {
  const date = new Date(dateStr + 'T00:00:00')
  if (Number.isNaN(date.getTime())) {
    return ''
  }
  return ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][date.getDay()]
}

export function shortDateText(dateStr) {
  if (!dateStr) {
    return ''
  }
  const parts = dateStr.split('-')
  if (parts.length !== 3) {
    return dateStr
  }
  return parseInt(parts[1], 10) + '月' + parseInt(parts[2], 10) + '日'
}

export function formatQty(value) {
  const num = Number(value)
  if (Number.isFinite(num)) {
    return String(parseFloat(num.toFixed(2)))
  }
  return String(value == null ? '' : value)
}

export function minutesText(minutes) {
  const value = Number(minutes) || 0
  if (value >= 60) {
    const hour = Math.floor(value / 60)
    const minute = value % 60
    return minute ? hour + ' 小时 ' + minute + ' 分钟' : hour + ' 小时'
  }
  return value + ' 分钟'
}
