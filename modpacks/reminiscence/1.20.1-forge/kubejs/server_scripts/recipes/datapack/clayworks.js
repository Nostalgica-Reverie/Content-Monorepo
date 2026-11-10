// priority: 874
// Contributors: omo50
// Clayworks recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  event.shaped('clayworks:kiln', [
    '###',
    '#X#',
    'BBB',
  ], {
    '#': '#minecraft:stone_crafting_materials',
    B: 'kubejs:fieldstone',
    X: 'minecraft:furnace',
  }).id('clayworks:kiln')
  event.custom({
    type: 'clayworks:baking',
    category: 'blocks',
    cookingtime: 100,
    experience: 0.1,
    ingredient: { item: 'minecraft:cobblestone' },
    result: 'kubejs:fired_cobblestone',
  }).id('clayworks:stone_from_baking')

  // New recipes.
  const firedBlocks = [
    ['fired_bricks', 'minecraft:bricks'],
    ['fired_cobbled_andesite', 'kubejs:cobbled_andesite'],
    ['fired_cobbled_deepslate', 'minecraft:cobbled_deepslate'],
    ['fired_cobbled_diorite', 'kubejs:cobbled_diorite'],
    ['fired_cobbled_granite', 'kubejs:cobbled_granite'],
    ['fired_fieldstone', 'kubejs:fieldstone'],
    ['smooth_andesite', 'minecraft:andesite'],
    ['smooth_deepslate', 'minecraft:deepslate'],
    ['smooth_diorite', 'minecraft:diorite'],
    ['smooth_granite', 'minecraft:granite'],
  ]
  firedBlocks.forEach(([block, input]) => {
    event.custom({
      type: 'clayworks:baking',
      category: 'blocks',
      cookingtime: 100,
      experience: 0.1,
      ingredient: { item: input },
      result: `kubejs:${block}`,
    }).id(`clayworks:${block}_from_baking`)
  })
})
