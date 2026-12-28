// L4JAddons draws and steers the old boat; these are the rules it leaves out
const LILY_PAD_SPEED = 0.2
const SPEED_GAIN = 0.06
const RIDE_REACH = 4

// The sprint key is read right after this event, so releasing it here keeps water speed normal
NativeEvents.onEvent('net.neoforged.neoforge.client.event.MovementInputUpdateEvent', event => {
  const player = event.entity
  if (player.isInWater() && !player.abilities.flying) Client.options.keySprint.setDown(false)
  global.useOldPose(player)
})

// Lily pads broke boats until TU14. Land didn't until TU12, but L4JAddons breaks a boat that
// hits anything faster than 0.06, so the boat is halted one tick before it touches.
ClientEvents.tick(event => {
  const player = event.player
  const boat = player && player.vehicle
  if (!boat || boat.type != 'minecraft:boat' || boat.controllingPassenger != player) return
  const motion = boat.deltaMovement
  const speed = Math.hypot(motion.x(), motion.z())
  const yaw = boat.yRot * Math.PI / 180
  const reach = speed + SPEED_GAIN
  const box = boat.boundingBox
  const ahead = box.expandTowards(-Math.sin(yaw) * reach, 0, Math.cos(yaw) * reach)

  if (speed > LILY_PAD_SPEED && boat.level.getBlockStates(ahead).anyMatch(state => state.block == Blocks.LILY_PAD)) {
    return player.sendData('rekindled_boat_crash', {})
  }
  const drift = box.expandTowards(motion.x(), 0, motion.z())
  if (boat.level.noBlockCollision(boat, ahead) && boat.level.noBlockCollision(boat, drift)) return
  boat.setDeltaMovement(motion.multiply(0, 1, 0))
})

// Until TU19 you left a boat, minecart or pig by pressing Use on it again
function aimsAtOwnVehicle() {
  const player = Client.player
  if (!player || !player.vehicle) return false
  const eye = player.eyePosition
  const box = player.vehicle.boundingBox.inflate(0.1)
  const hit = box.clip(eye, eye.add(player.lookAngle.scale(RIDE_REACH)))
  if (!hit.isPresent()) return false
  const aimed = Client.hitResult
  return !aimed || String(aimed.type) == 'MISS' || aimed.location.distanceToSqr(eye) >= hit.get().distanceToSqr(eye)
}

NativeEvents.onEvent('net.neoforged.neoforge.client.event.InputEvent$InteractionKeyMappingTriggered', event => {
  if (!event.isUseItem() || !aimsAtOwnVehicle()) return
  event.setSwingHand(false)
  event.setCanceled(true)
  Client.player.sendData('rekindled_leave_vehicle', {})
})

// Legacy4J shows Exit on the sneak button; it belongs on Use
const USE_PROMPT = 3
const LEAVE_PROMPTS = ['legacy.action.exit', 'legacy.action.dismount'].map(key => Text.translate(key))

function movePrompt(prompts, index) {
  prompts.replace(index, icon => icon, action => {
    if (!Client.player || !Client.player.vehicle) return action
    if (index == USE_PROMPT) return aimsAtOwnVehicle() ? LEAVE_PROMPTS[0] : action
    return action && LEAVE_PROMPTS.some(prompt => prompt.string == action.string) ? null : action
  })
}

// Legacy4J rebuilds its prompts now and then, so look for ours while riding
ClientEvents.tick(event => {
  if (!event.player || !event.player.vehicle) return
  const prompts = Client.gui.getControlTooltips()
  const list = prompts.tooltips
  if (list.size() <= USE_PROMPT || list.get(USE_PROMPT) == global.exitPrompt.current) return
  for (let i = 0; i < list.size(); i++) movePrompt(prompts, i)
  global.exitPrompt.current = list.get(USE_PROMPT)
})
