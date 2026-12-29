package upgrader;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

public class Net {
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("upgrader", name));
    }

    public record Open(double stake, String icon, Map<String, Double> catalog) implements CustomPacketPayload {
        public static final Type<Open> TYPE = Net.type("open");
        public static final StreamCodec<FriendlyByteBuf, Open> CODEC = CustomPacketPayload.codec(Open::write, Open::read);
        private void write(FriendlyByteBuf b) {
            b.writeDouble(stake);
            b.writeUtf(icon);
            b.writeMap(catalog, (buf, k) -> buf.writeUtf(k), (buf, v) -> buf.writeDouble(v));
        }
        private static Open read(FriendlyByteBuf b) {
            return new Open(b.readDouble(), b.readUtf(),
                    b.readMap(LinkedHashMap::new, buf -> buf.readUtf(), buf -> buf.readDouble()));
        }
        public Type<Open> type() { return TYPE; }
    }

    public record Result(boolean win, double roll, double chance) implements CustomPacketPayload {
        public static final Type<Result> TYPE = Net.type("result");
        public static final StreamCodec<FriendlyByteBuf, Result> CODEC = CustomPacketPayload.codec(Result::write, Result::read);
        private void write(FriendlyByteBuf b) { b.writeBoolean(win); b.writeDouble(roll); b.writeDouble(chance); }
        private static Result read(FriendlyByteBuf b) { return new Result(b.readBoolean(), b.readDouble(), b.readDouble()); }
        public Type<Result> type() { return TYPE; }
    }

    /** target = ключ цели; пустая строка = депнуть предмет из левой руки. */
    public record Action(String target) implements CustomPacketPayload {
        public static final Type<Action> TYPE = Net.type("action");
        public static final StreamCodec<FriendlyByteBuf, Action> CODEC = CustomPacketPayload.codec(Action::write, Action::read);
        private void write(FriendlyByteBuf b) { b.writeUtf(target); }
        private static Action read(FriendlyByteBuf b) { return new Action(b.readUtf()); }
        public Type<Action> type() { return TYPE; }
    }
}
