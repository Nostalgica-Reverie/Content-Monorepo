// Until TU5 these broke no faster with the right tool than by hand
const Tool = Java.loadClass('net.minecraft.world.item.component.Tool')
const Rule = Java.loadClass('net.minecraft.world.item.component.Tool$Rule')
const TIERS = ['wooden', 'stone', 'iron', 'golden', 'diamond']
const SLOW = {
  axe: `crafting_table oak_fence oak_door oak_stairs oak_trapdoor oak_sign oak_wall_sign oak_pressure_plate
    note_block jukebox ladder carved_pumpkin jack_o_lantern`,
  pickaxe: `diamond_block gold_block iron_block dispenser furnace iron_door spawner obsidian redstone_ore
    rail powered_rail detector_rail`,
  shovel: 'soul_sand'
}

ItemEvents.modification(event => {
  if (global.TU >= 5) return
  Object.keys(SLOW).forEach(kind => {
    const blocks = SLOW[kind].split(/\s+/).map(name => Block.getBlock(`minecraft:${name}`))
    const slow = Rule['overrideSpeed(java.util.List,float)'](blocks, 1)
    TIERS.forEach(tier => event.modify(`minecraft:${tier}_${kind}`, item => {
      const tool = item.get('minecraft:tool')
      const rules = [slow]
      tool.rules().forEach(rule => { rules.push(rule) })
      item.set('minecraft:tool', new Tool(rules, tool.defaultMiningSpeed(), tool.damagePerBlock()))
    }))
  })
})

BlockEvents.modification(event => {
  if (global.TU < 5) event.modify('minecraft:obsidian', block => { block.destroySpeed = 10 })
})
