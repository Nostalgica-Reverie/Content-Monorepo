// Contributors: omo50
// Makes the mantle block indestructible and immune to bosses, features and worldgen.

ServerEvents.tags('block', event => {
  const mantleTags = [
    'minecraft:geode_invalid_blocks',
    'c:dragon_immune',
    'minecraft:dragon_immune',
    'aether:slider_unbreakable',
    'supplementaries:frame_block_blacklist',
    'minecraft:wither_immune',
    'minecraft:soul_fire_base_blocks',
    'true_ending:stops_dragonfireball',
    'minecraft:features_cannot_replace',
    'true_ending:stops_laser',
    'minecraft:lava_pool_stone_cannot_replace',
    'forge:immune/dragon',
  ]
  mantleTags.forEach(tag => event.add(tag, 'kubejs:mantle'))
})
