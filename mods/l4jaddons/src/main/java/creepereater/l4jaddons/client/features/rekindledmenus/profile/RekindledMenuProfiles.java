package creepereater.l4jaddons.client.features.rekindledmenus.profile;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.config.RekindledMenuVersion;
import java.util.EnumMap;
import java.util.Map;

public final class RekindledMenuProfiles {
   private static final Map<RekindledMenuVersion, RekindledMenuProfile> PROFILES = new EnumMap<>(RekindledMenuVersion.class);

   static {
      for (RekindledMenuVersion version : RekindledMenuVersion.values()) {
         PROFILES.put(version, new JsonRekindledMenuProfile(version));
      }
   }

   private RekindledMenuProfiles() {
   }

   public static RekindledMenuProfile active() {
      RekindledMenuVersion version = L4JAddonsConfig.legacyUiProfile().rekindledVersion();
      return byVersion(version == null ? RekindledMenuVersion.TU0 : version);
   }

   public static boolean enabled() {
      return L4JAddonsConfig.legacyUiProfile().rekindledVersion() != null;
   }

   public static RekindledMenuProfile byVersion(RekindledMenuVersion version) {
      return PROFILES.getOrDefault(version, PROFILES.get(RekindledMenuVersion.TU0));
   }
}
