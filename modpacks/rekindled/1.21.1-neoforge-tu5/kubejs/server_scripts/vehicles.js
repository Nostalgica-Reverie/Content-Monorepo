// Server half of client_scripts/vehicles.js
const OldBoatCrash = Java.loadClass('creepereater.l4jaddons.features.oakboat.BoatCrash')
const MAX_BOATS = 20

NetworkEvents.dataReceived('rekindled_boat_crash', event => {
  const boat = event.player.vehicle
  if (boat && boat.type == 'minecraft:boat') OldBoatCrash.breakBoat(boat)
})

// Players ended up on top of the vehicle until TU14
NetworkEvents.dataReceived('rekindled_leave_vehicle', event => {
  const player = event.player
  const ride = player.vehicle
  if (!ride) return
  player.setShiftKeyDown(false)
  player.stopRiding()
  player.teleportTo(ride.x, ride.boundingBox.maxY, ride.z)
})

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.EntityMountEvent', event => {
  const rider = event.entityMounting
  if (event.level.isClientSide() || !event.isDismounting() || !rider.player) return
  if (rider.isShiftKeyDown() && rider.isAlive() && event.entityBeingMounted.isAlive()) event.setCanceled(true)
})

// TU12 raised the limit to 40 and added the message
ItemEvents.rightClicked('minecraft:oak_boat', event => {
  let boats = 0
  for (const level of event.server.allLevels) boats += level.getEntities().filter(entity => entity.type == 'minecraft:boat').length
  if (boats >= MAX_BOATS) event.cancel()
})
