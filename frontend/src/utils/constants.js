export const MAX_RECIPE_STEPS = 20

export const MEAL_STATUS_TEXT = {  DRAFT: '草稿',
  CONFIRMED: '已确认',
  COMPLETED: '已完成'
}

export const MEAL_STATUS_THEME = {
  DRAFT: 'warning',
  CONFIRMED: 'success',
  COMPLETED: 'default'
}

export const ITEM_STATUS_TEXT = {
  PENDING: '待购',
  PURCHASED: '已购',
  SKIPPED: '不买'
}

export const SKIP_REASON_TEXT = {
  PANTRY: '常备',
  OWNED: '家里已有'
}

export const INGREDIENT_CATEGORY_TEXT = {
  VEGETABLE: '蔬菜',
  MEAT: '肉类',
  SEAFOOD: '水产',
  EGG_DAIRY: '蛋奶',
  STAPLE: '主食',
  SEASONING: '调味',
  OTHER: '其他'
}

export const INGREDIENT_CATEGORIES = [
  { value: 'VEGETABLE', label: '蔬菜' },
  { value: 'MEAT', label: '肉类' },
  { value: 'SEAFOOD', label: '水产' },
  { value: 'EGG_DAIRY', label: '蛋奶' },
  { value: 'STAPLE', label: '主食' },
  { value: 'SEASONING', label: '调味' },
  { value: 'OTHER', label: '其他' }
]

export const INGREDIENT_UNITS = ['克', '毫升', '个', '根', '颗', '把', '袋', '盒', '片', '块', '条']

export const FRIDGE_ZONES = [
  { value: 'REFRIGERATED', label: '冷藏', temperature: '4°C', kicker: 'REFRIGERATED' },
  { value: 'FROZEN', label: '冷冻', temperature: '-18°C', kicker: 'FROZEN' }
]

export const FRIDGE_ZONE_TEXT = {
  REFRIGERATED: '冷藏',
  FROZEN: '冷冻'
}

export const MEMBER_ROLE_TEXT = {
  CREATOR: '创建者',
  MEMBER: '成员'
}
