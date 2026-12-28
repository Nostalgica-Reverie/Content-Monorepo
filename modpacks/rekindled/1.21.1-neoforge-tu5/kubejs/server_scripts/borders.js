// The console's edges: 864 blocks across, a third of that in the Nether behind bedrock, 192 in the End
const SIZES = { 'minecraft:overworld': 864, 'minecraft:the_nether': 288, 'minecraft:the_end': 192 }
const BorderPacket = Java.loadClass('net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket')
const DragonFight = Java.loadClass('net.minecraft.world.level.dimension.end.EndDragonFight')
const FightData = Java.loadClass('net.minecraft.world.level.dimension.end.EndDragonFight$Data')
const Optional = Java.loadClass('java.util.Optional')
const ArrayList = Java.loadClass('java.util.ArrayList')
const NETHER_EDGE = 144

ServerEvents.loaded(event => {
  const server = event.server
  const levels = [server.overworld()]
  server.allLevels.forEach(level => { if (level != levels[0]) levels.push(level) })
  levels.forEach(level => {
    let size = SIZES[String(level.dimension)]
    if (!size) return
    let border = level.worldBorder
    border.setCenter(0, 0)
    border.setSize(size)
    border.setWarningBlocks(0)
    border.setWarningTime(0)
  })

  // No gateways: the islands they lead to lie past the edge
  const end = server.getLevel('minecraft:the_end')
  const fight = end && end.dragonFight
  if (!fight) return
  const old = fight.saveData()
  end.setDragonFight(new DragonFight(end, end.seed, new FightData(old.needsStateScanning(), old.dragonKilled(), old.previouslyKilled(), old.isRespawning(), old.dragonUUID(), old.exitPortalLocation(), Optional.of(new ArrayList()))))
})

// The game only ever tells players about the Overworld's border
const sendBorder = player => player.connection.send(new BorderPacket(player.level.worldBorder))
PlayerEvents.loggedIn(event => sendBorder(event.player))
PlayerEvents.respawned(event => sendBorder(event.player))
NativeEvents.onEvent('net.neoforged.neoforge.event.entity.player.PlayerEvent$PlayerChangedDimensionEvent', event => sendBorder(event.entity))

PlayerEvents.tick(event => {
  const player = event.player
  if (player.tickCount % 20 != 0 || player.spectator) return
  const border = player.level.worldBorder
  if (border.isWithinBounds(player.x, player.z)) return
  const back = border.clampToBounds(player.x, player.y, player.z)
  player.server.runCommandSilent(`execute in ${player.level.dimension} run tp ${player.username} ${back.x} ${back.y} ${back.z}`)
})

NativeEvents.onEvent('net.neoforged.neoforge.event.level.ChunkEvent$Load', event => {
  if (!event.isNewChunk() || event.level.dimension != 'minecraft:the_nether') return
  const chunk = event.chunk
  const minX = chunk.pos.minBlockX
  const minZ = chunk.pos.minBlockZ
  const last = NETHER_EDGE - 16
  if (Math.max(minX, minZ) > last || Math.min(minX, minZ) < -NETHER_EDGE) return
  if (Math.max(minX, minZ) != last && Math.min(minX, minZ) != -NETHER_EDGE) return

  const bedrock = Blocks.BEDROCK.defaultBlockState()
  const sections = chunk.sections
  for (let x = 0; x < 16; x++) {
    for (let z = 0; z < 16; z++) {
      let depth = Math.min(minX + x + NETHER_EDGE, NETHER_EDGE - 1 - minX - x, minZ + z + NETHER_EDGE, NETHER_EDGE - 1 - minZ - z)
      if (depth > 4) continue
      for (let y = 0; y < sections.length * 16; y++) {
        if (depth <= Math.floor(Math.random() * 5)) sections[y >> 4].setBlockState(x, y & 15, z, bedrock, false)
      }
    }
  }
})
