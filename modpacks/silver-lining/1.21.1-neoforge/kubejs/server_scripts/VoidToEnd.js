// Ported from Reminiscence 1.20.1 VoidEnteringMechanics.js
// Falling out of the Overworld or Nether drops you onto an outer End island
const VOID_END_DIMENSION = 'minecraft:the_end'
const VOID_TRIGGER_DEPTH = 11
const VOID_MAX_ATTEMPTS = 50
const voidSearchingPlayers = []

// Deterministic per-chunk hash, so the same fall spot always picks the same island
function voidChunkHash(x, z) {
    let hash = Math.imul(x, 374761393)
    hash = Math.imul(hash ^ Math.imul(z, 668265263), 1274126177)

    hash ^= hash >>> 13
    hash = Math.imul(hash, 2246822519)
    hash ^= hash >>> 16
    hash = Math.imul(hash, 3266489917)
    hash ^= hash >>> 13
    hash ^= hash >>> 16

    return hash >>> 0
}

function voidArrivalEffects(player, server) {
    const name = player.name.string
    server.runCommandSilent(`effect give ${name} slow_falling 10 1 true`)
    server.runCommandSilent(`effect give ${name} resistance 5 5 true`)
    server.runCommandSilent(`tellraw @a {"color":"light_purple","text":"${name} has left reality"}`)
    server.runCommandSilent(`execute at ${name} run playsound minecraft:block.portal.travel master ${name} ~ ~ ~ 1 0.6`)
}

function stopVoidSearch(uuid) {
    const index = voidSearchingPlayers.indexOf(uuid)
    if (index !== -1) voidSearchingPlayers.splice(index, 1)
}

function isVoidStandable(level, x, y, z) {
    return !level.getBlock(x, y, z).blockState.isAir()
        && level.getBlock(x, y + 1, z).blockState.isAir()
        && level.getBlock(x, y + 2, z).blockState.isAir()
}

function searchEndAttempt(player, server, uuid, hash, attempt) {
    if (attempt >= VOID_MAX_ATTEMPTS) {
        server.runCommandSilent(`execute in ${VOID_END_DIMENSION} run tp ${player.name.string} 1000 80 0`)
        voidArrivalEffects(player, server)
        stopVoidSearch(uuid)
        return
    }

    let x = ((hash % 2000 + attempt * 137) % 4000) - 2000
    let z = ((Math.floor(hash / 2000) % 2000 + attempt * 251) % 4000) - 2000

    // Keep destinations away from the central island
    if (Math.abs(x) < 800 && Math.abs(z) < 800) {
        x += x >= 0 ? 1000 : -1000
        z += z >= 0 ? 1000 : -1000
    }

    const chunkX = Math.floor(x / 16)
    const chunkZ = Math.floor(z / 16)
    server.runCommandSilent(`execute in ${VOID_END_DIMENSION} run forceload add ${chunkX} ${chunkZ}`)

    server.scheduleInTicks(2, () => {
        const level = server.getLevel(VOID_END_DIMENSION)
        let landingY = null

        for (let y = 140; y > 20; y--) {
            if (isVoidStandable(level, x, y, z)) {
                landingY = y + 1
                break
            }
        }

        if (landingY !== null) {
            server.runCommandSilent(`execute in ${VOID_END_DIMENSION} run tp ${player.name.string} ${x} ${landingY} ${z}`)
            voidArrivalEffects(player, server)
        }

        server.runCommandSilent(`execute in ${VOID_END_DIMENSION} run forceload remove ${chunkX} ${chunkZ}`)

        if (landingY === null) {
            server.scheduleInTicks(1, () => searchEndAttempt(player, server, uuid, hash, attempt + 1))
        } else {
            stopVoidSearch(uuid)
        }
    })
}

function findSafeEndSpot(player, server) {
    const uuid = player.getStringUUID()
    if (voidSearchingPlayers.includes(uuid)) return

    voidSearchingPlayers.push(uuid)
    const hash = voidChunkHash(Math.floor(player.x / 16), Math.floor(player.z / 16))
    searchEndAttempt(player, server, uuid, hash, 0)
}

EntityEvents.beforeHurt(event => {
    const player = event.player
    if (!player || !voidSearchingPlayers.includes(player.getStringUUID())) return

    if (event.source.type().msgId() == 'outOfWorld') {
        event.cancel()
    }
})

PlayerEvents.tick(event => {
    const player = event.player
    const level = player.level

    if (String(level.dimension) != VOID_END_DIMENSION && player.y < level.minBuildHeight - VOID_TRIGGER_DEPTH) {
        findSafeEndSpot(player, event.server)
    }
})
