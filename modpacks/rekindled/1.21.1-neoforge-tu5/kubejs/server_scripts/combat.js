// Between Beta 1.5 and 1.8 every hit did one point more
const handDamage = player => player.getAttribute('minecraft:generic.attack_damage').setBaseValue(global.TU < 5 ? 2 : 1)

PlayerEvents.loggedIn(event => handDamage(event.player))
PlayerEvents.respawned(event => handDamage(event.player))
