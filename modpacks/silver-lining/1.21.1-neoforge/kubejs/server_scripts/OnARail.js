// Ported from Reminiscence 1.20.1 AchievementStuff.js
// The datapack's On a Rail has an impossible trigger, so it is granted here
const ON_A_RAIL = 'achievements:on_a_rail'
const ON_A_RAIL_DISTANCE = 1000

const minecartTravel = {}

PlayerEvents.tick(event => {
    const player = event.player
    const id = player.getStringUUID()
    const vehicle = player.getVehicle()

    if (!player.isAlive() || !vehicle || !String(vehicle.type).includes('minecart') || player.isAdvancementDone(ON_A_RAIL)) {
        delete minecartTravel[id]
        return
    }

    const pos = player.blockPosition()
    const travel = minecartTravel[id]

    if (!travel) {
        minecartTravel[id] = { lastPos: pos, distance: 0 }
        return
    }

    travel.distance += Math.sqrt(pos.distSqr(travel.lastPos))
    travel.lastPos = pos

    if (travel.distance >= ON_A_RAIL_DISTANCE) {
        player.unlockAdvancement(ON_A_RAIL)
        delete minecartTravel[id]
    }
})
