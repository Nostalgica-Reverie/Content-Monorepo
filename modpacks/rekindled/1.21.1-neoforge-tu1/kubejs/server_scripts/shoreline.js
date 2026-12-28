// The land already sinks over the last 32 blocks, but reaches the edge above or below the flat
// sea bed outside and leaves a straight step there. This brings both to the same level.
const RIM = 432
const SEA_BED = 53
const GROUND = ['STONE', 'DIRT', 'GRASS_BLOCK', 'SAND', 'SANDSTONE', 'GRAVEL', 'CLAY', 'COAL_ORE', 'IRON_ORE'].map(name => Blocks[name])
const LOOSE = ['SNOW', 'SHORT_GRASS', 'FERN', 'DEAD_BUSH', 'DANDELION', 'POPPY', 'BROWN_MUSHROOM', 'RED_MUSHROOM', 'SUGAR_CANE', 'CACTUS', 'VINE', 'LILY_PAD', 'CARVED_PUMPKIN',
  'OAK_LOG', 'BIRCH_LOG', 'SPRUCE_LOG', 'OAK_LEAVES', 'BIRCH_LEAVES', 'SPRUCE_LEAVES'].map(name => Blocks[name])

NativeEvents.onEvent('net.neoforged.neoforge.event.level.ChunkEvent$Load', event => {
  if (!event.isNewChunk() || event.level.dimension != 'minecraft:overworld') return
  const pos = event.chunk.pos
  const reach = Math.max(-pos.minBlockX, pos.maxBlockX + 1, -pos.minBlockZ, pos.maxBlockZ + 1)
  if (reach <= RIM - 32 || reach > RIM) return
  const level = event.level
  level.server.scheduleInTicks(1, () => {
    for (let x = pos.minBlockX; x <= pos.maxBlockX; x++) {
      for (let z = pos.minBlockZ; z <= pos.maxBlockZ; z++) {
        let edge = Math.min(x + RIM, RIM - 1 - x, z + RIM, RIM - 1 - z)
        if (edge < 32) slope(level, x, z, edge)
      }
    }
  })
})

const among = (list, block) => list.some(each => each == block)

function slope(level, x, z, edge) {
  const sea = global.TU < 5 ? 64 : 63
  const highest = SEA_BED + Math.floor(edge / 2 + edge * edge / 48)
  const lowest = SEA_BED - Math.floor(edge * 0.7)
  const set = (y, block) => level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), 18)
  const plants = []

  let y = level.getHeight('WORLD_SURFACE', x, z) - 1
  let top = null
  for (; y > 20; y--) {
    let block = level.getBlockState(new BlockPos(x, y, z)).block
    if (among(GROUND, block)) { top = block; break }
    if (among(LOOSE, block)) plants.push(y)
    else if (block != Blocks.AIR && block != Blocks.CAVE_AIR && block != Blocks.WATER && block != Blocks.ICE) return
  }
  if (!top || y >= lowest && y <= highest) return

  const bed = top == Blocks.SAND ? Blocks.SAND : Blocks.DIRT
  if (y < lowest) {
    while (++y <= lowest) set(y, bed)
    return
  }
  plants.forEach(plant => set(plant, plant < sea ? Blocks.WATER : Blocks.AIR))
  for (; y > highest; y--) set(y, y < sea ? Blocks.WATER : Blocks.AIR)
  set(highest, highest >= sea - 1 ? top : bed)
}
