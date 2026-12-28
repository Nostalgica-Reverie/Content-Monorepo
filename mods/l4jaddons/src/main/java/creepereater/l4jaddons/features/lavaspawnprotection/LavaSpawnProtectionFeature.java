package creepereater.l4jaddons.features.lavaspawnprotection;

import creepereater.l4jaddons.config.L4JAddonsCommonConfig;
import creepereater.l4jaddons.config.Tweak;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

public final class LavaSpawnProtectionFeature {
   private static final int RADIUS = 16;

   private LavaSpawnProtectionFeature() {
   }

   public static void init() {
      LavaSpawnProtectionPackets.init();
   }

   public static boolean isEnabled() {
      return L4JAddonsCommonConfig.isEnabled(Tweak.LAVA_SPAWN_PROTECTION);
   }

   public static boolean block(ServerPlayer player, ServerLevel level, BlockPos pos) {
      if (!isEnabled() || !isProtected(level, pos)) {
         return false;
      }

      LavaSpawnProtectionPackets.warn(player);
      return true;
   }

   private static boolean isProtected(ServerLevel level, BlockPos pos) {
      if (level.dimension() != Level.OVERWORLD) {
         return false;
      }

      BlockPos spawn = level.getLevelData().getRespawnData().pos();
      return Math.max(Math.abs(pos.getX() - spawn.getX()), Math.abs(pos.getZ() - spawn.getZ())) <= RADIUS;
   }
}
