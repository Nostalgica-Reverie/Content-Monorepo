// Contributors: omo50

PlayerEvents.advancement(event => {
  if (event.advancement != 'co2_oldocelot:tame_ocelot') return

  const player = event.player
  const asPlayer = command => event.server.runCommandSilent(`execute as ${player.uuid} at @s run ${command}`)
  const asOcelot = command => asPlayer(`execute as @e[type=ocelot,sort=nearest,limit=1] at @s run ${command}`)

  if (!player.crouching) {
    asOcelot('tag @e[type=ocelot,limit=1,sort=nearest] add co2replaced_ocelot')
    asOcelot('summon cat ~ ~ ~')
    asOcelot('tag @e[type=cat,tag=!co2newCat,sort=nearest,limit=1] add co2newCat')
    asOcelot('execute as @e[type=ocelot,tag=co2replaced_ocelot,sort=nearest,limit=1,predicate=co2_oldocelot:is_child] run data modify entity @e[type=cat,tag=co2newCat,sort=nearest,limit=1] Age set value -1000')
    asOcelot('tp @e[type=ocelot,tag=co2replaced_ocelot,sort=nearest,limit=1] ~ ~-1000 ~')
    asPlayer('data modify entity @e[type=cat,tag=co2newCat,sort=nearest,limit=1] Owner set from entity @s UUID')
    asPlayer('tag @e[type=cat,tag=co2newCat,sort=nearest,limit=1] remove co2newCat')
  }
  asPlayer('advancement revoke @s only co2_oldocelot:tame_ocelot')
})
