package upgrader.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import upgrader.Net;
import upgrader.UpgraderMod;

import java.util.*;

public class UpgraderScreen extends Screen {
    private static final long SPIN_MS = 4000;
    private static final int PER_PAGE = 6;

    private Net.Open data;
    private String target = "";
    private EditBox search;
    private final List<Button> results = new ArrayList<>();
    private List<String> found = new ArrayList<>();
    private int page;

    private Net.Result result;
    private long spinStart;
    private double shownStake, shownChance;
    private boolean soundPlayed;

    public UpgraderScreen(Net.Open data) {
        super(Component.literal("Апгрейдер"));
        this.data = data;
    }

    public void update(Net.Open fresh) {
        data = fresh;
        result = null;
        target = "";
        filter();
    }

    public void spin(Net.Result r) {
        result = r;
        spinStart = System.currentTimeMillis();
        shownStake = data.stake();
        shownChance = r.chance();
        soundPlayed = false;
        data = new Net.Open(0, "", data.catalog());
    }

    private boolean spinning() {
        return result != null && System.currentTimeMillis() - spinStart < SPIN_MS;
    }

    private int left() { return width / 2 - 150; }
    private int top() { return Math.max(4, height / 2 - 118); }

    @Override
    protected void init() {
        results.clear();
        int x = left(), y = top();
        addRenderableWidget(Button.builder(Component.literal("⏶ ПРОКАЧАТЬ"), b -> {
            if (!spinning() && canSpin()) ClientPlayNetworking.send(new Net.Action(target));
        }).bounds(x, y + 108, 144, 20).build());

        String[] labels = {"x2", "x4", "x8", "30%", "50%", "70%"};
        double[] mults = {2, 4, 8, 0.9 / 0.3, 0.9 / 0.5, 0.9 / 0.7};
        for (int i = 0; i < labels.length; i++) {
            double m = mults[i];
            addRenderableWidget(Button.builder(Component.literal(labels[i]), b -> pick(m))
                    .bounds(x + 147 + i * 26, y + 108, 24, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Депнуть из левой руки"), b -> {
            if (!spinning()) ClientPlayNetworking.send(new Net.Action(""));
        }).bounds(x, y + 131, 300, 18).build());

        search = new EditBox(font, x, y + 153, 250, 16, Component.literal("Поиск"));
        search.setHint(Component.literal("Поиск цели..."));
        search.setResponder(s -> { page = 0; filter(); });
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(-1)).bounds(x + 253, y + 152, 22, 18).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1)).bounds(x + 278, y + 152, 22, 18).build());

        // сетка целей: 2 колонки по 3 строки
        for (int i = 0; i < PER_PAGE; i++) {
            int index = i;
            results.add(addRenderableWidget(Button.builder(Component.empty(), btn -> {
                int n = page * PER_PAGE + index;
                if (!spinning() && n < found.size()) { target = found.get(n); result = null; }
            }).bounds(x + (i % 2) * 151, y + 172 + (i / 2) * 21, 149, 20).build()));
        }
        filter();
    }

    private void turn(int d) {
        int pages = Math.max(1, (found.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.floorMod(page + d, pages);
        labels();
    }

    private void filter() {
        String q = search.getValue().toLowerCase(Locale.ROOT);
        found = data.catalog().entrySet().stream()
                .filter(e -> e.getValue() > data.stake())
                .filter(e -> q.isEmpty() || e.getKey().contains(q) || name(e.getKey()).toLowerCase(Locale.ROOT).contains(q))
                .sorted(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey).toList();
        page = 0;
        labels();
    }

    private void labels() {
        for (int i = 0; i < results.size(); i++) {
            int n = page * PER_PAGE + i;
            Button b = results.get(i);
            b.visible = n < found.size();
            b.setTooltip(b.visible ? Tooltip.create(Component.literal(name(found.get(n)))) : null);
        }
    }

    /** Цель с ценой, ближайшей к ставка * множитель. */
    private void pick(double mult) {
        if (spinning() || data.stake() <= 0) return;
        double want = data.stake() * mult;
        found.stream().min(Comparator.comparingDouble(k -> Math.abs(data.catalog().get(k) - want)))
                .ifPresent(k -> { target = k; result = null; });
    }

    private boolean canSpin() {
        return data.stake() > 0 && data.catalog().getOrDefault(target, 0.0) > data.stake();
    }

    private static ResourceLocation id(String key) { return ResourceLocation.parse(key.substring(key.indexOf(':') + 1)); }

    private static String name(String key) {
        return key.startsWith("mob:")
                ? BuiltInRegistries.ENTITY_TYPE.get(id(key)).getDescription().getString()
                : BuiltInRegistries.ITEM.get(id(key)).getDescription().getString();
    }

    private static ItemStack icon(String key) {
        if (key.isEmpty()) return ItemStack.EMPTY;
        if (!key.startsWith("mob:")) return new ItemStack(BuiltInRegistries.ITEM.get(id(key)));
        var egg = SpawnEggItem.byId(BuiltInRegistries.ENTITY_TYPE.get(id(key)));
        return new ItemStack(egg != null ? egg : Items.NAME_TAG);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        int x = left(), y = top();
        g.fill(x - 6, y - 4, x + 306, y + 238, 0xF0151922);
        g.fill(x, y, x + 88, y + 104, 0xFF262C3A);
        g.fill(x + 212, y, x + 300, y + 104, 0xFF262C3A);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        int x = left(), y = top(), cx = x + 150, cy = y + 52;

        for (int i = 0; i < results.size(); i++) {
            Button b = results.get(i);
            if (!b.visible) continue;
            String k = found.get(page * PER_PAGE + i);
            g.renderItem(icon(k), b.getX() + 2, b.getY() + 2);
            g.drawString(font, font.plainSubstrByWidth(name(k), 126), b.getX() + 21, b.getY() + 2, 0xFFFFFFFF);
            g.drawString(font, String.valueOf(Math.round(data.catalog().get(k))), b.getX() + 21, b.getY() + 11, 0xFFF0C040);
        }

        boolean showSpin = result != null;
        double stake = showSpin ? shownStake : data.stake();
        double price = data.catalog().getOrDefault(target, 0.0);
        double chance = showSpin ? shownChance
                : canSpin() ? Math.min(UpgraderMod.MAX_CHANCE, stake / price * UpgraderMod.MAX_CHANCE) : 0;

        slot(g, x + 44, y, showSpin ? ItemStack.EMPTY : icon(data.icon()), stake);
        if (!showSpin && !data.icon().isEmpty()) label(g, name(data.icon()), x + 44, y + 54);
        slot(g, x + 256, y, icon(target), price);
        if (!target.isEmpty()) label(g, name(target), x + 256, y + 54);

        // кольцо: оранжевая дуга = шанс
        for (int a = 0; a < 360; a++) dot(g, cx, cy, a / 360.0, 40, 6, a / 360.0 < chance ? 0xFFF0A030 : 0xFF363D50);

        double pointer = 0;
        if (showSpin) {
            double t = Math.min(1, (System.currentTimeMillis() - spinStart) / (double) SPIN_MS);
            double eased = 1 - Math.pow(1 - t, 3);
            pointer = ((5 + result.roll()) * eased) % 1.0;
            if (t >= 1 && !soundPlayed) {
                soundPlayed = true;
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                        result.win() ? SoundEvents.PLAYER_LEVELUP : SoundEvents.ANVIL_LAND, 1f));
                filter();
            }
        }
        for (int r = 34; r <= 50; r += 2) dot(g, cx, cy, pointer, r, 3, 0xFFFFE070);

        String text = String.format(Locale.ROOT, "%.2f%%", chance * 100);
        g.drawCenteredString(font, text, cx, cy - 9, 0xFFE07040);
        String under = showSpin && !spinning() ? (result.win() ? "ПОБЕДА!" : "слив :(") : "шанс";
        g.drawCenteredString(font, under, cx, cy + 3, 0xFFB0B8C8);
    }

    private void label(GuiGraphics g, String text, int cx, int y) {
        g.drawCenteredString(font, font.plainSubstrByWidth(text, 84), cx, y, 0xFFFFFFFF);
    }

    private void slot(GuiGraphics g, int cx, int y, ItemStack stack, double value) {
        g.pose().pushPose();
        g.pose().translate(cx - 16, y + 18, 0);
        g.pose().scale(2, 2, 1);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
        g.drawCenteredString(font, "Ценность: " + Math.round(value), cx, y + 68, 0xFFB0B8C8);
    }

    private static void dot(GuiGraphics g, int cx, int cy, double turn, int radius, int size, int color) {
        double a = turn * Math.PI * 2;
        int px = cx + (int) Math.round(Math.sin(a) * radius) - size / 2;
        int py = cy - (int) Math.round(Math.cos(a) * radius) - size / 2;
        g.fill(px, py, px + size, py + size, color);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
