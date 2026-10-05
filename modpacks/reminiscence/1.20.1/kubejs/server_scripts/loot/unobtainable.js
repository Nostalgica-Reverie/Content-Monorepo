// Contributors: omo50
// Removes unobtainable items (data/unobtainable.js) from every loot table.

LootJS.modifiers(event => {
  const modifier = event.addLootTableModifier(/.*/)
  REMI_UNOBTAINABLE.forEach(item => modifier.removeLoot(item))
})
