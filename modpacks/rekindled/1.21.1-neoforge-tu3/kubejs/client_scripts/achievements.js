NativeEvents.onEvent('net.neoforged.neoforge.client.event.ScreenEvent$Opening', event => {
  if (Client.player && String(event.newScreen).includes('InventoryScreen')) Client.player.sendData('rekindled:inventory_opened')
})
