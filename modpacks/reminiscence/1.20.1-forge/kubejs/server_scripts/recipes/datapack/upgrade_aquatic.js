// priority: 863
// Contributors: omo50
// Upgrade Aquatic recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  event.shaped('2x upgrade_aquatic:glass_trapdoor', [
    '##',
    '##',
  ], {
    '#': 'minecraft:glass',
  }).id('upgrade_aquatic:glass_trapdoor')

  // New recipes.
  event.shaped('8x upgrade_aquatic:driftwood_log', [
    '111',
    '121',
    '111',
  ], {
    1: '#minecraft:logs',
    2: 'minecraft:water_bucket',
  }).id('upgrade_aquatic:driftwood_from_bucket')
  event.shaped('8x upgrade_aquatic:driftwood_planks', [
    '111',
    '121',
    '111',
  ], {
    1: '#minecraft:planks',
    2: 'minecraft:water_bucket',
  }).id('upgrade_aquatic:driftwood_planks_from_bucket')
})
