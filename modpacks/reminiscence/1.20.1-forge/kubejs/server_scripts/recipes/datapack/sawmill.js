// priority: 865
// Contributors: omo50
// Sawmill recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  event.shaped('sawmill:sawmill', [
    'iii',
    'iIi',
    'iii',
  ], {
    I: 'minecraft:iron_ingot',
    i: 'minecraft:oak_planks',
  }).id('sawmill:sawmill')

  // New recipes.
  event.custom({
    type: 'sawmill:woodcutting',
    count: 1,
    ingredient: { tag: 'minecraft:logs' },
    result: 'minecraft:oak_boat',
  }).id('sawmill:boat_from_any_log')
})
