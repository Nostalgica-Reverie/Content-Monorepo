// Chests that structures only got later: fortresses in 1.6, stronghold altars in 1.0
const EARLY = ['minecraft:chests/nether_bridge'].concat(global.TU < 7 ? ['minecraft:chests/stronghold_corridor'] : [])

NativeEvents.onEvent('net.neoforged.neoforge.event.level.ChunkEvent$Load', event => {
  if (!event.isNewChunk()) return
  const found = []
  event.chunk.blockEntities.forEach((pos, entity) => {
    if (entity.lootTable && EARLY.includes(String(entity.lootTable.location()))) found.push(pos)
  })
  if (!found.length) return
  const level = event.level
  level.server.scheduleInTicks(1, () => found.forEach(pos => {
    level.getBlockEntity(pos).setLootTable(null)
    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2)
  }))
})
