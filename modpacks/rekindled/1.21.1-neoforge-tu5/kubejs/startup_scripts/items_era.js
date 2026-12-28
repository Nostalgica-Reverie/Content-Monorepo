// The wiki's stack sizes, food values and looks for items that kept their names
ItemEvents.modification(event => {
  const tu = global.TU
  event.modify('minecraft:oak_door', item => { item.maxStackSize = 1 })
  event.modify('minecraft:iron_door', item => { item.maxStackSize = 1 })
  event.modify('minecraft:lava_bucket', item => { item.craftingRemainder = null })
  event.modify('minecraft:cookie', item => { item.modifyFood(food => { food.nutrition(1) }) })
  event.modify('minecraft:golden_apple', item => {
    item.modifyFood(food => {
      food.removeEffect('minecraft:regeneration').removeEffect('minecraft:absorption')
      if (tu >= 5) food.nutrition(10).saturation(1.2).alwaysEdible().effect('minecraft:regeneration', 600, 0, 1)
    })
    item.rarity = tu >= 7 ? 'epic' : 'common'
    if (tu >= 7) item.glintOverride = true
  })
  if (tu >= 5) event.modify('minecraft:mushroom_stew', item => { item.modifyFood(food => { food.nutrition(8) }) })
})

// Sugar cane was solid until TU2
BlockEvents.modification(event => {
  if (global.TU < 2) event.modify('minecraft:sugar_cane', block => { block.hasCollision = true })
})
