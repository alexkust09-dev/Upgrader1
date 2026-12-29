package upgrader;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

/** Всё, что сохраняется вместе с миром. */
public class UpgraderState extends SavedData {
    private CompoundTag given = new CompoundTag();   // кому уже выдали апгрейдер
    private CompoundTag stakes = new CompoundTag();  // депы игроков
    private CompoundTag placed = new CompoundTag();  // поставленные блоки

    private static final Factory<UpgraderState> FACTORY =
            new Factory<>(UpgraderState::new, UpgraderState::load, null);

    public static UpgraderState get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "upgrader");
    }

    private static UpgraderState load(CompoundTag tag, HolderLookup.Provider lookup) {
        UpgraderState s = new UpgraderState();
        s.given = tag.getCompound("given");
        s.stakes = tag.getCompound("stakes");
        s.placed = tag.getCompound("placed");
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.put("given", given);
        tag.put("stakes", stakes);
        tag.put("placed", placed);
        return tag;
    }

    public boolean firstTime(UUID id) {
        if (given.getBoolean(id.toString())) return false;
        given.putBoolean(id.toString(), true);
        setDirty();
        return true;
    }

    public double stake(UUID id) { return stakes.getCompound(id.toString()).getDouble("value"); }

    public String icon(UUID id) { return stakes.getCompound(id.toString()).getString("icon"); }

    public void addStake(UUID id, double value, String icon) {
        CompoundTag t = new CompoundTag();
        t.putDouble("value", stake(id) + value);
        t.putString("icon", icon);
        stakes.put(id.toString(), t);
        setDirty();
    }

    public void clearStake(UUID id) {
        stakes.remove(id.toString());
        setDirty();
    }

    private static String key(ServerLevel level, BlockPos pos) {
        return level.dimension().location() + "@" + pos.asLong();
    }

    private static String blockId(ServerLevel level, BlockPos pos) {
        return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
    }

    public void remember(ServerLevel level, BlockPos pos) {
        placed.putString(key(level, pos), blockId(level, pos));
        setDirty();
    }

    public boolean isPlaced(ServerLevel level, BlockPos pos) {
        String k = key(level, pos);
        return placed.contains(k) && placed.getString(k).equals(blockId(level, pos));
    }

    public void forget(ServerLevel level, BlockPos pos) {
        placed.remove(key(level, pos));
        setDirty();
    }
}
