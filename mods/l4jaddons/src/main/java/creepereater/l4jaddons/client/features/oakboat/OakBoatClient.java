package creepereater.l4jaddons.client.features.oakboat;

import net.minecraft.world.entity.EntityType;
import wily.factoryapi.FactoryAPIClient;

public final class OakBoatClient {
   private OakBoatClient() {
   }

   public static void init() {
      FactoryAPIClient.registerLayerDefinition(OldBoatModel.LAYER, OldBoatModel::createBodyLayer);
      //? if >=1.21.11 {
      FactoryAPIClient.registerEntityRenderer(() -> EntityType.OAK_BOAT, OldBoatRenderer::new);
      //?} else {
      /*FactoryAPIClient.registerEntityRenderer(() -> EntityType.BOAT, OldBoatRenderer::new);
      *///?}
   }
}
