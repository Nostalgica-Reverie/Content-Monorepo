// Sponges did nothing until TU31. server_scripts/old_blocks.js places this block instead of the real one.
const BlockDrops = Java.loadClass('dev.latvian.mods.kubejs.block.drop.BlockDrops')

StartupEvents.registry('block', event => {
  event.create('rekindled:sponge')
    .displayName('Sponge')
    .parentModel('minecraft:block/sponge')
    .grassSoundType()
    .hardness(0.6)
    .resistance(0.6)
    .noItem()
    .drops(() => BlockDrops.createDefault(Item.of('minecraft:sponge')))
})
