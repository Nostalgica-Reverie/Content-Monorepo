// priority: 720
// Contributors: omo50
// Plank and log group tags.

ServerEvents.tags('item', event => {
  event.add('minecraft:planks', [
    'aether:skyroot_planks',
    'deep_aether:roseroot_planks',
    'deep_aether:yagroot_planks',
    'deep_aether:cruderoot_planks',
    'deep_aether:sunroot_planks',
    'deep_aether:conberry_planks',
  ])

  event.add('minecraft:nether_planks', ['minecraft:warped_planks', 'minecraft:crimson_planks'])
  event.add('minecraft:nether_wood', [
    'minecraft:warped_stem',
    'minecraft:crimson_stem',
    'minecraft:stripped_warped_stem',
    'minecraft:stripped_crimson_stem',
  ])

  event.add('aether:aether_logs', [
    'aether:skyroot_log',
    'aether:skyroot_wood',
    'aether:stripped_skyroot_log',
    'aether:stripped_skyroot_wood',
    'deep_aether:yagroot_log',
    'deep_aether:yagroot_wood',
    'deep_aether:stripped_yagroot_log',
    'deep_aether:stripped_yagroot_wood',
    'deep_aether:sunroot_log',
    'deep_aether:sunroot_wood',
    'deep_aether:stripped_sunroot_log',
    'deep_aether:stripped_sunroot_wood',
    'deep_aether:cruderoot_log',
    'deep_aether:cruderoot_wood',
    'deep_aether:stripped_cruderoot_log',
    'deep_aether:stripped_cruderoot_wood',
    'deep_aether:conberry_log',
    'deep_aether:conberry_wood',
    'deep_aether:stripped_conberry_log',
    'deep_aether:stripped_conberry_wood',
    'deep_aether:roseroot_log',
    'deep_aether:roseroot_wood',
    'deep_aether:stripped_roseroot_log',
    'deep_aether:stripped_roseroot_wood',
  ])
})
