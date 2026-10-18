// Ported from Reminiscence 1.20.1 ObtainableEndPortalFramesTuah.js
BlockEvents.broken('minecraft:end_portal_frame', event => {
    const block = event.block
    event.server.scheduleInTicks(1, () => block.popItem('minecraft:end_portal_frame'))
})
