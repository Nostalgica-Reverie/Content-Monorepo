// Enchanting as in Java 1.3.1: no lapis, the whole level cost is paid, and only era items take it
const EnchantmentMenu = Java.loadClass('net.minecraft.world.inventory.EnchantmentMenu')
const MARK = 'rekindled_enchanting'
const PLAIN = ['minecraft:book', 'minecraft:fishing_rod', 'minecraft:shears', 'minecraft:flint_and_steel']
const marked = stack => stack.id == 'minecraft:lapis_lazuli' && String(stack.getComponentString()).includes(MARK)

NativeEvents.onEvent('net.neoforged.neoforge.event.enchanting.EnchantmentLevelSetEvent', event => {
  const id = String(event.item.id)
  if (PLAIN.includes(id) || id.endsWith('_hoe')) event.setEnchantLevel(0)
})

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.player.PlayerXpEvent$LevelChange', event => {
  const menu = event.entity.containerMenu
  const row = -event.levels - 1
  if (row < 0 || row > 2 || !(menu instanceof EnchantmentMenu)) return
  if (menu.costs[row] > 0) event.setLevels(-menu.costs[row])
})

// The table still counts lapis, so its slot (hidden by the UI definition) is lent a stack
NativeEvents.onEvent('net.neoforged.neoforge.event.entity.player.PlayerContainerEvent$Open', event => {
  if (event.container instanceof EnchantmentMenu) event.container.slots.get(1).set(Item.of(`64x minecraft:lapis_lazuli[custom_data={${MARK}:1b}]`))
})

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.player.PlayerContainerEvent$Close', event => {
  if (!(event.container instanceof EnchantmentMenu)) return
  const items = event.entity.inventory
  for (let i = 0; i < items.containerSize; i++) if (marked(items.getItem(i))) items.setItem(i, Item.empty)
})

EntityEvents.spawned('minecraft:item', event => {
  if (marked(event.entity.item)) event.cancel()
})

// Brewing stands took no fuel until TU46
const refuel = event => { event.block.mergeEntityData({ Fuel: 20 }) }
BlockEvents.placed('minecraft:brewing_stand', refuel)
BlockEvents.rightClicked('minecraft:brewing_stand', refuel)
