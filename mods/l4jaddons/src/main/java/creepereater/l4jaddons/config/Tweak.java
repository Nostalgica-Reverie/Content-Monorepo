package creepereater.l4jaddons.config;

public enum Tweak {
   LAVA_SPAWN_PROTECTION("lavaSpawnProtection"),
   LEGACY_CONTROLS("legacyControls"),
   OAK_BOAT("oakBoat"),
   OLD_GLASS_RENDERING("oldGlassRendering"),
   STARTER_MAP_OPEN("starterMapOpen"),
   TWO_D_HEADS("twoDHeads"),
   TU1_SKY("tu1Sky"),
   PS3_TROPHY_TOASTS("ps3TrophyToasts"),
   XBOX_360_ACHIEVEMENT_TOASTS("xbox360AchievementToasts"),
   VITA_SCALE("vitaScale");

   private final String key;

   private Tweak(String key) {
      this.key = key;
   }

   public String key() {
      return this.key;
   }
}
