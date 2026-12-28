const CREATIVE = 'rekindled.creative'
const unlock = (player, name) => {
  if (!player.creative && !player.tags.contains(CREATIVE)) player.unlockAdvancement(`minecraft:minecraft/${name}`)
}
const rideStarts = {}

NetworkEvents.dataReceived('rekindled:inventory_opened', event => unlock(event.player, 'takinginventory'))

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.living.AnimalTameEvent', event => {
  if (event.animal.type != 'minecraft:wolf') return
  const data = event.tamer.persistentData
  data.putInt('wolvesTamed', data.getInt('wolvesTamed') + 1)
  if (data.getInt('wolvesTamed') >= 5) unlock(event.tamer, 'leaderofthepack')
})

PlayerEvents.tick(event => {
  const player = event.player
  if (player.tickCount % 20 != 0) return
  // A world that has been in Creative mode never earns achievements again
  const world = event.server.persistentData
  if (player.creative) world.putBoolean('creative', true)
  if (world.getBoolean('creative')) player.addTag(CREATIVE)
  const vehicle = player.vehicle
  if (!vehicle || vehicle.type != 'minecraft:minecart') return delete rideStarts[player.uuid]
  const start = rideStarts[player.uuid] || (rideStarts[player.uuid] = { x: player.x, z: player.z })
  if (Math.hypot(player.x - start.x, player.z - start.z) >= 500) unlock(player, 'onarail')
})
