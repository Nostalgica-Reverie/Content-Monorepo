// priority: 872
// Contributors: omo50
// Farmer's Delight recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  event.custom({
    type: 'farmersdelight:cutting',
    ingredients: [{ item: 'minecraft:bricks' }],
    result: [{ count: 1, item: 'minecraft:brick' }],
    tool: { type: 'farmersdelight:tool_action', action: 'pickaxe_dig' },
  }).id('farmersdelight:cutting/bricks')
  event.custom({
    type: 'farmersdelight:cutting',
    ingredients: [{ item: 'minecraft:nether_bricks' }],
    result: [{ count: 1, item: 'minecraft:nether_brick' }],
    tool: { type: 'farmersdelight:tool_action', action: 'pickaxe_dig' },
  }).id('farmersdelight:cutting/nether_bricks')
  event.shapeless('farmersdelight:fruit_salad', [
    '#minecraft:basic_fruit',
    'minecraft:melon_slice',
    'minecraft:melon_slice',
    '#forge:berries',
    '#forge:berries',
    'farmersdelight:pumpkin_slice',
    'minecraft:bowl',
  ]).id('farmersdelight:fruit_salad')

  // New recipes.
  const knifeCuts = [
    ['cooked_beef', 'minecraft:cooked_beef', 'farmersdelight:beef_patty'],
    ['cooked_lionfish', 'upgrade_aquatic:cooked_lionfish', 'farmersdelight:cooked_cod_slice'],
    ['cooked_perch', 'upgrade_aquatic:cooked_perch', 'farmersdelight:cooked_cod_slice'],
    ['cooked_pike', 'upgrade_aquatic:cooked_pike', 'farmersdelight:cooked_cod_slice'],
    ['cooked_porkchop', 'minecraft:cooked_porkchop', 'farmersdelight:cooked_bacon'],
    ['lionfish', 'upgrade_aquatic:lionfish', 'farmersdelight:cod_slice'],
    ['perch', 'upgrade_aquatic:perch', 'farmersdelight:cod_slice'],
    ['pike', 'upgrade_aquatic:pike', 'farmersdelight:cod_slice'],
  ]
  knifeCuts.forEach(([name, input, output]) => {
    event.custom({
      type: 'farmersdelight:cutting',
      ingredients: [{ item: input }],
      result: [{ count: 2, item: output }],
      tool: { tag: 'forge:tools/knives' },
    }).id(`farmersdelight:cutting/${name}`)
  })
  event.custom({
    type: 'farmersdelight:cutting',
    ingredients: [{ item: 'supplementaries:ash_bricks' }],
    result: [{ count: 1, item: 'supplementaries:ash_brick' }],
    tool: { type: 'farmersdelight:tool_action', action: 'pickaxe_dig' },
  }).id('farmersdelight:cutting/ash_bricks')
  event.custom({
    type: 'farmersdelight:cutting',
    ingredients: [{ item: 'supplementaries:lapis_bricks' }],
    result: [{ count: 1, item: 'minecraft:lapis_lazuli' }],
    tool: { type: 'farmersdelight:tool_action', action: 'pickaxe_dig' },
  }).id('farmersdelight:cutting/lapis_bricks')
  event.shaped('6x farmersdelight:rope', [
    's',
    's',
  ], {
    s: 'deep_aether:cloudbloom_bouquet',
  }).group('fd_rope').id('farmersdelight:rope_from_cloudbloom')
})
