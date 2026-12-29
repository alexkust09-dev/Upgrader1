package upgrader;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.*;

/** Деп построек: Shift+ПКМ угол 1, угол 2, третий раз подтверждает. */
public class Buildings {
    private static final int MAX_VOLUME = 300_000;

    private record Selection(ServerLevel level, BlockPos a, BlockPos b) {}

    private static final Map<UUID, Selection> SELECTIONS = new HashMap<>();

    public static boolean cancel(ServerPlayer p) {
        if (SELECTIONS.remove(p.getUUID()) == null) return false;
        say(p, "Выделение сброшено");
        return true;
    }

    public static void click(ServerPlayer p, BlockPos pos) {
        ServerLevel level = p.serverLevel();
        Selection s = SELECTIONS.get(p.getUUID());
        if (s == null || s.level != level) {
            SELECTIONS.put(p.getUUID(), new Selection(level, pos, null));
            say(p, "Угол 1 отмечен. Shift+ПКМ по противоположному углу (по самой высокой точке)");
        } else if (s.b == null) {
            int volume = (Math.abs(pos.getX() - s.a.getX()) + 1) * (Math.abs(pos.getY() - s.a.getY()) + 1)
                    * (Math.abs(pos.getZ() - s.a.getZ()) + 1);
            if (volume > MAX_VOLUME || volume <= 0) { say(p, "Слишком большая область"); return; }
            Selection done = new Selection(level, s.a, pos);
            SELECTIONS.put(p.getUUID(), done);
            outline(p, done);
            say(p, "Ценность постройки: " + Math.round(total(done, false)) + ". Shift+ПКМ по блоку ещё раз — депнуть, по воздуху — отмена");
        } else {
            double value = total(s, true);
            SELECTIONS.remove(p.getUUID());
            if (value <= 0) { say(p, "Тут нечего депать"); return; }
            UpgraderState.get(p.server).addStake(p.getUUID(), value, "item:minecraft:oak_door");
            UpgraderMod.open(p);
        }
    }

    /** Считает поставленные блоки и содержимое сундуков; remove=true сносит постройку. */
    private static double total(Selection s, boolean remove) {
        UpgraderState state = UpgraderState.get(s.level.getServer());
        List<BlockPos> found = new ArrayList<>();
        double sum = 0;
        for (BlockPos mutable : BlockPos.betweenClosed(s.a, s.b)) {
            BlockPos pos = mutable.immutable();
            BlockState block = s.level.getBlockState(pos);
            // природный ландшафт считается, только если его поставил игрок
            if (block.isAir() || (isNatural(block) && !state.isPlaced(s.level, pos))) continue;
            if (isSecondHalf(block)) continue;
            double v = Values.ALL.getOrDefault(Values.itemKey(block.getBlock().asItem()), 0.0);
            if (v <= 0) continue;
            sum += v;
            if (s.level.getBlockEntity(pos) instanceof Container c) {
                for (int i = 0; i < c.getContainerSize(); i++) sum += Values.of(c.getItem(i));
                if (remove) c.clearContent();
            }
            found.add(pos);
        }
        if (remove) {
            for (BlockPos pos : found) {
                BlockState block = s.level.getBlockState(pos);
                BlockPos other = null;  // вторая половина двери, кровати, высокого растения
                if (block.getBlock() instanceof BedBlock && block.getValue(BedBlock.PART) == BedPart.FOOT)
                    other = pos.relative(block.getValue(BedBlock.FACING));
                if ((block.getBlock() instanceof DoorBlock && block.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER)
                        || (block.getBlock() instanceof DoublePlantBlock && block.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER))
                    other = pos.above();
                int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
                if (other != null) s.level.setBlock(other, Blocks.AIR.defaultBlockState(), flags);
                s.level.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
                state.forget(s.level, pos);
            }
        }
        return sum;
    }

    private static boolean isNatural(BlockState b) {
        return b.is(BlockTags.DIRT) || b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(BlockTags.BASE_STONE_NETHER)
                || b.is(BlockTags.SAND) || b.is(BlockTags.LEAVES) || b.is(BlockTags.SNOW) || b.is(BlockTags.ICE)
                || b.is(BlockTags.COAL_ORES) || b.is(BlockTags.IRON_ORES) || b.is(BlockTags.COPPER_ORES)
                || b.is(BlockTags.GOLD_ORES) || b.is(BlockTags.REDSTONE_ORES) || b.is(BlockTags.LAPIS_ORES)
                || b.is(BlockTags.EMERALD_ORES) || b.is(BlockTags.DIAMOND_ORES)
                || b.is(Blocks.GRAVEL) || b.is(Blocks.CLAY) || b.is(Blocks.END_STONE) || b.is(Blocks.OBSIDIAN)
                || b.is(Blocks.NETHER_QUARTZ_ORE) || b.is(Blocks.ANCIENT_DEBRIS)
                || b.canBeReplaced();
    }

    /** Верх двери или высокого растения и изголовье кровати не считаются второй раз. */
    private static boolean isSecondHalf(BlockState b) {
        return (b.getBlock() instanceof BedBlock && b.getValue(BedBlock.PART) == BedPart.HEAD)
                || (b.getBlock() instanceof DoorBlock && b.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER)
                || (b.getBlock() instanceof DoublePlantBlock && b.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER);
    }

    private static void outline(ServerPlayer p, Selection s) {
        int x1 = Math.min(s.a.getX(), s.b.getX()), x2 = Math.max(s.a.getX(), s.b.getX()) + 1;
        int y1 = Math.min(s.a.getY(), s.b.getY()), y2 = Math.max(s.a.getY(), s.b.getY()) + 1;
        int z1 = Math.min(s.a.getZ(), s.b.getZ()), z2 = Math.max(s.a.getZ(), s.b.getZ()) + 1;
        for (int x = x1; x <= x2; x++) for (int y : new int[]{y1, y2}) for (int z : new int[]{z1, z2}) dot(p, x, y, z);
        for (int y = y1; y <= y2; y++) for (int x : new int[]{x1, x2}) for (int z : new int[]{z1, z2}) dot(p, x, y, z);
        for (int z = z1; z <= z2; z++) for (int x : new int[]{x1, x2}) for (int y : new int[]{y1, y2}) dot(p, x, y, z);
    }

    private static void dot(ServerPlayer p, int x, int y, int z) {
        p.serverLevel().sendParticles(p, ParticleTypes.END_ROD, true, x, y, z, 1, 0, 0, 0, 0);
    }

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text), false);
    }
}
