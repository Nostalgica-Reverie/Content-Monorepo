// TU8 made sure every new Nether had a fortress with a blaze spawner and nether wart. The layout is
// random, so it is rolled again until both are inside the border, before any terrain is built on it.
const NETHER_LIMIT = 144
const LAYOUT_TRIES = 200
const NEEDED_ROOMS = ['minecraft:nemt', 'minecraft:necsr']
const ChunkStatus = Java.loadClass('net.minecraft.world.level.chunk.status.ChunkStatus')
const Registries = Java.loadClass('net.minecraft.core.registries.Registries')
const FortressPieces = Java.loadClass('net.minecraft.core.registries.BuiltInRegistries').STRUCTURE_PIECE

function insideBorder(box) {
  return box.minX() >= -NETHER_LIMIT && box.minZ() >= -NETHER_LIMIT && box.maxX() < NETHER_LIMIT && box.maxZ() < NETHER_LIMIT
}

function hasNeededRooms(start) {
  const reachable = []
  for (const piece of start.pieces) {
    if (insideBorder(piece.boundingBox)) reachable.push(String(FortressPieces.getKey(piece.type)))
  }
  return NEEDED_ROOMS.every(room => reachable.includes(room))
}

function secureFortress(level) {
  const registries = level.registryAccess()
  const structures = registries.registryOrThrow(Registries.STRUCTURE)
  const fortress = structures.get(ID.mc('fortress'))
  const source = level.chunkSource
  const placement = registries.registryOrThrow(Registries.STRUCTURE_SET).get(ID.mc('nether_complexes')).placement()
  const rings = source.generatorState.getRingPositionsFor(placement)
  if (!rings || rings.isEmpty()) return
  const pos = rings.get(0)
  const chunk = level.getChunk(pos.x, pos.z, ChunkStatus.STRUCTURE_STARTS, true)
  const current = chunk.getStartForStructure(fortress)
  if (chunk.persistedStatus != ChunkStatus.STRUCTURE_STARTS || !current || hasNeededRooms(current)) return

  const generator = source.generator
  const seed = Math.abs(level.seed % 1000000000)
  for (let i = 1; i <= LAYOUT_TRIES; i++) {
    let start = fortress.generate(registries, generator, generator.biomeSource, source.randomState(), level.getStructureManager(), seed + i, pos, 0, level, biome => true)
    if (!start.isValid() || !hasNeededRooms(start)) continue
    chunk.setStartForStructure(fortress, start)
    return
  }
  console.error(`No complete fortress layout found at ${pos}`)
}

ServerEvents.loaded(event => {
  if (global.TU >= 7) secureFortress(event.server.getLevel('minecraft:the_nether'))
})
