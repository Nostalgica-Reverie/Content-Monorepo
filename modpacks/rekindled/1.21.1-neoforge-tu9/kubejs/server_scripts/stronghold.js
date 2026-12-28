// Strongholds had no portal room before 1.0, so TU5's corridor to it ends in stone
const BuiltInRegistries = Java.loadClass('net.minecraft.core.registries.BuiltInRegistries')
const PORTAL_ROOM = 'minecraft:shpr'

NativeEvents.onEvent('net.neoforged.neoforge.event.level.ChunkEvent$Load', event => {
  if (global.TU >= 7 || !event.isNewChunk()) return
  const rooms = []
  event.chunk.getAllStarts().values().forEach(start => {
    start.pieces.forEach(piece => {
      if (String(BuiltInRegistries.STRUCTURE_PIECE.getKey(piece.type)) == PORTAL_ROOM) rooms.push(piece.boundingBox)
    })
  })
  if (!rooms.length) return

  const level = event.level
  level.server.scheduleInTicks(20, () => rooms.forEach(room => {
    for (let x = room.minX(); x <= room.maxX(); x++) {
      for (let y = room.minY(); y <= room.maxY(); y++) {
        for (let z = room.minZ(); z <= room.maxZ(); z++) level.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState(), 18)
      }
    }
  }))
})
