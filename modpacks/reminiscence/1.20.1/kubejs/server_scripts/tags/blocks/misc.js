// Contributors: omo50
// Assorted block tag changes.

ServerEvents.tags('block', event => {
  event.add('moderner_beta:overworld_carver_replaceables', [
    'kubejs:fired_bricks',
    'kubejs:fired_cobblestone',
    'kubejs:fired_fieldstone',
  ])

  event.add('forge:storage_blocks', 'aether:enchanted_gravitite')

  // End portal frames can be mined (see mechanics/end_portal_frames.js)
  event.add('minecraft:end_portal_frame', 'minecraft:end_portal_frame')
  event.add('minecraft:mineable/pickaxe', 'minecraft:end_portal_frame')

  // Sculk sensors are mined with a pickaxe instead of a hoe
  event.remove('minecraft:mineable/hoe', 'minecraft:sculk_sensor')
  event.add('minecraft:mineable/pickaxe', 'minecraft:sculk_sensor')
})
