// Contributors: MuttDud, omo50
// Gives the player the "C418 - Intro" disc a few seconds after killing the Ender Dragon.

PlayerEvents.advancement(event => {
  // bug workaround
  event.server.scheduleInTicks(1, () => {})

  if (event.advancement != 'minecraft:end/kill_dragon') return

  event.server.scheduleInTicks(240, () => {
    event.player.playNotifySound('entity.ender_eye.death', 'master', 1, 1)
    event.player.playNotifySound('entity.enderman.teleport', 'master', 1, 1)
    event.player.give(Item.of('supplementaries:music_disc_heave_ho', { CustomModelData: 8, HideFlags: 32, display: { Lore: ['"\\u00a77C418 - Intro"'] } }))
  })
})
