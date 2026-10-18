// Contributors: omo50
// Changes properties (such as sound type) of existing blocks.

BlockEvents.modification(event => {
  event.modify('quark:white_crystal_lamp', block => {
    block.soundType = 'glass'
  })
  event.modify('quark:black_crystal_lamp', block => {
    block.soundType = 'glass'
  })
  event.modify('quark:red_crystal_lamp', block => {
    block.soundType = 'glass'
  })
  event.modify('quark:orange_crystal_lamp', block => {
    block.soundType = 'glass'
  })
  event.modify('quark:yellow_crystal_lamp', block => {
    block.soundType = 'glass'
  })
  event.modify('quark:green_crystal_lamp', block => {
    block.soundType = 'glass'
  })
  event.modify('quark:blue_crystal_lamp', block => {
    block.soundType = 'glass'
  })
  event.modify('quark:indigo_crystal_lamp', block => {
    block.soundType = 'glass'
  })
  event.modify('quark:violet_crystal_lamp', block => {
    block.soundType = 'glass'
  })

  event.modify('minecraft:sculk_sensor', block => {
    block.destroySpeed = 8.0
  })
})