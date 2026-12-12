package com.witherrequiem.server;

import net.minecraft.world.InteractionResult;
import tocraft.walkers.api.events.ShapeEvents;

/** The only way into an animal body is a ghost possessing it. Everything else the morph system offers stays off. */
public final class MorphGuard {
    public static void register() {
        ShapeEvents.SWAP_SHAPE.register((player, to) -> Possession.changingBody() ? InteractionResult.PASS : InteractionResult.FAIL);
        ShapeEvents.UNLOCK_SHAPE.register((player, type) -> InteractionResult.FAIL);
        ShapeEvents.USE_SHAPE_ABILITY.register((player, ability) -> InteractionResult.FAIL);
    }
    private MorphGuard() {}
}
