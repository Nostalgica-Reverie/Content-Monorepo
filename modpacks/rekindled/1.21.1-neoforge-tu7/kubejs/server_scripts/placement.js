// How blocks could be placed, by the title update that changed it
const LOGS = ['minecraft:oak_log', 'minecraft:birch_log', 'minecraft:spruce_log']

const change = (block, changes) => {
  const state = {}
  block.properties.forEach((key, value) => { state[key] = value })
  Object.keys(changes).forEach(key => { state[key] = changes[key] })
  block.set(block.id, state)
}

const HorizontalBlock = Java.loadClass('net.minecraft.world.level.block.HorizontalDirectionalBlock')

BlockEvents.placed(event => {
  const block = event.block
  const id = String(block.id)
  if (!id.startsWith('minecraft:')) return
  const has = block.properties
  const fix = {}

  if (has.get('waterlogged') == 'true') fix.waterlogged = 'false'
  if (id.endsWith('_stairs') && has.get('half') == 'top') fix.half = 'bottom'
  if (id.endsWith('_slab') && has.get('type') == 'top') fix.type = 'bottom'
  if (LOGS.includes(id) && has.get('axis') != 'y') fix.axis = 'y'

  if (id == 'minecraft:oak_trapdoor') {
    let facing = block.blockState.getValue(HorizontalBlock.FACING)
    let wall = block.offset(facing.opposite)
    if (!wall.blockState.isFaceSturdy(event.level, wall.pos, facing) && !(global.TU >= 9 && wall.id.endsWith('_slab'))) return event.cancel()
    if (has.get('half') == 'top') fix.half = 'bottom'
  }
  if (id == 'minecraft:dispenser' && (has.get('facing') == 'up' || has.get('facing') == 'down')) {
    fix.facing = event.entity ? String(event.entity.direction.opposite) : 'north'
  }
  if (id == 'minecraft:oak_fence_gate' && global.TU < 9 && has.get('open') == 'true') fix.open = 'false'
  if (id.endsWith('_button') && has.get('face') != 'wall') return event.cancel()
  if (id == 'minecraft:lever' && has.get('face') == 'ceiling') return event.cancel()
  if (id == 'minecraft:snow' && has.get('layers') != '1') return event.cancel()
  if (id.endsWith('_pressure_plate') && block.down.id == 'minecraft:nether_brick_fence') return event.cancel()

  if (Object.keys(fix).length) change(block, fix)
})
