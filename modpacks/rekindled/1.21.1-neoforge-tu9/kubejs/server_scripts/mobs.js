// Mobs came full grown and bare handed, without the gear, perks or grudges they got later
const ARMED = { 'minecraft:skeleton': 'minecraft:bow', 'minecraft:zombified_piglin': 'minecraft:golden_sword' }
const UNDEAD = ['minecraft:zombie', 'minecraft:zombified_piglin']
const WILD = ['NATURAL', 'CHUNK_GENERATION']

EntityEvents.spawned(event => {
  const mob = event.entity
  if (!mob.living || mob.player || mob.type == 'minecraft:armor_stand') return
  const type = String(mob.type)

  if (UNDEAD.includes(type)) {
    mob.setBaby(false)
    mob.setCanBreakDoors(false)
    mob.getAttribute('minecraft:zombie.spawn_reinforcements').setBaseValue(0)
    mob.getAttribute('minecraft:zombie.spawn_reinforcements').removeModifiers()
    mob.getAttribute('minecraft:generic.max_health').removeModifiers()
  } else if (type == 'minecraft:villager') {
    mob.setBaby(false)
  } else if (mob.animal && mob.baby && WILD.includes(String(mob.spawnType))) {
    mob.setAge(0)
  }
  if (!mob.monster) return

  mob.setCanPickUpLoot(false)
  if (type == 'minecraft:spider') mob.removeAllEffects()
  let slots = ['head', 'chest', 'legs', 'feet', 'offhand', 'mainhand']
  slots.forEach(slot => mob.setItemSlot(slot, slot == 'mainhand' && ARMED[type] ? ARMED[type] : 'minecraft:air'))
})

// Zombies left villagers alone
NativeEvents.onEvent('net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent', event => {
  const target = event.newAboutToBeSetTarget
  if (target && target.type == 'minecraft:villager') event.setCanceled(true)
})

// Mineshaft loot lay in plain chests until carts took over in 1.5
EntityEvents.spawned('minecraft:chest_minecart', event => {
  const cart = event.entity
  const table = cart.lootTable
  if (!table) return
  const level = event.level
  const pos = cart.blockPosition()
  const seed = cart.lootTableSeed
  event.server.scheduleInTicks(1, () => {
    level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 2)
    let chest = level.getBlockEntity(pos)
    if (chest) chest.setLootTable(table, seed)
  })
  event.cancel()
})
