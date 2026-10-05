// priority: 670
// Contributors: omo50
// BetterEnd pickaxe, void log and void stone tags.

ServerEvents.tags('item', event => {
  event.add('minecraft:opal_pickaxe', 'betterend:terminite_pickaxe')
  event.add('minecraft:titanium_pickaxe', 'betterend:aeternium_pickaxe')

  event.add('betterend:void_logs', [
    'betterend:pythadendron_log', 'betterend:end_lotus_log', 'betterend:lacugrove_log',
    'betterend:dragon_tree_log', 'betterend:tenanea_log', 'betterend:helix_tree_log',
    'betterend:umbrella_tree_log', 'betterend:jellyshroom_log', 'betterend:lucernia_log',
    'betterend:pythadendron_wood', 'betterend:end_lotus_wood', 'betterend:lacugrove_wood',
    'betterend:dragon_tree_wood', 'betterend:tenanea_wood', 'betterend:helix_tree_wood',
    'betterend:umbrella_tree_wood', 'betterend:jellyshroom_wood', 'betterend:lucernia_wood',
  ])

  event.add('betterend:void_stone_types', [
    'quark:myalite',
    'quark:dusky_myalite',
    'betterend:flavolite',
    'betterend:violecite',
    'betterend:sulphuric_rock',
    'betterend:umbralith',
    'betterend:virid_jadestone',
    'betterend:azure_jadestone',
    'betterend:sandy_jadestone',
  ])
})
