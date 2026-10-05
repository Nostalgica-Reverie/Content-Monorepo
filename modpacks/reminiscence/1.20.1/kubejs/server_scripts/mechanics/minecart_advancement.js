// Contributors: omo50
// Grants "On A Rail" after riding a minecart for 1000 blocks in one trip.

const REMI_MINECART_TARGET_DISTANCE = 1000
const REMI_minecartTravel = {}

PlayerEvents.tick(event => {
  const player = event.player
  if (!player || !player.isAlive()) return

  const vehicle = player.getVehicle()
  if (!vehicle || !vehicle.type.toString().includes('minecart')) {
    delete REMI_minecartTravel[player.uuid]
    return
  }

  const pos = player.blockPosition()
  const id = player.uuid

  if (!REMI_minecartTravel[id]) {
    REMI_minecartTravel[id] = {
      lastPos: pos,
      distance: 0
    }
    return
  }

  const data = REMI_minecartTravel[id]

  const dx = pos.x - data.lastPos.x
  const dy = pos.y - data.lastPos.y
  const dz = pos.z - data.lastPos.z

  data.distance += Math.sqrt(dx * dx + dy * dy + dz * dz)
  data.lastPos = pos

  if (data.distance >= REMI_MINECART_TARGET_DISTANCE) {
    player.runCommandSilent('advancement grant @s only minecraft:story/on_a_rail')
    delete REMI_minecartTravel[id]
  }
})
