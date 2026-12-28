// With hunger off, Nostalgic Tweaks draws its own armour and air bars. Legacy4J moves
// them sideways without its HUD scale and never undoes it, which drags the hearts along.
const LegacyRenderUtil = Java.loadClass('wily.legacy.util.client.LegacyRenderUtil')
const LAYER = 'net.neoforged.neoforge.client.event.RenderGuiLayerEvent'
const HEARTS = Java.loadClass('wily.factoryapi.util.FactoryGuiElement').PLAYER_HEALTH
const ANCHORS = { 'nostalgic_tweaks:armor': 90, 'nostalgic_tweaks:air': -100 }

NativeEvents.onEvent('lowest', `${LAYER}$Pre`, event => {
  const anchor = ANCHORS[String(event.name)]
  if (anchor === undefined) return
  if (!HEARTS.isVisible(Client.gui)) return event.setCanceled(true)
  const graphics = event.guiGraphics
  const pose = graphics.pose()
  const hud = (key, fallback) => Client.gui.getFloat(`hud.${key}`, fallback)
  const legacyShift = (graphics.guiWidth() / 2 + anchor) * (1 - LegacyRenderUtil.getHUDScale() / 3)
  pose.pushPose()
  pose.translate(hud('translateX', 0), hud('translateY', 0), 0)
  pose.scale(hud('scaleX', 1), hud('scaleY', 1), 1)
  pose.translate(hud('scaledTranslateX', 0) - legacyShift, hud('scaledTranslateY', 0), 0)
})

NativeEvents.onEvent('highest', `${LAYER}$Post`, event => {
  if (ANCHORS[String(event.name)] !== undefined) event.guiGraphics.pose().popPose()
})
