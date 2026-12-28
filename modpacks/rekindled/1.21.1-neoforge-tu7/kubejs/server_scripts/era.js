EntityEvents.checkSpawn(event => {
  if (event.entity.living && !global.hasMob(event.entity.type)) event.cancel()
})

EntityEvents.spawned(event => {
  const entity = event.entity
  if (entity.living && !entity.player && entity.type != 'minecraft:armor_stand' && !global.hasMob(entity.type)) event.cancel()
})
