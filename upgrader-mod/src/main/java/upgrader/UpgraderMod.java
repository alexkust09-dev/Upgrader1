package upgrader;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class UpgraderMod implements ModInitializer {
    public static final double MAX_CHANCE = 0.9;
    public static Item UPGRADER;

    @Override
    public void onInitialize() {
        UPGRADER = Registry.register(BuiltInRegistries.ITEM,
                ResourceLocation.fromNamespaceAndPath("upgrader", "upgrader"),
                new UpgraderItem(new Item.Properties().stacksTo(1)));

        PayloadTypeRegistry.playS2C().register(Net.Open.TYPE, Net.Open.CODEC);
        PayloadTypeRegistry.playS2C().register(Net.Result.TYPE, Net.Result.CODEC);
        PayloadTypeRegistry.playC2S().register(Net.Action.TYPE, Net.Action.CODEC);

        ServerLifecycleEvents.SERVER_STARTED.register(Values::load);

        // выдача при первом входе в мир
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (UpgraderState.get(server).firstTime(handler.player.getUUID())) give(handler.player, new ItemStack(UPGRADER));
        });
        // если потерял
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) ->
                dispatcher.register(Commands.literal("upgrader").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (!p.getInventory().contains(new ItemStack(UPGRADER))) give(p, new ItemStack(UPGRADER));
                    return 1;
                })));

        // деп моба
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            var target = entity instanceof net.minecraft.world.entity.boss.EnderDragonPart part ? part.parentMob : entity;
            if (!player.getItemInHand(hand).is(UPGRADER) || !(target instanceof Mob mob) || player.isSpectator())
                return InteractionResult.PASS;
            if (player instanceof ServerPlayer sp && mob.isAlive()) {
                boolean precious = mob.hasCustomName() || (mob instanceof TamableAnimal t && t.isTame());
                if (precious && !sp.isShiftKeyDown()) {
                    sp.displayClientMessage(Component.literal("Это питомец! Чтобы депнуть, нажми Shift+ПКМ"), true);
                } else {
                    UpgraderState.get(sp.server).addStake(sp.getUUID(), Values.of(mob), Values.mobKey(mob.getType()));
                    if (mob instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon
                            && sp.serverLevel().getDragonFight() != null)
                        sp.serverLevel().getDragonFight().setDragonKilled(dragon);
                    mob.discard();
                    open(sp);
                }
            }
            return InteractionResult.SUCCESS;
        });

        ServerPlayNetworking.registerGlobalReceiver(Net.Action.TYPE, (payload, context) -> {
            ServerPlayer p = context.player();
            if (!p.getMainHandItem().is(UPGRADER) && !p.getOffhandItem().is(UPGRADER)) return;
            if (payload.target().isEmpty()) depositOffhand(p);
            else spin(p, payload.target());
        });
    }

    public static void open(ServerPlayer p) {
        UpgraderState s = UpgraderState.get(p.server);
        ServerPlayNetworking.send(p, new Net.Open(s.stake(p.getUUID()), s.icon(p.getUUID()), Values.ALL));
    }

    private static void depositOffhand(ServerPlayer p) {
        ItemStack stack = p.getOffhandItem();
        double value = Values.of(stack);
        if (value <= 0 || stack.is(UPGRADER)) return;
        UpgraderState.get(p.server).addStake(p.getUUID(), value, Values.itemKey(stack.getItem()));
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        open(p);
    }

    private static void spin(ServerPlayer p, String key) {
        UpgraderState s = UpgraderState.get(p.server);
        double stake = s.stake(p.getUUID());
        Double price = Values.ALL.get(key);
        if (stake <= 0 || price == null || price <= stake) return;

        double chance = Math.min(MAX_CHANCE, stake / price * MAX_CHANCE);
        double roll = p.getRandom().nextDouble();
        boolean win = roll < chance;
        s.clearStake(p.getUUID());
        if (win) {
            String[] parts = key.split(":", 2);
            ResourceLocation id = ResourceLocation.parse(parts[1]);
            if (parts[0].equals("item")) {
                give(p, new ItemStack(BuiltInRegistries.ITEM.get(id)));
            } else {
                EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(id);
                type.spawn(p.serverLevel(), p.blockPosition(), MobSpawnType.COMMAND);
            }
        }
        ServerPlayNetworking.send(p, new Net.Result(win, roll, chance));
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }
}
