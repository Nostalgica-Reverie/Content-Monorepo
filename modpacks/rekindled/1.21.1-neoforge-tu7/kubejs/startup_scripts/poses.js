// Before TU46 a player was always 1.8 blocks tall: no crawling, no lower hitbox when sneaking.
// Sprint-swimming only came with TU69. Nostalgic Tweaks blocks it in survival, this covers creative.
const Pose = Java.loadClass('net.minecraft.world.entity.Pose')
const EntityDimensions = Java.loadClass('net.minecraft.world.entity.EntityDimensions')

global.useOldPose = player => {
  const flying = player.abilities.flying
  if (player.isInWater() && player.isSprinting() && !flying) player.setSprinting(false)
  if (player.isSleeping()) return player.setForcedPose(null)
  player.setForcedPose(player.isShiftKeyDown() && !flying ? Pose.CROUCHING : Pose.STANDING)
}

NativeEvents.onEvent('net.neoforged.neoforge.event.tick.PlayerTickEvent$Pre', event => global.useOldPose(event.entity))

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.EntityEvent$Size', event => {
  if (event.pose != Pose.CROUCHING || !event.entity.player) return
  event.setNewSize(EntityDimensions.scalable(0.6, 1.8).withEyeHeight(event.newSize.eyeHeight()))
})
