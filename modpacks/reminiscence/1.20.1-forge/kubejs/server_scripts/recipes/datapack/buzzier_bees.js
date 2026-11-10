// priority: 876
// Contributors: omo50
// Buzzier Bees recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  event.shapeless('buzzier_bees:honey_lamp', [
    'minecraft:iron_bars',
    'minecraft:honey_bottle',
    '#forge:nuggets/gold',
  ]).id('buzzier_bees:honey/honey_lamp')
})
