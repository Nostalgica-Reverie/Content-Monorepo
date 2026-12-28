// Things done to mobs that only became possible, or changed, in later title updates
const WOLF_FED = {}

ItemEvents.entityInteracted(event => {
  const mob = event.target
  if (!mob.living) return
  const type = String(mob.type)
  const id = String(event.item.id)

  // Egg on a mob: TU14. Collar dye: TU14. Shearing a snow golem: TU46. Milking in Creative: TU56.
  if (id.endsWith('_spawn_egg')) return event.cancel()
  if (type == 'minecraft:wolf' && id.endsWith('_dye')) return event.cancel()
  if (type == 'minecraft:snow_golem' && id == 'minecraft:shears') return event.cancel()
  if ((type == 'minecraft:cow' || type == 'minecraft:mooshroom') && id == 'minecraft:bucket' && event.player.creative) return event.cancel()

  // Food only sped up growing from TU31
  if (mob.animal && mob.baby && mob.isFood(event.item)) return event.cancel()

  if (type == 'minecraft:wolf' && mob.isTame() && mob.isFood(event.item)) WOLF_FED[String(mob.uuid)] = event.level.time

  // Shearing gave 2-4 wool until TU9 made it 1-3
  if (global.TU < 9 && type == 'minecraft:sheep' && id == 'minecraft:shears' && !mob.sheared && !mob.baby) {
    mob.block.popItem(Item.of(`minecraft:${mob.color}_wool`))
  }
})

// Food healed wolves half as much
NativeEvents.onEvent('net.neoforged.neoforge.event.entity.living.LivingHealEvent', event => {
  const mob = event.entity
  if (mob.type != 'minecraft:wolf') return
  const key = String(mob.uuid)
  if (WOLF_FED[key] == mob.level.time) event.setAmount(event.amount / 2)
  delete WOLF_FED[key]
})

// Spawn eggs couldn't change a spawner until TU31
BlockEvents.rightClicked('minecraft:spawner', event => {
  if (String(event.item.id).endsWith('_spawn_egg')) event.cancel()
})

// A mob must not turn into one that isn't in the game: the new mob is removed and the old one is lost
NativeEvents.onEvent('net.neoforged.neoforge.event.entity.living.LivingConversionEvent$Pre', event => {
  const next = String(event.outcome.descriptionId)
  if (next != 'entity.minecraft.zombified_piglin' && next != 'entity.minecraft.cow') event.setCanceled(true)
})

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.EntityStruckByLightningEvent', event => {
  if (event.entity.type == 'minecraft:mooshroom') event.setCanceled(true)
})

// Rain and water didn't hurt snow golems until TU12
NativeEvents.onEvent('net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent', event => {
  if (event.entity.type == 'minecraft:snow_golem' && event.source.msgId == 'drown') event.setCanceled(true)
})

// Endermen kept what they carried until TU46
EntityEvents.death('minecraft:enderman', event => {
  event.entity.setCarriedBlock(null)
})

// Slimes only spawned in the bottom 16 layers until TU7
EntityEvents.checkSpawn('minecraft:slime', event => {
  if (global.TU < 7 && String(event.type) == 'NATURAL' && event.y >= 16) event.cancel()
})

// The dragon gave 20,000 experience in 1.0
NativeEvents.onEvent('net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent', event => {
  if (event.entity.type == 'minecraft:ender_dragon') event.setDroppedExperience(Math.round(event.droppedExperience * 5 / 3))
})

// Golems: hide the body from the game for a tick, or it is used up without a golem appearing.
// Only an upright snow golem from TU7 on is let through.
const GOLEM_SIDES = [[0, -1, 0], [0, 1, 0], [1, 0, 0], [-1, 0, 0], [0, 0, 1], [0, 0, -1]]
const isSnowBlock = (level, pos) => level.getBlockState(pos).block == Blocks.SNOW_BLOCK

BlockEvents.placed(event => {
  const id = String(event.block.id)
  if (id != 'minecraft:carved_pumpkin' && id != 'minecraft:jack_o_lantern') return
  const level = event.level
  const head = event.block.pos
  const snowman = global.TU >= 7 && isSnowBlock(level, head.below()) && isSnowBlock(level, head.below(2))
  let hidden = []
  GOLEM_SIDES.forEach(side => {
    let pos = head.offset(side[0], side[1], side[2])
    let state = level.getBlockState(pos)
    if (state.block != Blocks.SNOW_BLOCK && state.block != Blocks.IRON_BLOCK) return
    if (snowman && side[1] == -1) return
    hidden.push([pos, state])
    level.setBlock(pos, Blocks.STONE.defaultBlockState(), 20)
  })
  if (!hidden.length) return
  level.server.scheduleInTicks(1, () => hidden.forEach(entry => level.setBlock(entry[0], entry[1], 20)))
})
