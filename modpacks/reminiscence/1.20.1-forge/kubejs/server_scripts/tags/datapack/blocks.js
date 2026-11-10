// priority: 804
// Contributors: omo50
// Block tag changes ported from the Paxi datapacks

ServerEvents.tags('block', event => {
  event.add('caverns_and_chasms:azalea_logs', [
    'quark:azalea_log',
    'quark:stripped_azalea_log',
    'quark:azalea_wood',
    'quark:stripped_azalea_wood',
  ])
  event.add('minecraft:mud_replaceable', [
    '#minecraft:base_stone_overworld',
    '#minecraft:cave_vines',
    '#minecraft:dirt',
  ])

  // Replaced outright: the mod entries are dropped.
  event.removeAll('nullscape:amethyst_cut')
  event.add('nullscape:amethyst_cut', ['minecraft:end_stone', 'kubejs:abyss_stone'])
  event.removeAll('nullscape:amethyst_dx')
  event.add('nullscape:amethyst_dx', [
    'minecraft:amethyst_block',
    'minecraft:budding_amethyst',
    'minecraft:basalt',
    'minecraft:blackstone',
    'minecraft:end_stone',
    'kubejs:abyss_stone',
  ])
  event.removeAll('nullscape:brain_coral')
  event.add('nullscape:brain_coral', 'kubejs:abyss_stone')
  event.removeAll('nullscape:coral')
  event.add('nullscape:coral', ['kubejs:nullstone', 'kubejs:abyss_stone'])
  event.removeAll('nullscape:dead_corals')
  event.add('nullscape:dead_corals', ['kubejs:nullstone', 'kubejs:abyss_stone'])

  // Tags other data refers to by id; get() creates them if no mod does.
  const created = [
    'caverns_and_chasms:ignore_rail_placement',
  ]
  created.forEach(tag => event.get(tag))
})
