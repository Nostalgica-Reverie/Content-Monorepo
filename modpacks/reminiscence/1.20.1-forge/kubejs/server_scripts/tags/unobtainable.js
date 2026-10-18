// priority: 600
// Contributors: omo50
// Strips every tag from unobtainable items and marks them with #minecraft:goaway,
// which the tooltip, EMI info and creative tab scripts read.
// Runs after every other item tag script, so nothing re-adds a tag afterwards.

ServerEvents.tags('item', event => {
  event.removeAllTagsFrom(REMI_UNOBTAINABLE)
  event.add('minecraft:goaway', REMI_UNOBTAINABLE)
  event.add('c:hidden_from_recipe_viewers', REMI_UNOBTAINABLE)
  event.add('sawmill:blacklist', REMI_SAWMILL_BLACKLIST)
})

// NOTE: these are item ids, not fluid ids (kept from the original script).
ServerEvents.tags('fluid', event => {
  event.removeAllTagsFrom(REMI_UNOBTAINABLE)
  event.add('minecraft:goaway', REMI_UNOBTAINABLE)
  event.add('c:hidden_from_recipe_viewers', REMI_UNOBTAINABLE)
})
