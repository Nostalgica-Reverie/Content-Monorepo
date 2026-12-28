// Block behaviour that later versions added, by the title update that brought it:
// fences joining solid blocks (TU7), redstone opening gates (TU9), corner stairs (TU12), repeater locking (TU19)
const FenceGate = Java.loadClass('net.minecraft.world.level.block.FenceGateBlock')
const CrossBlock = Java.loadClass('net.minecraft.world.level.block.CrossCollisionBlock')
const Stairs = Java.loadClass('net.minecraft.world.level.block.StairBlock')
const Repeater = Java.loadClass('net.minecraft.world.level.block.RepeaterBlock')
const Diode = Java.loadClass('net.minecraft.world.level.block.DiodeBlock')
const Wire = Java.loadClass('net.minecraft.world.level.block.RedStoneWireBlock')
const StairsShape = Java.loadClass('net.minecraft.world.level.block.state.properties.StairsShape')
const SideFacing = Java.loadClass('net.minecraft.world.level.block.HorizontalDirectionalBlock')
const StateProperties = Java.loadClass('net.minecraft.world.level.block.state.properties.BlockStateProperties')
const BlockTagKeys = Java.loadClass('net.minecraft.tags.BlockTags')
const BlockTest = Java.loadClass('net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate')

const OLD_BLOCKS = BlockTagKeys.create('rekindled:old_behaviour')
const SIDES = [Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST]
// One call into the game, because this runs for every block update in the world
const NEAR_OLD_BLOCKS = BlockTest['anyOf(java.util.List)']([BlockPos.ZERO].concat(SIDES.map(side => BlockPos.ZERO.relative(side))).map(offset => BlockTest.matchesTag(offset, OLD_BLOCKS)))
const FENCE_SIDES = [
  [CrossBlock.NORTH, Direction.NORTH],
  [CrossBlock.EAST, Direction.EAST],
  [CrossBlock.SOUTH, Direction.SOUTH],
  [CrossBlock.WEST, Direction.WEST]
]
// Tells clients, but doesn't make the neighbours change shape again
const QUIET = 18

const toStraighten = {}
const lockedRepeaters = {}
const pours = {}

ServerEvents.tags('block', event => {
  event.add('rekindled:old_behaviour', ['minecraft:repeater', '#minecraft:stairs'])
  if (global.TU < 7) event.add('rekindled:old_behaviour', 'minecraft:oak_fence')
  if (global.TU < 9) event.add('rekindled:old_behaviour', 'minecraft:oak_fence_gate')
})

const positionKey = (level, pos) => `${level.dimension} ${pos.x} ${pos.y} ${pos.z}`

const joinsFence = (level, pos, side) => {
  const beside = pos.relative(side)
  if (!level.isLoaded(beside)) return false
  const state = level.getBlockState(beside)
  if (state.block == Blocks.OAK_FENCE) return true
  return state.block == Blocks.OAK_FENCE_GATE && FenceGate.connectsToDirection(state, side)
}

const loosenFence = (level, pos) => {
  const state = level.getBlockState(pos)
  if (state.block != Blocks.OAK_FENCE) return
  let fixed = state
  FENCE_SIDES.forEach(pair => {
    if (fixed.getValue(pair[0]) && !joinsFence(level, pos, pair[1])) fixed = fixed.cycle(pair[0])
  })
  if (fixed != state) level.setBlock(pos, fixed, QUIET)
}

const straighten = (level, pos) => {
  const state = level.getBlockState(pos)
  if (!state.hasProperty(Stairs.SHAPE)) return loosenFence(level, pos)
  if (state.getValue(Stairs.SHAPE) != StairsShape.STRAIGHT) level.setBlock(pos, state.setValue(Stairs.SHAPE, StairsShape.STRAIGHT), QUIET)
}

// A gate that already knows about the signal has no reason to move
const ignoreSignal = (level, pos, state) => {
  const powered = level.hasNeighborSignal(pos)
  if (state.getValue(FenceGate.POWERED) != powered) level.setBlock(pos, state.cycle(FenceGate.POWERED), QUIET)
}

const repeaterInput = (level, pos, state) => {
  const side = state.getValue(SideFacing.FACING)
  const behind = pos.relative(side)
  if (level.getSignal(behind, side) > 0) return true
  const source = level.getBlockState(behind)
  return source.block == Blocks.REDSTONE_WIRE && source.getValue(Wire.POWER) > 0
}

// The game skips a locked repeater, so its delay and output are run here
const runLocked = (level, pos, state) => {
  const key = positionKey(level, pos)
  if (lockedRepeaters[key] || !state.block.isLocked(level, pos, state)) return
  if (state.getValue(Diode.POWERED) == repeaterInput(level, pos, state)) return
  lockedRepeaters[key] = true
  level.server.scheduleInTicks(state.getValue(Repeater.DELAY) * 2, () => {
    delete lockedRepeaters[key]
    if (!level.isLoaded(pos)) return
    const now = level.getBlockState(pos)
    if (now.block != Blocks.REPEATER || !now.block.isLocked(level, pos, now)) return
    const changed = now.cycle(Diode.POWERED)
    level.setBlock(pos, changed, 2)
    runLocked(level, pos, changed)
  })
}

// Blocks never held water. A bucket fills the space beside them, or stays full if there is none.
BlockEvents.rightClicked(event => {
  if (event.item.id != 'minecraft:water_bucket') return
  const clicked = event.block
  const beside = clicked.offset(event.facing)
  const pour = { player: event.player, time: event.level.time, beside: null }
  if (!clicked.properties.get('waterlogged')) {
    pours[positionKey(event.level, beside.pos)] = pour
    return
  }
  if (beside.blockState.canBeReplaced()) pour.beside = beside.pos
  pours[positionKey(event.level, clicked.pos)] = pour
})

const dryOut = (level, pos, state) => {
  level.setBlock(pos, state.cycle(StateProperties.WATERLOGGED), QUIET)
  const key = positionKey(level, pos)
  const pour = pours[key]
  delete pours[key]
  if (!pour || level.time - pour.time > 5) return
  if (pour.beside) return level.setBlock(pour.beside, Blocks.WATER.defaultBlockState(), 3)
  level.server.scheduleInTicks(1, () => {
    if (pour.player.mainHandItem.id == 'minecraft:bucket') pour.player.setMainHandItem('minecraft:water_bucket')
  })
}

const beforeUpdate = (level, pos) => {
  const state = level.getBlockState(pos)
  if (!state['is(net.minecraft.tags.TagKey)'](OLD_BLOCKS)) return
  if (state.block == Blocks.REPEATER) return runLocked(level, pos, state)
  if (state.block == Blocks.OAK_FENCE_GATE) return ignoreSignal(level, pos, state)
  toStraighten[positionKey(level, pos)] = { level: level, pos: pos.immutable() }
}

NativeEvents.onEvent('net.neoforged.neoforge.event.level.BlockEvent$NeighborNotifyEvent', event => {
  const level = event.level
  const pos = event.pos
  const state = event.state
  if (state.hasProperty(StateProperties.WATERLOGGED) && state.getValue(StateProperties.WATERLOGGED)) dryOut(level, pos, state)
  if (!NEAR_OLD_BLOCKS.test(level, pos)) return
  beforeUpdate(level, pos)
  SIDES.forEach(side => beforeUpdate(level, pos.relative(side)))
})

// Shapes change right after the event, and clients hear about them later in the same tick
NativeEvents.onEvent('net.neoforged.neoforge.event.tick.ServerTickEvent$Pre', event => {
  Object.keys(toStraighten).forEach(key => {
    const entry = toStraighten[key]
    delete toStraighten[key]
    if (entry.level.isLoaded(entry.pos)) straighten(entry.level, entry.pos)
  })
})

// Mineshaft supports are built joined to the rock
NativeEvents.onEvent('net.neoforged.neoforge.event.level.ChunkWatchEvent$Watch', event => {
  if (global.TU >= 7) return
  const chunk = event.chunk
  const sections = chunk.sections
  for (let index = 0; index < sections.length; index++) {
    let section = sections[index]
    if (section.hasOnlyAir() || !section.maybeHas(state => state.block == Blocks.OAK_FENCE)) continue
    let bottom = chunk.getSectionYFromSectionIndex(index) * 16
    for (let y = 0; y < 16; y++) {
      for (let z = 0; z < 16; z++) {
        for (let x = 0; x < 16; x++) {
          if (section.getBlockState(x, y, z).block == Blocks.OAK_FENCE) loosenFence(event.level, new BlockPos(chunk.pos.minBlockX + x, bottom + y, chunk.pos.minBlockZ + z))
        }
      }
    }
  }
})

BlockEvents.placed('minecraft:sponge', event => event.block.set('rekindled:sponge'))
