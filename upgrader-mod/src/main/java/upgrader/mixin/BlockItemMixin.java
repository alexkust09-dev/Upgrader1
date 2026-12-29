package upgrader.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import upgrader.UpgraderState;

/** Запоминает блоки, поставленные игроками: только их можно задепать как постройку. */
@Mixin(BlockItem.class)
public class BlockItemMixin {
    @Inject(method = "place", at = @At("RETURN"))
    private void upgrader$remember(BlockPlaceContext ctx, CallbackInfoReturnable<InteractionResult> cir) {
        if (ctx.getLevel() instanceof ServerLevel level && cir.getReturnValue().consumesAction()) {
            UpgraderState.get(level.getServer()).remember(level, ctx.getClickedPos());
        }
    }
}
