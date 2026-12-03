const KEY = 'eatwhat_selection'

export function getSelection() {
  const value = uni.getStorageSync(KEY)
  return Array.isArray(value) ? value : []
}

export function isSelected(recipeId) {
  return getSelection().some((item) => item.id === recipeId)
}

export function addSelection(recipe) {
  const list = getSelection()
  if (list.some((item) => item.id === recipe.id)) {
    return list
  }
  list.push({
    id: recipe.id,
    name: recipe.name,
    imageUrl: recipe.imageUrl,
    cookMinutes: recipe.cookMinutes,
    category: recipe.category,
    baseServings: recipe.baseServings
  })
  uni.setStorageSync(KEY, list)
  return list
}

export function removeSelection(recipeId) {
  const list = getSelection().filter((item) => item.id !== recipeId)
  uni.setStorageSync(KEY, list)
  return list
}

export function toggleSelection(recipe) {
  if (isSelected(recipe.id)) {
    return removeSelection(recipe.id)
  }
  return addSelection(recipe)
}

export function clearSelection() {
  uni.removeStorageSync(KEY)
}
