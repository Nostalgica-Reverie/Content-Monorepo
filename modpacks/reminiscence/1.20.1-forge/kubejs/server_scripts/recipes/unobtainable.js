// priority: 890
// Contributors: omo50
// Removes every recipe that uses or makes an unobtainable item (data/unobtainable.js).

ServerEvents.recipes(event => {
  event.remove({ input: REMI_UNOBTAINABLE })
  event.remove({ output: REMI_UNOBTAINABLE })
})
