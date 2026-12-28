// The console's End was smaller, so the way in lies at 60, 60 and not past the edge at 100, 0
const EndPlatform = Java.loadClass('net.minecraft.world.level.levelgen.feature.EndPlatformFeature')

NativeEvents.onEvent('net.neoforged.neoforge.event.entity.player.PlayerEvent$PlayerChangedDimensionEvent', event => {
  const player = event.entity
  const level = player.level
  if (level.dimension != 'minecraft:the_end' || Math.abs(player.x - 100) > 3 || Math.abs(player.z) > 3) return
  EndPlatform.createEndPlatform(level, new BlockPos(60, 49, 60), true)
  const run = command => level.server.runCommandSilent(`execute in minecraft:the_end run ${command}`)
  run(`tp ${player.username} 60.5 49 60.5 90 0`)
  run('fill 98 48 -2 102 48 2 air replace obsidian')
})
