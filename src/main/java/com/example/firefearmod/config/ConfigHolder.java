package com.example.firefearmod.config;

import com.electronwill.nightconfig.core.Config;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class ConfigHolder {
    public static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.ConfigValue<String> CONFIG_SCHEMA_VERSION;
    public static final ForgeConfigSpec.ConfigValue<List<? extends Config>> FEAR_GROUPS;
    public static final ForgeConfigSpec.BooleanValue SKIP_BLOCK_CHECK_IF_FIRE_TICK_OFF;
    public static final ForgeConfigSpec.IntValue SCAN_COOLDOWN_TICKS;
    public static final ForgeConfigSpec.IntValue BLOCK_CHECK_PLAYER_RADIUS;
    public static final ForgeConfigSpec.BooleanValue INTERGENERATIONAL_TRAUMA_ENABLED;
    public static final ForgeConfigSpec.IntValue MAX_TRAUMA_STAGES_PER_GROUP;
    public static final ForgeConfigSpec.BooleanValue CHECK_ALL_MOB_HELD_ITEMS;
    public static final ForgeConfigSpec.IntValue MOB_HELD_ITEM_CHECK_RADIUS;
    public static final ForgeConfigSpec.IntValue CACHE_TTL_TICKS;

    private static String targetSchemaVersion = "";

    static {
        CONFIG_SCHEMA_VERSION = BUILDER
                .comment("The mod version that last updated this file. Leave it alone.")
                .define("config_schema_version", "");
        BUILDER.push("Fear Groups");
        FEAR_GROUPS = BUILDER
                .comment(
                    "Which mobs are afraid of what. Each group has:",
                    " group_id: any name, different for each group (required)",
                    " mobs: the mobs in the group, by id. Add nbt or custom_name to pick only some of them (required)",
                    " blacklist: mobs to leave out, written like mobs",
                    " feared_blocks: blocks they run from, by id or #tag. Add states or nbt to be more exact (required, may be empty)",
                    " feared_items: items they run from when someone holds them, by id or #tag (required, may be empty)",
                    " feared_entities: mobs or players they run from, by id or #tag",
                    " flee_speed: how fast they run, 1.0 is their normal speed (1.2 if left out)",
                    " search_radius: how many blocks away they notice danger (8 if left out)",
                    " flee_distance: how many blocks they try to get away (same as search_radius if left out)",
                    " panic_amplitude: how many blocks they swerve from side to side while running (0 = straight)",
                    " panic_frequency: how quickly they swerve (0.1 if left out)",
                    " light_fear: makes them avoid bright or dark places, see below",
                    "Each feared block, item or entity can also have:",
                    " fear_override: true = they run even while attacking (false if left out)",
                    " temptation: true = it keeps them calm instead of scaring them (false if left out)",
                    " search_radius, panic_amplitude, panic_frequency: like above, for this one thing",
                    " visibility_mode (entities only): LOOK_BASED = they must be facing it, ALWAYS = they notice it behind them too",
                    "light_fear has:",
                    " enabled: true or false (false if left out)",
                    " mode: ABOVE = afraid of bright places, BELOW = afraid of dark places",
                    " threshold: the light level where it starts, 0 to 15 (11 if left out)",
                    " layer: BLOCK = torches and other blocks, SKY = daylight, COMBINED = whichever is brighter",
                    " hysteresis: extra light levels before they feel safe, stops them running back and forth (1 if left out)")
                .defineList("fear_groups", ConfigHolder::defaultGroups, obj -> obj instanceof Config);
        BUILDER.pop();
        BUILDER.push("Optimizations");
        SKIP_BLOCK_CHECK_IF_FIRE_TICK_OFF = BUILDER
            .comment("Mobs ignore feared blocks while the game rule doFireTick is off.")
            .define("skipBlockCheckIfFireTickOff", true);
        SCAN_COOLDOWN_TICKS = BUILDER
            .comment(
                "How often a mob looks for danger, in ticks (20 ticks = 1 second).",
                "Higher is easier on the server, but mobs react later.")
            .defineInRange("scanCooldownTicks", 15, 1, 200);
        BLOCK_CHECK_PLAYER_RADIUS = BUILDER
            .comment("Mobs only look for feared blocks while a player is within this many blocks. Lower is easier on the server.")
            .defineInRange("blockCheckPlayerRadius", 16, 1, 64);
        CHECK_ALL_MOB_HELD_ITEMS = BUILDER
                .comment("true = mobs also fear items held by other mobs, not only by players. Slower with many mobs around.")
                .define("checkAllMobHeldItems", false);
        MOB_HELD_ITEM_CHECK_RADIUS = BUILDER
                .comment("With checkAllMobHeldItems on: only look at mobs within this many blocks of a player.")
                .defineInRange("mobHeldItemCheckRadius", 32, 8, 128);
        CACHE_TTL_TICKS = BUILDER
                .comment(
                    "How long a mob remembers what scares or calms it before checking again, in ticks (20 ticks = 1 second).",
                    "Lower reacts faster, higher is easier on the server.")
                .defineInRange("cacheTTLTicks", 20, 5, 100);
        BUILDER.pop();
        BUILDER.push("IntergenerationalTrauma");
        INTERGENERATIONAL_TRAUMA_ENABLED = BUILDER
            .comment(
                "Mobs learn fears when they get hurt and pass them on to their young.",
                "Uses the trauma groups from datapacks instead of the fear groups above.")
            .define("intergenerationalTraumaEnabled", false);
        MAX_TRAUMA_STAGES_PER_GROUP = BUILDER
            .comment("How strong a learned fear can get. Each trauma group has its own stages, this is the highest one mobs can reach.")
            .defineInRange("maxTraumaStagesPerGroup", 3, 1, 32);
        BUILDER.pop();
        SPEC = BUILDER.build();
    }

    private static List<Config> defaultGroups() {
        List<Config> groups = new ArrayList<>();
        groups.add(createDefaultUndeadGroup());
        groups.add(createDefaultArthropodGroup());
        groups.add(createDefaultTeachingGroup());
        groups.add(createDefaultVillagerLowLightGroup());
        groups.add(createDefaultPassiveGroup());
        groups.add(createDefaultSporeGroup());
        return groups;
    }

    private static Config createDefaultUndeadGroup() {
        Config group = Config.inMemory();
        group.set("group_id", "hostile_fire_fear");
        group.set("flee_speed", 1.15);
        group.set("search_radius", 10);
        group.set("mobs", List.of(
            createMobDef("minecraft:zombie"),
            createMobDef("minecraft:skeleton"),
            createMobDef("minecraft:husk"),
            createMobDef("minecraft:stray"),
            createMobDef("minecraft:zombie_villager"),
            createMobDef("minecraft:phantom"),
            createMobDef("minecraft:drowned"),
            createMobDef("minecraft:piglin"),
            createMobDef("minecraft:piglin_brute"),
            createMobDef("minecraft:vindicator"),
            createMobDef("minecraft:evoker"),
            createMobDef("minecraft:illusioner"),
            createMobDef("minecraft:ravager"),
            createMobDef("minecraft:pillager"),
            createMobDef("minecraft:witch"),
            createMobDef("minecraft:vex"),
            createMobDef("minecraft:warden"),
            createMobDef("minecraft:wither_skeleton"),
            createMobDef("minecraft:slime"),
            createMobDef("minecraft:creeper")
        ));
        group.set("feared_blocks", List.of(
            createFearSourceDef("minecraft:fire"),
            createFearSourceDef("minecraft:soul_fire"),
            createFearSourceDef("minecraft:lava"),
            createFearSourceDef("minecraft:magma_block"),
            createFearSourceDef("minecraft:tnt"),
            createFearSourceDef("minecraft:end_crystal"),
            createFearSourceDef("minecraft:tnt_minecart"),
            createFearSourceDefWithStates("minecraft:campfire", Map.of("lit", "true")),
            createFearSourceDefWithStates("minecraft:soul_campfire", Map.of("lit", "true"))
        ));
        group.set("feared_items", List.of(
            createFearSourceDef("minecraft:flint_and_steel")
        ));
        return group;
    }

    private static Config createDefaultVillagerLowLightGroup() {
        Config group = Config.inMemory();
        group.set("group_id", "villager_low_light_fear");
        group.set("flee_speed", 1.05);
        group.set("search_radius", 12);
        group.set("mobs", List.of(
            createMobDef("minecraft:villager")
        ));
        group.set("feared_blocks", List.of());
        group.set("feared_items", List.of());

        Config lf = group.createSubConfig();
        lf.set("enabled", true);
        lf.set("mode", "BELOW");
        lf.set("threshold", 6);     
        lf.set("layer", "COMBINED");
        lf.set("hysteresis", 2);
        group.set("light_fear", lf);
        return group;
    }

    private static Config createDefaultArthropodGroup() {
        Config group = Config.inMemory();
        group.set("group_id", "arthropod_custom_fear");
        group.set("flee_speed", 1.2);
        group.set("search_radius", 8);
        group.set("mobs", List.of(
            createMobDef("minecraft:spider"),
            createMobDef("minecraft:cave_spider"),
            createMobDef("minecraft:silverfish"),
            createMobDefWithNbt("minecraft:endermite", "{PlayerSpawned:1b}")
        ));
        group.set("feared_blocks", List.of(
            createFearSourceDef("minecraft:magma_block")
        ));
        group.set("feared_items", List.of(
            createFearSourceDefWithNbt("minecraft:stone_sword", "{Enchantments:[{id:\"minecraft:bane_of_arthropods\"}]}")
        ));
        return group;
    }
    private static Config createDefaultTeachingGroup() {
        Config group = Config.inMemory();
        group.set("group_id", "teaching_example_zombies");
        group.set("flee_speed", 2.0);
        group.set("search_radius", 16);

        group.set("mobs", List.of(

            createMobDefWithNbt("minecraft:zombie", "{Silent:1b}"),

            createMobDefWithCustomName("minecraft:drowned", "Patches")
        ));

        group.set("feared_blocks", List.of(
            createFearSourceDef("minecraft:beacon"),

            createFearSourceDefWithStates("minecraft:conduit", Map.of("waterlogged", "false")),

            createFearSourceDefWithNbt("minecraft:spawner", "{SpawnData:{entity:{id:\"minecraft:skeleton\"}}}")
        ));

        group.set("feared_items", List.of(
        createFearSourceDef("minecraft:golden_apple"),

            createFearSourceDefWithNbt("minecraft:netherite_sword", "{Enchantments:[{id:\"minecraft:smite\"}]}"),

            createFearSourceDefWithCustomName("minecraft:paper", "Exorcism Scroll")
        ));

        group.set("feared_entities", List.of(
            createFearedEntityDefWithOverride("minecraft:wolf"),
            createFearedEntityDefWithNbt("minecraft:endermite", "{PlayerSpawned:1b}", false),
            createFearedEntityDef("#minecraft:skeletons"),
            createProfessorFearEntity()
        ));

        return group;
    }

        private static Config createDefaultPassiveGroup() {
        Config group = Config.inMemory();
        group.set("group_id", "scaredy_cat");
        group.set("flee_speed", 1.25);
        group.set("search_radius", 12);
        group.set("mobs", List.of(
            createMobDef("minecraft:cat"),
            createMobDef("minecraft:chicken"),
            createMobDef("minecraft:cod"),
            createMobDef("minecraft:cow"),
            createMobDef("minecraft:dolphin"),
            createMobDef("minecraft:donkey"),
            createMobDef("minecraft:horse"),
            createMobDef("minecraft:mooshroom"),
            createMobDef("minecraft:mule"),
            createMobDef("minecraft:ocelot"),
            createMobDef("minecraft:parrot"),
            createMobDef("minecraft:pig"),
            createMobDef("minecraft:rabbit"),
            createMobDef("minecraft:salmon"),
            createMobDef("minecraft:sheep"),
            createMobDef("minecraft:squid"),
            createMobDef("minecraft:tropical_fish"),
            createMobDef("minecraft:turtle"),
            createMobDef("minecraft:glow_squid"),
            createMobDef("minecraft:pufferfish"),
            createMobDef("minecraft:axolotl"),
            createMobDef("minecraft:fox"),
            createMobDef("minecraft:goat"),
            createMobDef("minecraft:llama"),
            createMobDef("minecraft:panda"),
            createMobDef("minecraft:polar_bear"),
            createMobDef("minecraft:bat"),
            createMobDef("minecraft:bee"),
            createMobDef("minecraft:villager"),
            createMobDef("minecraft:wandering_trader"),
            createMobDef("minecraft:trader_llama"),
            createMobDef("minecraft:iron_golem"),
            createMobDef("minecraft:snow_golem"),
            createMobDef("minecraft:allay")
        ));
        group.set("feared_blocks", List.of(
            createFearSourceDef("minecraft:fire"),
            createFearSourceDef("minecraft:soul_fire"),
            createFearSourceDef("minecraft:lava"),
            createFearSourceDefWithStates("minecraft:campfire", Map.of("lit", "true")),
            createFearSourceDefWithStates("minecraft:soul_campfire", Map.of("lit", "true"))
        ));
        group.set("feared_items", List.of(
            createFearSourceDef("minecraft:flint_and_steel"),
            createFearSourceDef("minecraft:wooden_sword"),
            createFearSourceDef("minecraft:wooden_axe"),
            createFearSourceDef("minecraft:stone_sword"),
            createFearSourceDef("minecraft:stone_axe"),
            createFearSourceDef("minecraft:iron_sword"),
            createFearSourceDef("minecraft:iron_axe"),
            createFearSourceDef("minecraft:golden_sword"),
            createFearSourceDef("minecraft:golden_axe"),
            createFearSourceDef("minecraft:diamond_sword"),
            createFearSourceDef("minecraft:diamond_axe"),
            createFearSourceDef("minecraft:netherite_sword"),
            createFearSourceDef("minecraft:netherite_axe"),
            createFearSourceDef("minecraft:trident"),
            createFearSourceDef("minecraft:bow"),
            createFearSourceDef("minecraft:crossbow")
        ));
        return group;
    }

        private static Config createDefaultSporeGroup() {
        Config group = Config.inMemory();
        group.set("group_id", "Spore_fire_fear");
        group.set("flee_speed", 1.2);
        group.set("search_radius", 12);
        group.set("mobs", List.of(
            createMobDef("spore:braiomil"),
            createMobDef("spore:braurei"),
            createMobDef("spore:brot"),
            createMobDef("spore:brute"),
            createMobDef("spore:busser"),
            createMobDef("spore:inf_construct"),
            createMobDef("spore:delusioner"),
            createMobDef("spore:gastgaber"),
            createMobDef("spore:gazenbreacher"),
            createMobDef("spore:griefer"),
            createMobDef("spore:hevoker"),
            createMobDef("spore:hidenburg"),
            createMobDef("spore:howitzer"),
            createMobDef("spore:howler"),
            createMobDef("spore:hvindicator"),
            createMobDef("spore:inf_drownded"),
            createMobDef("spore:inf_evoker"),
            createMobDef("spore:inf_hazmat"),
            createMobDef("spore:husk"),
            createMobDef("spore:inf_pillager"),
            createMobDef("spore:inf_player"),
            createMobDef("spore:inf_villager"),
            createMobDef("spore:inf_vindicator"),
            createMobDef("spore:inf_wanderer"),
            createMobDef("spore:inf_witch"),
            createMobDef("spore:inf_human"),
            createMobDef("spore:jagd"),
            createMobDef("spore:knight"),
            createMobDef("spore:lacerator"),
            createMobDef("spore:inquisitor"),
            createMobDef("spore:leaper"),
            createMobDef("spore:mound"),
            createMobDef("spore:nuclea"),
            createMobDef("spore:ogre"),
            createMobDef("spore:plagued"),
            createMobDef("spore:proto"),
            createMobDef("spore:reconstructor"),
            createMobDef("spore:scamper"),
            createMobDef("spore:scavenger"),
            createMobDef("spore:scent"),
            createMobDef("spore:sieger"),
            createMobDef("spore:specter"),
            createMobDef("spore:spitter"),
            createMobDef("spore:stalker"),
            createMobDef("spore:thorn"),
            createMobDef("spore:umarmed"),
            createMobDef("spore:usurper"),
            createMobDef("spore:verva"),
            createMobDef("spore:vigil"),
            createMobDef("spore:volatile"),
            createMobDef("spore:wendigo")
        ));
        group.set("feared_blocks", List.of(
            createFearSourceDef("minecraft:fire"),
            createFearSourceDef("minecraft:soul_fire"),
            createFearSourceDef("minecraft:lava"),
            createFearSourceDef("minecraft:magma_block"),
            createFearSourceDef("minecraft:tnt"),
            createFearSourceDef("minecraft:end_crystal"),
            createFearSourceDef("minecraft:tnt_minecart"),
            createFearSourceDefWithStates("minecraft:campfire", Map.of("lit", "true")),
            createFearSourceDefWithStates("minecraft:soul_campfire", Map.of("lit", "true"))
        ));
        group.set("feared_items", List.of(
            createFearSourceDef("minecraft:flint_and_steel")
        ));
        return group;
    }

    private static Config createMobDef(String id) {
        Config table = Config.inMemory();
        table.set("id", id);
        return table;
    }

    private static Config createMobDefWithNbt(String id, String nbt) {
        Config table = createMobDef(id);
        table.set("nbt", nbt);
        return table;
    }

    private static Config createFearSourceDef(String id) {
        Config table = Config.inMemory();
        table.set("id", id);
        return table;
    }

    private static Config createFearSourceDefWithNbt(String id, String nbt) {
        Config table = createFearSourceDef(id);
        table.set("nbt", nbt);
        return table;
    }

    private static Config createFearSourceDefWithStates(String id, Map<String, String> states) {
        Config table = Config.inMemory();
        table.set("id", id);
        Config statesTable = table.createSubConfig();
        states.forEach(statesTable::set);
        table.set("states", statesTable);
        return table;
    }

    private static Config createFearSourceDefWithCustomName(String id, String name) {
        Config table = createFearSourceDef(id);
        table.set("custom_name", name);
        return table;
    }

    private static Config createMobDefWithCustomName(String id, String name) {
        Config table = createMobDef(id);
        table.set("custom_name", name);
        return table;
    }

    private static Config createFearedEntityDef(String id) {
        Config table = Config.inMemory();
        table.set("id", id);
        return table;
    }

    private static Config createFearedEntityDefWithOverride(String id) {
        Config table = createFearedEntityDef(id);
        table.set("fear_override", true);
        return table;
    }

    private static Config createFearedEntityDefWithCustomName(String id, String name, boolean fearOverride) {
        Config table = createFearedEntityDef(id);
        table.set("custom_name", name);
        if (fearOverride) {
            table.set("fear_override", true);
        }
        return table;
    }

    private static Config createFearedEntityDefWithNbt(String id, String nbt, boolean fearOverride) {
        Config table = createFearedEntityDef(id);
        table.set("nbt", nbt);
        if (fearOverride) {
            table.set("fear_override", true);
        }
        return table;
    }

    private static Config createProfessorFearEntity() {
        Config table = createFearedEntityDefWithCustomName("minecraft:player", "Professor Fear", true);
        table.set("nbt", "{Tags:[\"fear_trainer\"]}");
        return table;
    }

    public static void setTargetSchemaVersion(String version) {
        targetSchemaVersion = Objects.requireNonNullElse(version, "");
    }

    /**
     * Fills an empty list of groups and brings the file up to this version. Must not run while the config loads: the file
     * watcher then reads the same config on its own thread. Each set() also writes the file.
     */
    public static void update() {
        if (FEAR_GROUPS.get().isEmpty()) {
            FEAR_GROUPS.set(defaultGroups());
        }
        if (!Objects.equals(CONFIG_SCHEMA_VERSION.get(), targetSchemaVersion)) {
            updateTeachingExampleGroup();
            CONFIG_SCHEMA_VERSION.set(targetSchemaVersion);
        }
    }

    private static void updateTeachingExampleGroup() {
        List<? extends Config> groups = FEAR_GROUPS.get();
        for (Config group : groups) {
            String id = Objects.toString(group.get("group_id"), "");
            if (!"teaching_example_zombies".equals(id)) {
                continue;
            }
            group.set("feared_entities", List.of(
                    createFearedEntityDefWithOverride("minecraft:wolf"),
                    createFearedEntityDefWithNbt("minecraft:endermite", "{PlayerSpawned:1b}", false),
                    createFearedEntityDef("#minecraft:skeletons"),
                    createProfessorFearEntity()
            ));
            break;
        }
    }
}