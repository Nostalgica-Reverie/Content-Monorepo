// 1.2 laid planks under mineshafts that cross a gap and 1.17 propped them on logs and chains.
// Before that a corridor simply ended in the air, and its first room had a dirt floor.
const PieceTypes = Java.loadClass('net.minecraft.core.registries.BuiltInRegistries').STRUCTURE_PIECE

NativeEvents.onEvent('net.neoforged.neoforge.event.level.ChunkEvent$Load', event => {
  if (global.TU < 5 || !event.isNewChunk() || event.level.dimension != 'minecraft:overworld') return
  const references = event.chunk.getAllReferences()
  if (references.isEmpty()) return
  const level = event.level
  const pos = event.chunk.pos
  level.server.scheduleInTicks(20, () => {
    references.entrySet().forEach(entry => {
      level.structureManager().fillStartsForStructure(entry.getKey(), entry.getValue(), start => {
        start.pieces.forEach(piece => {
          let type = String(PieceTypes.getKey(piece.type))
          if (type == 'minecraft:mscorridor' || type == 'minecraft:mscrossing') openFloor(level, pos, piece.boundingBox)
          else if (type == 'minecraft:msroom') dirtFloor(level, pos, piece.boundingBox)
        })
      })
    })
    sweepChains(level, pos)
  })
})

function sweepChains(level, pos) {
  const sections = level.getChunk(pos.x, pos.z).sections
  for (let i = 0; i < sections.length; i++) {
    if (!sections[i].maybeHas(state => state.block == Blocks.CHAIN)) continue
    for (let n = 0; n < 4096; n++) {
      if (sections[i].getBlockState(n & 15, n >> 8, (n >> 4) & 15).block != Blocks.CHAIN) continue
      level.setBlock(new BlockPos(pos.minBlockX + (n & 15), i * 16 + (n >> 8), pos.minBlockZ + ((n >> 4) & 15)), Blocks.CAVE_AIR.defaultBlockState(), 18)
    }
  }
}

function eachColumn(pos, box, action) {
  for (let x = Math.max(box.minX(), pos.minBlockX); x <= Math.min(box.maxX(), pos.maxBlockX); x++) {
    for (let z = Math.max(box.minZ(), pos.minBlockZ); z <= Math.min(box.maxZ(), pos.maxBlockZ); z++) action(x, z)
  }
}

function openFloor(level, pos, box) {
  const air = Blocks.CAVE_AIR.defaultBlockState()
  const floor = box.minY() - 1
  const blockAt = (x, y, z) => level.getBlockState(new BlockPos(x, y, z)).block
  const clear = (x, y, z) => level.setBlock(new BlockPos(x, y, z), air, 18)

  eachColumn(pos, box, (x, z) => {
    if (blockAt(x, floor, z) == Blocks.OAK_LOG) clear(x, floor, z)
    else if (blockAt(x, floor, z) != Blocks.OAK_PLANKS) return
    else clear(x, floor, z)

    if (blockAt(x, floor + 1, z) == Blocks.RAIL) clear(x, floor + 1, z)
    if (blockAt(x, floor + 2, z) == Blocks.CHAIN) clear(x, floor + 1, z)
    for (let y = floor + 2; blockAt(x, y, z) == Blocks.CHAIN; y++) clear(x, y, z)
    for (let y = floor - 1; blockAt(x, y, z) == Blocks.OAK_LOG; y--) clear(x, y, z)
  })
}

function dirtFloor(level, pos, box) {
  const dirt = Blocks.DIRT.defaultBlockState()
  eachColumn(pos, box, (x, z) => {
    let at = new BlockPos(x, box.minY(), z)
    let state = level.getBlockState(at)
    if (!state.isAir() && state.fluidState.isEmpty()) level.setBlock(at, dirt, 18)
  })
}
