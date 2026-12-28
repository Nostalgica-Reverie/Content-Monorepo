ItemEvents.modification(event => {
  const tu = global.TU
  const stack = (id, size) => event.modify(id, item => { item.maxStackSize = size })

  if (tu >= 6) stack('minecraft:cake', 64)
  if (tu < 9) {
    stack('minecraft:oak_sign', 1)
    stack('minecraft:bucket', 1)
  } else {
    stack(/^minecraft:.+_spawn_egg$/, 16)
  }
})
