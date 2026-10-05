// Contributors: omo50
// Falling below y -75 in the Overworld or Nether drops the player onto a random
// (deterministic per chunk) End island instead of killing them.

const REMI_END_DIM = "minecraft:the_end"
const REMI_voidSearchingPlayers = []

// Hash function for chunk coordinates (makes the teleportation deterministic)
function REMI_chunkHash(x, z) {
  // Mix X and Z together first
  let hash = Math.imul(x, 374761393)
  hash = Math.imul(hash ^ Math.imul(z, 668265263), 1274126177)

  // Avalanche the bits
  hash ^= hash >>> 13
  hash = Math.imul(hash, 2246822519)
  hash ^= hash >>> 16
  hash = Math.imul(hash, 3266489917)
  hash ^= hash >>> 13
  hash ^= hash >>> 16

  return hash >>> 0
}

// Aesthetic & gameplay effects after teleportation
function REMI_voidArrivalEffects(player, server) {
  server.runCommandSilent(`effect give ${player.name.string} slow_falling 10 1 true`)
  server.runCommandSilent(`effect give ${player.name.string} resistance 5 5 true`)
  server.runCommandSilent(`tellraw @a {"color":"light_purple","text":"${player.name.string} has left reality"}`)
  server.runCommandSilent(`execute at ${player.name.string} run playsound minecraft:block.portal.travel master ${player.name.string} ~ ~ ~ 1 0.6`)
}

// Remove player uuid from searching array
function REMI_stopVoidSearch(uuid) {
  const index = REMI_voidSearchingPlayers.indexOf(uuid)

  if (index !== -1) {
    REMI_voidSearchingPlayers.splice(index, 1)
  }
}

function REMI_searchEndAttempt(player, server, uuid, hash, attempt) {
  // No valid location found after 50 attempts
  if (attempt >= 50) {
    server.runCommandSilent(`execute in minecraft:the_end run tp ${player.name.string} 1000 80 0`)

    REMI_voidArrivalEffects(player, server)
    REMI_stopVoidSearch(uuid)

    return
  }

  // Split the hash into smaller values
  const hashX = hash % 2000
  const hashZ = Math.floor(hash / 2000) % 2000

  // Create different deterministic coordinates for each attempt
  let x = ((hashX + attempt * 137) % 4000) - 2000
  let z = ((hashZ + attempt * 251) % 4000) - 2000

  // Keep destinations away from the central End island
  if (Math.abs(x) < 800 && Math.abs(z) < 800) {
    x += x >= 0 ? 1000 : -1000
    z += z >= 0 ? 1000 : -1000
  }

  // Determine the chunk containing this block
  const chunkX = Math.floor(x / 16)
  const chunkZ = Math.floor(z / 16)

  // Forceload the chunk containing the block being tested
  server.runCommandSilent(`execute in minecraft:the_end run forceload add ${chunkX} ${chunkZ}`)

  // Give the chunk time to load/generate
  server.scheduleInTicks(2, () => {
    const level = server.getLevel(REMI_END_DIM)

    // Check for safe y-level
    for (let y = 140; y > 20; y--) {
      let block = level.getBlock(x, y, z)

      if (block && block.id != "minecraft:air" && block.id != "minecraft:cave_air" && block.id != "minecraft:void_air") {
        let above = level.getBlock(x, y + 1, z)
        let above2 = level.getBlock(x, y + 2, z)

        // Check that both blocks occupied by the player are empty
        if (above && above2 && (above.id == "minecraft:air" || above.id == "minecraft:cave_air" || above.id == "minecraft:void_air") && (above2.id == "minecraft:air" || above2.id == "minecraft:cave_air" || above2.id == "minecraft:void_air")) {

          // Teleport to the safe location & run commands
          server.runCommandSilent(`execute in minecraft:the_end run tp ${player.name.string} ${x} ${y + 1} ${z}`)
          REMI_voidArrivalEffects(player, server)

          // Remove the forceload
          server.runCommandSilent(`execute in minecraft:the_end run forceload remove ${chunkX} ${chunkZ}`)
          REMI_stopVoidSearch(uuid)

          return
        }
      }
    }

    // Remove the forceload
    server.runCommandSilent(`execute in minecraft:the_end run forceload remove ${chunkX} ${chunkZ}`)

    // Start the next attempt
    server.scheduleInTicks(1, () => {
      REMI_searchEndAttempt(player, server, uuid, hash, attempt + 1)
    })
  })
}

function REMI_findSafeEndSpot(player, server) {
  const uuid = player.uuid.toString()

  // Don't start another search unless player is already searching
  if (REMI_voidSearchingPlayers.includes(uuid)) {
    return
  }

  // Add this player to the searching array
  REMI_voidSearchingPlayers.push(uuid)

  // Determining which chunk the player is in
  const chunkX = Math.floor(player.x / 16)
  const chunkZ = Math.floor(player.z / 16)

  const hash = REMI_chunkHash(chunkX, chunkZ)

  // Start the first attempt
  REMI_searchEndAttempt(player, server, uuid, hash, 0)
}

// Prevent players from getting hurt by the void when searching
EntityEvents.hurt(event => {
  const player = event.player

  if (!player) {
    return
  }

  const uuid = player.uuid.toString()

  if (!REMI_voidSearchingPlayers.includes(uuid)) {
    return
  }

  if (event.source.type().msgId() == "outOfWorld") {
    event.cancel()
  }
})

// Generate gateway island (since Obsidian platform never generates due to lack of portal)
function REMI_generateEndGatewayIsland(server) {
  // Check if the island has already been generated
  if (server.persistentData.getBoolean("gatewayIslandGenerated")) {
    console.log("Gateway island has already been generated.")
    return
  }

  // Mark as generated immediately so another login can't trigger it
  server.persistentData.putBoolean("gatewayIslandGenerated", true)

  server.runCommandSilent(`execute in minecraft:the_end run forceload add 96 0`)
  
  server.scheduleInTicks(20, () => {
    server.runCommandSilent(`execute in minecraft:the_end run place feature minecraft:end_island 100 48 0`)
    console.log("End gateway island generated!")
  })

  server.scheduleInTicks(100, () => {
    server.runCommandSilent(`execute in minecraft:the_end run forceload remove 96 0`)
  })
}

ServerEvents.loaded(event => {
  REMI_generateEndGatewayIsland(event.server)
})

PlayerEvents.tick(event => {
  const player = event.player
  const server = event.server

  // Initiate teleportation process if the player falls below -75 in the Overworld or Nether
  if (player.level.dimension != REMI_END_DIM && player.y < -75) {
    REMI_findSafeEndSpot(player, server)
  }
})
