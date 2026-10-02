const TARGET_DISTANCE = 1000 

let travelData = {}

PlayerEvents.tick(event => {
    const player = event.player
    if (!player || !player.isAlive()) return

    const vehicle = player.getVehicle()
    if (!vehicle || !vehicle.type.toString().includes("minecart")) {
        delete travelData[player.uuid]
        return
    }

    const pos = player.blockPosition()
    const id = player.uuid

    if (!travelData[id]) {
        travelData[id] = {
            lastPos: pos,
            distance: 0
        }
        return
    }

    const data = travelData[id]

    const dx = pos.x - data.lastPos.x
    const dy = pos.y - data.lastPos.y
    const dz = pos.z - data.lastPos.z

    const dist = Math.sqrt(dx * dx + dy * dy + dz * dz)
    data.distance += dist

    data.lastPos = pos

    if (data.distance >= TARGET_DISTANCE) {
        player.runCommandSilent("advancement grant @s only minecraft:story/on_a_rail")
        delete travelData[id]
    }
})