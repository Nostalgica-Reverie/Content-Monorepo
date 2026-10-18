// Contributors: omo50
// Strips gear from mobs as they spawn.

EntityEvents.spawned(event => {
  const type = event.entity.type.toString()

  // No vex swords
  if (type == 'minecraft:vex') {
    event.entity.setItemSlot(0, 'minecraft:air')
  }

  // No evoker armor
  if (type == 'minecraft:evoker') {
    event.entity.setItemSlot(5, 'minecraft:air')
  }
})
