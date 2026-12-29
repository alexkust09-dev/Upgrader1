package upgrader;

import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Цены. Ключи вида "item:minecraft:diamond" и "mob:minecraft:pig". */
public class Values {
    public static final Map<String, Double> ALL = new TreeMap<>();

    private static final Set<String> BANNED = Set.of("air", "command_block", "chain_command_block",
            "repeating_command_block", "command_block_minecart", "structure_block", "structure_void",
            "jigsaw", "barrier", "light", "bedrock", "debug_stick", "knowledge_book", "spawner",
            "trial_spawner", "vault", "end_portal_frame", "reinforced_deepslate", "petrified_oak_slab",
            "budding_amethyst");

    private static final String ITEMS =
        "dirt=1 cobblestone=1 stone=2 sand=1 gravel=1 netherrack=1 end_stone=3 deepslate=2 cobbled_deepslate=1 " +
        "obsidian=40 crying_obsidian=60 oak_log=8 spruce_log=8 birch_log=8 jungle_log=9 acacia_log=8 dark_oak_log=8 " +
        "mangrove_log=9 cherry_log=10 crimson_stem=10 warped_stem=10 bamboo=1 coal=10 charcoal=8 raw_iron=28 iron_ingot=32 " +
        "raw_copper=8 copper_ingot=10 raw_gold=54 gold_ingot=59 redstone=8 lapis_lazuli=14 quartz=12 emerald=120 " +
        "diamond=400 ancient_debris=900 netherite_scrap=1000 amethyst_shard=12 glowstone_dust=8 flint=3 clay_ball=3 " +
        "apple=8 wheat=5 wheat_seeds=1 carrot=4 potato=4 sugar_cane=3 pumpkin=8 melon_slice=2 sweet_berries=2 " +
        "beef=10 porkchop=10 chicken=7 mutton=9 rabbit=8 cod=7 salmon=9 egg=3 milk_bucket=110 honey_bottle=15 " +
        "leather=12 feather=4 string=6 white_wool=12 bone=6 gunpowder=15 rotten_flesh=2 spider_eye=7 slime_ball=14 " +
        "ender_pearl=80 blaze_rod=100 ghast_tear=150 magma_cream=30 phantom_membrane=60 ink_sac=5 glow_ink_sac=14 " +
        "prismarine_shard=15 prismarine_crystals=20 shulker_shell=600 nether_wart=8 chorus_fruit=10 honeycomb=12 " +
        "scute=80 turtle_scute=80 armadillo_scute=40 rabbit_foot=50 nautilus_shell=300 heart_of_the_sea=2000 " +
        "echo_shard=900 disc_fragment_5=500 breeze_rod=120 heavy_core=4000 saddle=300 name_tag=300 " +
        "experience_bottle=60 totem_of_undying=2500 trident=3500 nether_star=8000 elytra=12000 dragon_egg=30000 " +
        "dragon_head=5000 dragon_breath=200 wither_skeleton_skull=1500 enchanted_golden_apple=9000 " +
        "netherite_upgrade_smithing_template=2000";

    private static final String MOBS =
        "pig=40 cow=50 sheep=40 chicken=25 rabbit=35 horse=200 donkey=200 mule=220 llama=150 wolf=120 cat=90 " +
        "fox=110 parrot=130 bee=60 goat=80 panda=300 polar_bear=200 axolotl=180 turtle=150 frog=60 camel=250 " +
        "sniffer=900 armadillo=90 allay=500 villager=300 wandering_trader=350 iron_golem=600 snow_golem=60 " +
        "mooshroom=200 dolphin=130 squid=20 glow_squid=60 cod=12 salmon=15 pufferfish=25 tropical_fish=30 " +
        "zombie=50 husk=60 drowned=80 skeleton=60 stray=80 bogged=90 spider=55 cave_spider=70 creeper=120 " +
        "enderman=250 witch=220 slime=70 magma_cube=90 blaze=300 ghast=450 piglin=150 piglin_brute=600 " +
        "hoglin=200 zombified_piglin=90 strider=120 wither_skeleton=400 shulker=1200 phantom=160 guardian=300 " +
        "elder_guardian=3000 pillager=150 vindicator=250 evoker=2800 ravager=900 breeze=500 warden=7000 " +
        "wither=10000 ender_dragon=25000";

    public static String itemKey(Item item) { return "item:" + BuiltInRegistries.ITEM.getKey(item); }

    public static String mobKey(EntityType<?> type) { return "mob:" + BuiltInRegistries.ENTITY_TYPE.getKey(type); }

    /** Цена стака: с учётом количества, износа и содержимого шалкеров. */
    public static double of(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        double v = ALL.getOrDefault(itemKey(stack.getItem()), 0.0);
        if (stack.isDamageableItem()) v *= 1.0 - (double) stack.getDamageValue() / stack.getMaxDamage();
        v *= stack.getCount();
        var inside = stack.get(DataComponents.CONTAINER);
        if (inside != null) for (ItemStack s : inside.nonEmptyItems()) v += of(s);
        return v;
    }

    public static double of(LivingEntity mob) {
        return ALL.getOrDefault(mobKey(mob.getType()), Math.max(10.0, mob.getMaxHealth() * 5));
    }

    public static void load(MinecraftServer server) {
        ALL.clear();
        for (String e : ITEMS.split(" ")) { String[] p = e.split("="); ALL.put("item:minecraft:" + p[0], Double.parseDouble(p[1])); }
        for (String e : MOBS.split(" ")) { String[] p = e.split("="); ALL.put("mob:minecraft:" + p[0], Double.parseDouble(p[1])); }

        Path file = FabricLoader.getInstance().getConfigDir().resolve("upgrader_values.json");
        var gson = new GsonBuilder().setPrettyPrinting().create();
        try {
            if (Files.exists(file)) {
                Map<String, Double> user = gson.fromJson(Files.readString(file, StandardCharsets.UTF_8),
                        new TypeToken<Map<String, Double>>() {}.getType());
                if (user != null) ALL.putAll(user);
            }
        } catch (Exception ex) {
            System.err.println("[upgrader] Ошибка в upgrader_values.json: " + ex);
        }

        fromRecipes(server);
        netherite();

        for (Item item : BuiltInRegistries.ITEM) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            if (BANNED.contains(id.getPath()) || id.getPath().endsWith("spawn_egg") || id.getNamespace().equals("upgrader")) {
                ALL.remove("item:" + id);
                continue;
            }
            double fallback = switch (new ItemStack(item).getRarity()) {
                case COMMON -> 10; case UNCOMMON -> 150; case RARE -> 800; case EPIC -> 3000;
            };
            ALL.putIfAbsent("item:" + id, fallback);
        }
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            String path = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
            boolean isMob = type.getCategory() != MobCategory.MISC
                    || Set.of("villager", "iron_golem", "snow_golem").contains(path);
            if (isMob) ALL.putIfAbsent(mobKey(type), 100.0);
        }
        try {
            if (!Files.exists(file)) Files.writeString(file, gson.toJson(ALL), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            System.err.println("[upgrader] Не удалось сохранить цены: " + ex);
        }
    }

    /** Цена крафтового предмета = сумма ингредиентов / количество на выходе. */
    private static void fromRecipes(MinecraftServer server) {
        Set<String> fixed = new HashSet<>(ALL.keySet());
        for (int pass = 0; pass < 12; pass++) {
            boolean changed = false;
            for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
                ItemStack out = holder.value().getResultItem(server.registryAccess());
                if (out.isEmpty() || fixed.contains(itemKey(out.getItem()))) continue;
                double sum = 0;
                boolean known = true;
                for (Ingredient ing : holder.value().getIngredients()) {
                    if (ing.isEmpty()) continue;
                    double best = Double.MAX_VALUE;
                    for (ItemStack s : ing.getItems()) best = Math.min(best, ALL.getOrDefault(itemKey(s.getItem()), Double.MAX_VALUE));
                    if (best == Double.MAX_VALUE) { known = false; break; }
                    sum += best;
                }
                if (!known || sum <= 0) continue;
                double v = Math.max(1, Math.ceil(sum / out.getCount()));
                String k = itemKey(out.getItem());
                if (v < ALL.getOrDefault(k, Double.MAX_VALUE)) { ALL.put(k, v); changed = true; }
            }
            if (!changed) break;
        }
    }

    private static void netherite() {
        for (String part : new String[]{"sword", "pickaxe", "axe", "shovel", "hoe", "helmet", "chestplate", "leggings", "boots"}) {
            Double base = ALL.get("item:minecraft:diamond_" + part);
            if (base != null) ALL.putIfAbsent("item:minecraft:netherite_" + part, base + 6000);
        }
        ALL.putIfAbsent("item:minecraft:netherite_ingot", 4300.0);
    }
}
