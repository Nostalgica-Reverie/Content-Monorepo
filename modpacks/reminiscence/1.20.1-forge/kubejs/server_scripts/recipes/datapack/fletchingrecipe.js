// priority: 871
// Contributors: omo50
// Fletching Table recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  event.custom({
    type: 'fletchingrecipe:fletching',
    middle: { count: 1, ingredient: { item: 'minecraft:arrow' } },
    output: { count: 4, item: 'minecraft:spectral_arrow' },
    top: { count: 4, ingredient: { item: 'minecraft:glowstone_dust' } },
  }).id('fletchingrecipe:fletching/spectral_arrow')

  // New recipes.
  event.custom({
    type: 'fletchingrecipe:fletching',
    middle: { count: 1, ingredient: { item: 'minecraft:arrow' } },
    output: { count: 2, item: 'ascended_quark:ambrosium_torch_arrow' },
    top: { count: 1, ingredient: { item: 'aether:ambrosium_torch' } },
  }).id('fletchingrecipe:fletching/ambrosium_torch_arrow')
  event.custom({
    type: 'fletchingrecipe:fletching',
    bottom: { count: 1, ingredient: { item: 'minecraft:feather' } },
    middle: { count: 1, ingredient: { item: 'minecraft:stick' } },
    output: { count: 8, item: 'minecraft:arrow' },
    top: { count: 1, ingredient: { item: 'minecraft:flint' } },
  }).id('fletchingrecipe:fletching/arrow_custom')
  event.custom({
    type: 'fletchingrecipe:fletching',
    middle: { count: 1, ingredient: { item: 'minecraft:arrow' } },
    output: { count: 8, item: 'caverns_and_chasms:blunt_arrow' },
    top: { count: 1, ingredient: { item: 'minecraft:lapis_lazuli' } },
  }).id('fletchingrecipe:fletching/blunt_arrow')
  event.custom({
    type: 'fletchingrecipe:fletching',
    bottom: { count: 1, ingredient: { item: 'minecraft:gold_ingot' } },
    middle: { count: 1, ingredient: { item: 'minecraft:stick' } },
    output: { count: 8, item: 'aether:golden_dart' },
    top: { count: 1, ingredient: { item: 'minecraft:feather' } },
  }).id('fletchingrecipe:fletching/dart')
  event.custom({
    type: 'fletchingrecipe:fletching',
    bottom: { count: 1, ingredient: { item: 'minecraft:feather' } },
    middle: { count: 1, ingredient: { item: 'minecraft:stick' } },
    output: { count: 8, item: 'caverns_and_chasms:large_arrow' },
    top: { count: 1, ingredient: { item: 'caverns_and_chasms:silver_ingot' } },
  }).id('fletchingrecipe:fletching/large_arrow')
  event.custom({
    type: 'fletchingrecipe:fletching',
    middle: { count: 8, ingredient: { item: 'aether:golden_dart' } },
    output: { count: 8, item: 'aether:poison_dart' },
    top: { count: 1, ingredient: { item: 'deep_aether:poison_bucket' } },
  }).id('fletchingrecipe:fletching/poison_dart')
  event.custom({
    type: 'fletchingrecipe:fletching',
    middle: { count: 1, ingredient: { item: 'minecraft:arrow' } },
    output: { count: 4, item: 'minecraft:spectral_arrow' },
    top: { count: 8, ingredient: { item: 'naturalist:glow_goop' } },
  }).id('fletchingrecipe:fletching/spectral_arrow_glowgoop')
  event.custom({
    type: 'fletchingrecipe:fletching',
    middle: { count: 1, ingredient: { item: 'minecraft:arrow' } },
    output: { count: 2, item: 'quark:torch_arrow' },
    top: { count: 1, ingredient: { item: 'minecraft:torch' } },
  }).id('fletchingrecipe:fletching/torch_arrow')
})
