// Until TU7 beds could be used with monsters about, and sleeping in a dark or open room woke you to one beside the bed
const MonsterClass = Java.loadClass('net.minecraft.world.entity.monster.Monster')
const NIGHTMARES = ['minecraft:spider', 'minecraft:zombie', 'minecraft:skeleton']

const bedSpread = (random, range) => random.nextInt(range) - random.nextInt(range)

function nightmare(level, player) {
  const random = level.random
  const bed = player.blockPosition()
  for (let i = 0; i < 20; i++) {
    let pos = bed.offset(bedSpread(random, 32), bedSpread(random, 16), bedSpread(random, 32))
    for (let drop = 0; drop < 16 && level.getBlockState(pos.below()).air; drop++) pos = pos.below()
    if (!level.getBlockState(pos).air || !level.getBlockState(pos.above()).air) continue
    if (!MonsterClass.isDarkEnoughToSpawn(level, pos, random)) continue
    let mob = level.createEntity(NIGHTMARES[random.nextInt(3)])
    mob.setPositionAndRotation(pos.x + 0.5, pos.y, pos.z + 0.5, 0, 0)
    mob.setOnGround(true)
    let path = mob.getNavigation().createPath(bed, 1, 48)
    if (!path || !path.canReach()) continue
    let end = path.endNode
    mob.setPositionAndRotation(end.x + 0.5, end.y, end.z + 0.5, 0, 0)
    level.addFreshEntity(mob)
    return true
  }
  return false
}

if (global.TU < 7) {
  NativeEvents.onEvent('net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent', event => {
    if (String(event.problem) == 'NOT_SAFE') event.setProblem(null)
  })

  NativeEvents.onEvent('net.neoforged.neoforge.event.level.SleepFinishedTimeEvent', event => {
    const level = event.level
    if (String(level.difficulty) == 'PEACEFUL') return
    let woken = false
    try {
      level.getPlayers().forEach(player => { if (player.sleeping && nightmare(level, player)) woken = true })
    } catch (error) {
      console.error(`Nightmare failed: ${error}`)
    }
    if (woken) event.setTimeAddition(level.dayTime)
  })
}
