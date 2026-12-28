const HelpSection = Java.loadClass('wily.legacy.client.screen.HowToPlayScreen$Section')
const VanillaButton = Java.loadClass('net.minecraft.client.gui.components.Button')

// L4JAddons lists the same eight pages for every title update, and its buttons look for paths
// that Legacy4J doesn't use. This lists the pages in the pack's how_to_play_sections.json.
NativeEvents.onEvent('net.neoforged.neoforge.client.event.ScreenEvent$Init$Pre', event => {
  const screen = event.screen
  if (!screen.renderableVList || screen.title.string != Text.translate('legacy.menu.how_to_play').string) return
  const list = screen.renderableVList
  list.renderables.clear()
  HelpSection.getWithButton().forEach(section => {
    list.addRenderable(VanillaButton.builder(section.title(), () => Client.setScreen(section.build(screen))).build())
  })
})
