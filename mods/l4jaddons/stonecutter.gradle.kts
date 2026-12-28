plugins {
    id("dev.kikugie.stonecutter")
}

stonecutter active "26.1.2-fabric"

stonecutter parameters {
    constants.match(node.metadata.project.substringAfterLast('-'), "fabric", "neoforge")

    replacements.string(current.parsed < "1.21.11") {
        replace("net.minecraft.resources.Identifier", "net.minecraft.resources.ResourceLocation")
        replace("GuiGraphicsExtractor", "GuiGraphics")
        replace("extractRenderState(", "render(")
        replace("\"extractRenderState\"", "\"render\"")
        replace("graphics.text(", "graphics.drawString(")
        replace("graphics.item(", "graphics.renderItem(")
        replace("graphics.blit(", "creepereater.l4jaddons.compat.GuiCompat.blit(graphics, ")
        replace("graphics.enableScissor(", "creepereater.l4jaddons.compat.GuiCompat.enableScissor(graphics, ")
        replace("graphics.nextStratum()", "graphics.flush()")
        replace("net.minecraft.client.renderer.RenderPipelines", "creepereater.l4jaddons.compat.RenderPipelines")
        replace("net.minecraft.client.input.", "creepereater.l4jaddons.compat.")
        replace("net.minecraft.util.ARGB", "creepereater.l4jaddons.compat.ARGB")
        replace("image.setPixel(", "image.setPixelRGBA(")
        replace("image.getPixel(", "image.getPixelRGBA(")
        replace("extractBackground(", "renderBackground(")
        replace("extractTransparentBackground(", "renderTransparentBackground(")
        replace("extractContents(", "renderWidget(")
        replace("KeyMapping.Category.CREATIVE", "\"key.categories.creative\"")
        replace("permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)", "hasPermissions(2)")
        replace("key().identifier()", "key().location()")
        replace("getRespawnData().pos()", "getSpawnPos()")
        replace("getByte(\"map_scale\").orElse((byte) 0)", "getByte(\"map_scale\")")
        replace("spawnAtLocation(level, ", "spawnAtLocation(")
        replace("camera.position()", "camera.getPosition()")
        replace("getOverworldClockTime()", "getDayTime()")
        replace("getCompoundOrEmpty(", "getCompound(")
        replace("getIcon().create()", "getIcon()")
        replace("vehicle/boat/AbstractBoat;", "vehicle/Boat;")
        replace("graphics.pose()", "wily.factoryapi.base.client.FactoryGuiMatrixStack.of(graphics.pose())")
        replace("pushMatrix()", "pushPose()")
        replace("popMatrix()", "popPose()")
        replace("vehicle.boat.AbstractBoat", "vehicle.Boat")
    }

    replacements.regex(current.parsed < "1.21.11") {
        replace("(?<![\\w.])Identifier\\b" to "ResourceLocation", "(?<![\\w.])ResourceLocation\\b" to "Identifier")
        replace("\\bAbstractBoat\\b" to "Boat", "(?<![\\w.])Boat\\b" to "AbstractBoat")
    }
}
