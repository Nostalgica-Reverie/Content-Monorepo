// Dispensers threw most things out as items; TU10 and TU19 taught them the rest
const DispenserBlock = Java.loadClass('net.minecraft.world.level.block.DispenserBlock')
const THROWN = `oak_boat minecart chest_minecart furnace_minecart tnt bone_meal flint_and_steel shears glass_bottle
  carved_pumpkin glowstone potion saddle`.split(/\s+/)
const ARMOUR = /^(leather|chainmail|iron|golden|diamond)_(helmet|chestplate|leggings|boots)$/
const BUCKETS = ['bucket', 'water_bucket', 'lava_bucket']

ServerEvents.loaded(event => {
  const table = DispenserBlock.DISPENSER_REGISTRY
  const names = THROWN.concat(global.TU < 9 ? BUCKETS : [])
  const gone = []
  table.keySet().forEach(item => {
    let id = String(item.id)
    let name = id.replace('minecraft:', '')
    if (id != name && (names.includes(name) || ARMOUR.test(name))) gone.push(item)
  })
  gone.forEach(item => { table.remove(item) })
})
