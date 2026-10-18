// priority: 730
// Contributors: omo50
// Assorted item tag changes that don't belong to a bigger group.

ServerEvents.tags('item', event => {
  event.removeAll('caverns_and_chasms:experience_boost_items')

  event.remove('supplementaries:ropes', 'supplementaries:rope')
  event.remove('forge:ropes', 'supplementaries:rope')

  // Work-in-progress content
  event.add('minecraft:wip', [
    'naturalist:duck',
    'naturalist:cooked_duck',
    'naturalist:bear_spawn_egg',
    'naturalist:firefly_spawn_egg',
    'naturalist:coral_snake_spawn_egg',
    'naturalist:rattlesnake_spawn_egg',
    'naturalist:bluejay_spawn_egg',
    'naturalist:cardinal_spawn_egg',
    'naturalist:canary_spawn_egg',
    'naturalist:robin_spawn_egg',
    'naturalist:finch_spawn_egg',
    'naturalist:caterpillar_spawn_egg',
    'naturalist:rhino_spawn_egg',
    'naturalist:lion_spawn_egg',
    'naturalist:elephant_spawn_egg',
    'naturalist:zebra_spawn_egg',
    'naturalist:hippo_spawn_egg',
    'naturalist:vulture_spawn_egg',
    'naturalist:dragonfly_spawn_egg',
    'naturalist:catfish_spawn_egg',
    'naturalist:bass_spawn_egg',
    'naturalist:lizard_spawn_egg',
    'naturalist:duck_spawn_egg',
  ])

  event.add('minecraft:piglin_loved', ['aether:golden_ring', 'aether:golden_pendant'])
})
