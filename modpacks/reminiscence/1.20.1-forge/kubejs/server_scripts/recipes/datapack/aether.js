// priority: 878
// Contributors: omo50
// Aether recipe changes from the "Remi Recipe Changes" datapack.

ServerEvents.recipes(event => {
  // Replace the mod's own recipes (same ids).
  event.shaped('aether:altar', [
    'zHz',
    'HZH',
    'zHz',
  ], {
    H: 'aether:holystone',
    Z: '#aether:gems/zanite',
    z: 'minecraft:netherite_ingot',
  }).id('aether:altar')
  event.blasting('kubejs:meteorite_ingot', 'kubejs:raw_meteorite').xp(2.0).cookingTime(200).id('aether:enchanted_gravitite_enchanting')
  event.shaped('4x aether:golden_dart', [
    'F',
    '/',
    'G',
  ], {
    '/': '#aether:skyroot_stick',
    F: '#forge:feathers',
    G: 'minecraft:gold_ingot',
  }).merge({ category: 'equipment' }).id('aether:golden_dart')
  event.shaped('aether:golden_dart_shooter', [
    'P',
    'P',
    'G',
  ], {
    G: 'minecraft:gold_ingot',
    P: '#minecraft:planks',
  }).merge({ category: 'equipment' }).id('aether:golden_dart_shooter')
  event.shaped('aether:golden_ring', [
    ' x ',
    '# #',
    ' # ',
  ], {
    '#': 'minecraft:gold_ingot',
    x: 'minecraft:lapis_lazuli',
  }).merge({ category: 'equipment' }).id('aether:golden_ring')
  event.shaped('aether:incubator', [
    'zHz',
    'HZH',
    'zHz',
  ], {
    H: 'aether:holystone',
    Z: '#aether:processed/gravitite',
    z: 'betterend:terminite_ingot',
  }).id('aether:incubator')
  event.shaped('aether:iron_ring', [
    ' x ',
    '# #',
    ' # ',
  ], {
    '#': 'minecraft:iron_ingot',
    x: 'minecraft:amethyst_shard',
  }).merge({ category: 'equipment' }).id('aether:iron_ring')
  event.shaped('aether:nature_staff', [
    'Z',
    '/',
  ], {
    '/': 'minecraft:stick',
    Z: '#aether:gems/zanite',
  }).merge({ category: 'equipment' }).id('aether:nature_staff')
  event.shaped('4x minecraft:stick', [
    '#',
    '#',
  ], {
    '#': '#aether:skyroot_stick_crafting',
  }).group('sticks').id('aether:skyroot_stick')
  event.shaped('aether:zanite_pendant', [
    'SSS',
    'S S',
    ' # ',
  ], {
    '#': '#aether:gems/zanite',
    S: 'bettercopper:copper_nugget',
  }).merge({ category: 'equipment' }).id('aether:zanite_pendant')
  event.shaped('aether:zanite_ring', [
    ' # ',
    'x x',
    ' x ',
  ], {
    '#': '#aether:gems/zanite',
    x: 'minecraft:copper_ingot',
  }).merge({ category: 'equipment' }).id('aether:zanite_ring')

  // New recipes.
  // Altar repairing. Recipe ids are aether:<item name>_repairing.
  const repairing = [
    ['betterend:aeternium_axe', 750, 'altar_axe_repair'],
    ['betterend:aeternium_boots', 750, 'altar_boots_repair'],
    ['betterend:aeternium_chestplate', 750, 'altar_chestplate_repair'],
    ['betterend:aeternium_helmet', 750, 'altar_helmet_repair'],
    ['betterend:aeternium_hoe', 750, 'altar_hoe_repair'],
    ['betterend:aeternium_leggings', 750, 'altar_leggings_repair'],
    ['betterend:aeternium_pickaxe', 750, 'altar_pickaxe_repair'],
    ['betterend:aeternium_shovel', 750, 'altar_shovel_repair'],
    ['betterend:aeternium_sword', 750, 'altar_sword_repair'],
    ['aether:cloud_staff', 750, 'altar_sword_repair'],
    ['bettercopper:copper_axe', 750, 'altar_axe_repair'],
    ['bettercopper:copper_boots', 750, 'altar_boots_repair'],
    ['bettercopper:copper_chestplate', 750, 'altar_chestplate_repair'],
    ['bettercopper:copper_helmet', 750, 'altar_helmet_repair'],
    ['bettercopper:copper_hoe', 750, 'altar_hoe_repair'],
    ['bettercopper:copper_leggings', 750, 'altar_leggings_repair'],
    ['bettercopper:copper_pickaxe', 750, 'altar_pickaxe_repair'],
    ['bettercopper:copper_shovel', 750, 'altar_shovel_repair'],
    ['bettercopper:copper_sword', 750, 'altar_sword_repair'],
    ['aether:flaming_sword', 750, 'altar_sword_repair'],
    ['quark:forgotten_hat', 750, 'altar_helmet_repair'],
    ['aether:hammer_of_kingbdogz', 750, 'altar_sword_repair'],
    ['aether:holy_sword', 750, 'altar_sword_repair'],
    ['aether:lightning_sword', 750, 'altar_sword_repair'],
    ['aether:neptune_boots', 300, 'altar_boots_repair'],
    ['aether:neptune_chestplate', 300, 'altar_chestplate_repair'],
    ['aether:neptune_helmet', 300, 'altar_helmet_repair'],
    ['aether:neptune_leggings', 300, 'altar_leggings_repair'],
    ['aether:obsidian_boots', 1500, 'altar_boots_repair'],
    ['aether:obsidian_chestplate', 1500, 'altar_chestplate_repair'],
    ['aether:obsidian_helmet', 1500, 'altar_helmet_repair'],
    ['aether:obsidian_leggings', 1500, 'altar_leggings_repair'],
    ['quark:pickarang', 750, 'altar_sword_repair'],
    ['aether:pig_slayer', 750, 'altar_sword_repair'],
    ['betterend:terminite_axe', 750, 'altar_axe_repair'],
    ['betterend:terminite_boots', 750, 'altar_boots_repair'],
    ['betterend:terminite_chestplate', 750, 'altar_chestplate_repair'],
    ['betterend:terminite_helmet', 750, 'altar_helmet_repair'],
    ['betterend:terminite_hoe', 750, 'altar_hoe_repair'],
    ['betterend:terminite_leggings', 750, 'altar_leggings_repair'],
    ['betterend:terminite_pickaxe', 750, 'altar_pickaxe_repair'],
    ['betterend:terminite_shovel', 750, 'altar_shovel_repair'],
    ['betterend:terminite_sword', 750, 'altar_sword_repair'],
    ['betterend:thallasium_axe', 750, 'altar_axe_repair'],
    ['betterend:thallasium_boots', 750, 'altar_boots_repair'],
    ['betterend:thallasium_chestplate', 750, 'altar_chestplate_repair'],
    ['betterend:thallasium_helmet', 750, 'altar_helmet_repair'],
    ['betterend:thallasium_hoe', 750, 'altar_hoe_repair'],
    ['betterend:thallasium_leggings', 750, 'altar_leggings_repair'],
    ['betterend:thallasium_pickaxe', 750, 'altar_pickaxe_repair'],
    ['betterend:thallasium_shovel', 750, 'altar_shovel_repair'],
    ['betterend:thallasium_sword', 750, 'altar_sword_repair'],
    ['minecraft:turtle_helmet', 1500, 'altar_helmet_repair'],
    ['aether:valkyrie_axe', 1500, 'altar_axe_repair'],
    ['aether:valkyrie_boots', 1500, 'altar_boots_repair'],
    ['aether:valkyrie_chestplate', 1500, 'altar_chestplate_repair'],
    ['aether:valkyrie_helmet', 1500, 'altar_helmet_repair'],
    ['aether:valkyrie_hoe', 1500, 'altar_hoe_repair'],
    ['aether:valkyrie_lance', 1500, 'altar_sword_repair'],
    ['aether:valkyrie_leggings', 1500, 'altar_leggings_repair'],
    ['aether:valkyrie_pickaxe', 1500, 'altar_pickaxe_repair'],
    ['aether:valkyrie_shovel', 1500, 'altar_shovel_repair'],
    ['aether:vampire_blade', 750, 'altar_sword_repair'],
  ]
  repairing.forEach(([item, time, group]) => {
    event.custom({ type: 'aether:repairing', group: group, ingredient: { item: item }, repairTime: time })
      .id(`aether:${item.split(':')[1]}_repairing`)
  })
  event.custom({
    type: 'aether:repairing',
    group: 'altar_axe_repair',
    ingredient: { item: 'blockswapper:netherite_block_swapper' },
    repairTime: 2000,
  }).id('aether:adze_repairing')
  event.custom({
    type: 'aether:repairing',
    group: 'altar_pickaxe_repair',
    ingredient: { item: 'aether:iron_ring' },
    repairTime: 300,
  }).id('aether:amethyst_ring_repairing')
  event.custom({
    type: 'aether:repairing',
    group: 'altar_sword_repair',
    ingredient: { item: 'aether:candy_cane_sword' },
    repairTime: 750,
  }).id('aether:candy_cane_sword')
  event.shaped('aether:chainmail_gloves', [
    'X X',
  ], {
    X: 'kubejs:chain_mesh',
  }).merge({ category: 'equipment' }).id('aether:chainmail_gloves')
  event.smelting('aether:cold_aercloud', 'aether:blue_aercloud').xp(1.0).cookingTime(200).group('silver_ingot').id('aether:cloud_from_cold_cloud')
  event.custom({
    type: 'aether:enchanting',
    category: 'enchanting_food',
    cookingtime: 250,
    experience: 0.35,
    ingredient: { tag: 'minecraft:basic_fruit' },
    result: 'quark:ancient_fruit',
  }).id('aether:enchanted_fruit_enchanting')
  event.blasting('kubejs:meteorite_ingot', 'aether:gravitite_ore').xp(2.0).cookingTime(200).id('aether:enchanted_gravitite_enchanting_tuah')
  event.shaped('aether:invisibility_cloak', [
    'HhH',
    'h#h',
    'HhH',
  ], {
    H: '#minecraft:wool',
    '#': 'kubejs:valkyrie_feather',
    h: 'caverns_and_chasms:silver_ingot',
  }).id('aether:invisibility_cloak')
  event.shaped('aether:life_shard', [
    ' h ',
    'hHh',
    ' h ',
  ], {
    H: 'deep_aether:sun_core',
    h: 'minecraft:echo_shard',
  }).id('aether:life_shard')
  event.shaped('aether:lightning_sword', [
    ' H ',
    'h#h',
    ' i ',
  ], {
    H: 'minecraft:copper_ingot',
    '#': 'kubejs:valkyrie_feather',
    h: 'caverns_and_chasms:silver_ingot',
    i: 'minecraft:stick',
  }).id('aether:lightning_sword')
  event.shaped('aether:enchanted_gravitite', [
    '###',
    '###',
    '###',
  ], {
    '#': 'kubejs:meteorite_ingot',
  }).merge({ category: 'building' }).id('aether:meteorite_block')
  event.shapeless('9x kubejs:meteorite_ingot', [
    'aether:enchanted_gravitite',
  ]).group('zanite_gemstone').id('aether:meteorite_ingot_from_meteorite_block')
  event.shaped('aether:netherite_gloves', [
    'X X',
  ], {
    X: 'minecraft:netherite_ingot',
  }).merge({ category: 'equipment' }).id('aether:netherite_gloves')
  event.custom({ type: 'aether:repairing', ingredient: { item: 'aether:phoenix_bow' }, repairTime: 600 }).id('aether:phoenix_bow_repairing')
  event.shaped('aether:agility_cape', [
    'hHh',
    'H#H',
    'hHh',
  ], {
    H: 'minecraft:feather',
    '#': 'kubejs:slider_rubble',
    h: '#minecraft:wool',
  }).id('aether:recipes/accessories/agility_cape')
  event.shaped('deep_aether:cloud_cape', [
    'hHh',
    'H#H',
    'hHh',
  ], {
    H: 'aether:cold_aercloud',
    '#': 'deep_aether:sun_core',
    h: '#minecraft:wool',
  }).id('aether:recipes/accessories/cloud_cape')
  event.shaped('aether:cloud_staff', [
    ' H ',
    ' # ',
    ' i ',
  ], {
    H: 'aether:cold_aercloud',
    '#': 'kubejs:valkyrie_feather',
    i: 'minecraft:gold_ingot',
  }).id('aether:recipes/accessories/cloud_staff')
  event.shaped('aether:flaming_sword', [
    ' H ',
    'h#h',
    ' i ',
  ], {
    H: 'minecraft:blaze_powder',
    '#': 'kubejs:slider_rubble',
    h: 'minecraft:quartz',
    i: 'minecraft:stick',
  }).id('aether:recipes/accessories/flaming_sword')
  event.shaped('aether:hammer_of_kingbdogz', [
    'H#H',
    ' h ',
    ' i ',
  ], {
    H: '#aether:processed/gravitite',
    '#': 'kubejs:slider_rubble',
    h: 'minecraft:emerald',
    i: 'minecraft:stick',
  }).id('aether:recipes/accessories/hammer_of_kingbdogz')
  event.shaped('aether:iron_bubble', [
    ' h ',
    'hHh',
    ' h ',
  ], {
    H: 'deep_aether:sun_core',
    h: 'minecraft:iron_ingot',
  }).id('aether:recipes/accessories/iron_bubble')
  event.shaped('8x aether:lightning_knife', [
    'h#h',
    ' i ',
  ], {
    '#': 'kubejs:valkyrie_feather',
    h: 'caverns_and_chasms:silver_nugget',
    i: 'minecraft:stick',
  }).id('aether:recipes/accessories/lightning_knives')
  event.shaped('aether:phoenix_bow', [
    'iih',
    'H h',
    'iih',
  ], {
    H: 'minecraft:blaze_rod',
    h: 'minecraft:string',
    i: 'minecraft:netherite_ingot',
  }).id('aether:recipes/accessories/phoenix_bow')
  event.shaped('aether:sentry_boots', [
    'hHh',
  ], {
    H: 'kubejs:slider_rubble',
    h: 'aether:sentry_stone',
  }).id('aether:recipes/accessories/sentry_boots')
  event.shaped('aether:shield_of_repulsion', [
    'hHh',
    'H#H',
    'hHh',
  ], {
    H: 'minecraft:lapis_lazuli',
    '#': 'kubejs:slider_rubble',
    h: 'aether:ambrosium_shard',
  }).id('aether:recipes/accessories/shield_of_repulsion')
  event.shaped('aether:swet_cape', [
    'hHh',
    'H#H',
    'hHh',
  ], {
    H: 'aether:swet_ball',
    '#': 'kubejs:slider_rubble',
    h: '#minecraft:wool',
  }).id('aether:recipes/accessories/swet_cape')
  event.shaped('aether:vampire_blade', [
    ' H ',
    'h#h',
    ' i ',
  ], {
    H: 'minecraft:netherite_ingot',
    '#': 'deep_aether:sun_core',
    h: 'minecraft:diamond',
    i: 'minecraft:stick',
  }).id('aether:recipes/accessories/vampire_blade')
  event.shaped('deep_aether:wind_shield', [
    'hHi',
    'H#H',
    'iHh',
  ], {
    H: 'minecraft:emerald',
    '#': 'kubejs:valkyrie_feather',
    h: 'aether:blue_aercloud',
    i: 'aether:golden_aercloud',
  }).id('aether:recipes/accessories/wind_shield')
  event.shaped('aether:regeneration_stone', [
    ' h ',
    'hHh',
    ' h ',
  ], {
    H: 'deep_aether:sun_core',
    h: 'minecraft:diamond',
  }).id('aether:regeneration_stone')
})
