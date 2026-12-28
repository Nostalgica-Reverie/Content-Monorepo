// Health, size, held-item drops and goals that changed after each title update
const SwimGoal = Java.loadClass('net.minecraft.world.entity.ai.goal.FloatGoal')
const FleeWolfGoal = Java.loadClass('net.minecraft.world.entity.ai.goal.AvoidEntityGoal')

const OLD_HEALTH = global.TU < 7
  ? { spider: 20, cave_spider: 20, silverfish: 20, enderman: 20, sheep: 10 }
  : {}
const FLOATERS = ['zombie', 'skeleton', 'zombified_piglin']

function setMaxHealth(mob, amount) {
  if (mob.getAttributeBaseValue('minecraft:generic.max_health') == amount) return
  mob.setAttributeBaseValue('minecraft:generic.max_health', amount)
  mob.setHealth(amount)
}

EntityEvents.spawned(event => {
  const mob = event.entity
  if (!mob.living || mob.player) return
  const name = String(mob.type).replace('minecraft:', '')

  if (OLD_HEALTH[name]) setMaxHealth(mob, OLD_HEALTH[name])
  if (FLOATERS.includes(name)) mob.goalSelector.addGoal(0, new SwimGoal(mob))
  if (name == 'skeleton' || name == 'zombified_piglin') mob.setDropChance('mainhand', 0)
  if (name == 'skeleton') mob.goalSelector.removeAllGoals(goal => goal instanceof FleeWolfGoal)
  if (name == 'zombie') mob.setAttributeBaseValue('minecraft:generic.follow_range', 16)
  if (name == 'cave_spider' && global.TU < 9) mob.setAttributeBaseValue('minecraft:generic.scale', 1.42)

  // No babies of any kind until TU7, so thrown eggs hatched full-grown chickens
  if (global.TU < 7 && mob.animal && mob.baby) mob.setAge(0)

  if (name != 'wolf') return
  // Only the skeleton goal sits at priority 7; wolves left skeletons alone until TU31
  mob.targetSelector.availableGoals.removeIf(wrapped => wrapped.priority == 7)
  if (mob.isTame()) capWolfHealth(mob)
})

// Tamed wolves had 20 health
function capWolfHealth(wolf) {
  if (wolf.getAttributeBaseValue('minecraft:generic.max_health') != 40) return
  const health = Math.min(wolf.health, 20)
  wolf.setAttributeBaseValue('minecraft:generic.max_health', 20)
  wolf.setHealth(health)
}

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.living.AnimalTameEvent', event => {
  const wolf = event.animal
  if (wolf.type != 'minecraft:wolf') return
  wolf.server.scheduleInTicks(1, () => capWolfHealth(wolf))
})

// Pups were born wild until TU8
NativeEvents.onEvent('net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent', event => {
  const child = event.child
  if (global.TU > 7 || !child || child.type != 'minecraft:wolf') return
  child.setOwnerUUID(null)
  child.setTame(false, true)
})

// Spiders saw through blocks, zombie pigmen never calmed down (both until TU31)
// and endermen burned in daylight before TU7
LevelEvents.tick(event => {
  const level = event.level
  if (level.time % 20 != 0) return
  level.getPlayers().forEach(player => {
    if (player.creative || player.spectator) return
    level.getEntitiesWithin(player.boundingBox.inflate(32)).forEach(mob => {
      const type = String(mob.type)
      if (type == 'minecraft:spider' || type == 'minecraft:cave_spider') {
        if (!mob.target && mob.getDistanceSq(player.x, player.y, player.z) <= 256 && mob.lightLevelDependentMagicValue < 0.5) mob.setTarget(player)
      } else if (type == 'minecraft:zombified_piglin') {
        if (mob.target) mob.setRemainingPersistentAngerTime(800)
      } else if (global.TU < 7 && type == 'minecraft:enderman') {
        if (level.day && !level.raining && level.canSeeSky(mob.blockPosition())) mob.igniteForSeconds(8)
      }
    })
  })
})
