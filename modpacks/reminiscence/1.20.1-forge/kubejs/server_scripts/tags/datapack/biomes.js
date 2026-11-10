// priority: 802
// Contributors: omo50
// Biome tag changes ported from the Paxi datapacks

ServerEvents.tags('worldgen/biome', event => {
  event.add('caverns_and_chasms:has_feature/extra_silver_ore', [
    '#forge:is_cold/overworld',
    'minecraft:old_growth_spruce_taiga',
    'minecraft:windswept_hills',
    'minecraft:windswept_gravelly_hills',
    'minecraft:windswept_forest',
  ])
  event.add('caverns_and_chasms:has_feature/silver_ore', '#minecraft:is_overworld')
  event.add('immersive_weathering:has_glimmering_weald_mud', 'quark:glimmering_weald')
  event.add('immersive_weathering:has_loam', [
    'minecraft:jungle',
    'minecraft:sparse_jungle',
    'minecraft:bamboo_jungle',
  ])
  event.add('minecraft:has_crab_spawn', ['minecraft:river', 'minecraft:swamp', 'minecraft:mangrove_swamp'])
  event.add('minecraft:has_mantle', '#minecraft:is_overworld')
  event.add('minecraft:has_structure/buried_treasure', '#minecraft:is_desert')
  event.add('minecraft:has_structure/ocean_monument', '#minecraft:is_ocean')
  event.add('minecraft:is_desert', ['minecraft:desert', 'minecraft:badlands'])
  event.add('minecraft:is_forest', [
    'hybrid_beta:autumnal_forest',
    'hybrid_beta:seasonal_forest',
    'hybrid_beta:temperate_rainforest',
  ])
  event.add('minecraft:is_jungle', 'hybrid_beta:rainforest')
  event.add('moderner_beta:has_structure/ocean_shrine', ['#minecraft:is_ocean', '#minecraft:is_deep_ocean'])

  // Replaced outright: the mod entries are dropped.
  event.removeAll('minecraft:has_structure/stronghold')
  event.add('minecraft:has_structure/stronghold', [
    '#minecraft:is_beach',
    '#minecraft:is_river',
    '#minecraft:is_taiga',
    '#minecraft:is_forest',
    '#minecraft:is_badlands',
    '#minecraft:is_hill',
    '#minecraft:is_jungle',
    '#minecraft:is_savanna',
    'minecraft:snowy_slopes',
    'minecraft:snowy_plains',
    'minecraft:windswept_gravelly_hills',
    'minecraft:grove',
    'minecraft:windswept_hills',
    'minecraft:snowy_taiga',
    'minecraft:windswept_forest',
    'minecraft:taiga',
    'minecraft:plains',
    'minecraft:meadow',
    'minecraft:beach',
    'minecraft:forest',
    'minecraft:old_growth_spruce_taiga',
    'minecraft:flower_forest',
    'minecraft:birch_forest',
    'minecraft:dark_forest',
    'minecraft:savanna_plateau',
    'minecraft:savanna',
    'minecraft:jungle',
    'minecraft:badlands',
    'minecraft:desert',
    'minecraft:wooded_badlands',
    'minecraft:jagged_peaks',
    'minecraft:stony_peaks',
    'minecraft:ice_spikes',
    'minecraft:old_growth_pine_taiga',
    'minecraft:sunflower_plains',
    'minecraft:old_growth_birch_forest',
    'minecraft:sparse_jungle',
    'minecraft:bamboo_jungle',
    'minecraft:eroded_badlands',
    'minecraft:frozen_peaks',
    'minecraft:dripstone_caves',
    'minecraft:lush_caves',
    'minecraft:deep_dark',
  ])

  // Emptied, so these structures no longer generate anywhere.
  const emptied = [
    'betterend:has_structure/end_village',
    'betterend:has_structure/eternal_portal',
    'minecraft:has_structure/end_city',
    'minecraft:has_structure/pillager_outpost',
    'minecraft:has_structure/village_desert',
    'minecraft:has_structure/village_plains',
    'minecraft:has_structure/village_savanna',
    'minecraft:has_structure/village_snowy',
    'minecraft:has_structure/village_taiga',
    'minecraft:has_structure/woodland_mansion',
  ]
  emptied.forEach(tag => event.removeAll(tag))

  // Tags other data refers to by id; get() creates them if no mod does.
  const created = [
    'quark:has_fallen_dark_oak',
    'quark:has_fallen_mangrove',
  ]
  created.forEach(tag => event.get(tag))
})
