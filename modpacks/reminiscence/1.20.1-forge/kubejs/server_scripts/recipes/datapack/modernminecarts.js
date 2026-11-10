// priority: 867
// Contributors: omo50
// Modern Minecarts recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // New recipes.
  event.shaped('2x modernminecarts:rail_crossing', [
    'i/i',
    '///',
    'i/i',
  ], {
    i: 'minecraft:iron_ingot',
    '/': 'minecraft:stick',
  }).id('modernminecarts:rail_crossing_recipe')
})
