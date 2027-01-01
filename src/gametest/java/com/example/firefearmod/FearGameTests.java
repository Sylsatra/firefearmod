package com.example.firefearmod;

import com.electronwill.nightconfig.core.Config;
import com.example.firefearmod.ai.FireFearGoal;
import com.example.firefearmod.config.ConfigHolder;
import com.example.firefearmod.manager.LightFear;
import com.example.firefearmod.trauma.TraumaCapability;
import com.example.firefearmod.trauma.TraumaData;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The template floor is at relative y 1, so mobs stand at 2. One batch per test, because players frighten mobs of neighbouring tests. */
@GameTestHolder("firefearmod")
@PrefixGameTestTemplate(false)
public class FearGameTests {
    private static final BlockPos MIDDLE = new BlockPos(14, 2, 16), DANGER = new BlockPos(18, 2, 16);
    private static final ResourceLocation PEOPLE = new ResourceLocation("firefearmod", "llama_people");

    /** A mob facing east without its default goals. */
    private static <T extends Mob> T mob(GameTestHelper helper, EntityType<T> type, BlockPos at) {
        T mob = helper.spawn(type, at);
        mob.goalSelector.removeAllGoals(goal -> !(goal instanceof FireFearGoal));
        mob.targetSelector.removeAllGoals(goal -> true);
        mob.setYRot(-90);
        mob.setYHeadRot(-90);
        mob.setYBodyRot(-90);
        return mob;
    }

    /** Faces west, toward the mob. */
    private static FakePlayer player(GameTestHelper helper, BlockPos at, Item held) {
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Fear"));
        player.moveTo(helper.absoluteVec(Vec3.atBottomCenterOf(at)));
        player.setYRot(90);
        player.setYHeadRot(90);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(held));
        helper.getLevel().addNewPlayer(player);
        return player;
    }

    private static double from(GameTestHelper helper, Mob mob, BlockPos at) {
        return mob.position().distanceTo(helper.absoluteVec(Vec3.atBottomCenterOf(at)));
    }

    private static void flees(GameTestHelper helper, FakePlayer player, Mob mob) {
        helper.succeedWhen(() -> {
            helper.assertTrue(from(helper, mob, DANGER) > 8, "Only " + from(helper, mob, DANGER) + " blocks away");
            player.discard();
        });
    }

    private static void stays(GameTestHelper helper, FakePlayer player, Mob mob) {
        helper.onEachTick(() -> {
            if (from(helper, mob, MIDDLE) > 1.5) {
                player.discard();
                throw new GameTestAssertException("It moved " + from(helper, mob, MIDDLE) + " blocks");
            }
        });
        helper.runAtTickTime(100, () -> {
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "floor", batch = "fearFire", timeoutTicks = 300)
    public static void aCowRunsFromAFire(GameTestHelper helper) {
        helper.setBlock(DANGER, Blocks.CAMPFIRE);
        flees(helper, player(helper, new BlockPos(14, 2, 24), Items.AIR), mob(helper, EntityType.COW, MIDDLE));
    }

    @GameTest(template = "floor", batch = "fearZombie", timeoutTicks = 300)
    public static void soDoesAHusk(GameTestHelper helper) {
        helper.setBlock(DANGER, Blocks.CAMPFIRE);
        flees(helper, player(helper, new BlockPos(14, 2, 24), Items.AIR), mob(helper, EntityType.HUSK, MIDDLE));
    }

    @GameTest(template = "floor", batch = "fearCold", timeoutTicks = 120)
    public static void notFromAColdOne(GameTestHelper helper) {
        helper.setBlock(DANGER, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
        stays(helper, player(helper, new BlockPos(14, 2, 24), Items.AIR), mob(helper, EntityType.COW, MIDDLE));
    }

    @GameTest(template = "floor", batch = "fearHidden", timeoutTicks = 120)
    public static void notFromAFireBehindAWall(GameTestHelper helper) {
        for (int z = 0; z < 32; z++) for (int y = 2; y < 7; y++) helper.setBlock(new BlockPos(16, y, z), Blocks.STONE);
        helper.setBlock(DANGER, Blocks.CAMPFIRE);
        stays(helper, player(helper, new BlockPos(14, 2, 24), Items.AIR), mob(helper, EntityType.COW, MIDDLE));
    }

    @GameTest(template = "floor", batch = "fearSword", timeoutTicks = 300)
    public static void aCowRunsFromASword(GameTestHelper helper) {
        flees(helper, player(helper, DANGER, Items.IRON_SWORD), mob(helper, EntityType.COW, MIDDLE));
    }

    @GameTest(template = "floor", batch = "fearHands", timeoutTicks = 120)
    public static void notFromEmptyHands(GameTestHelper helper) {
        stays(helper, player(helper, DANGER, Items.AIR), mob(helper, EntityType.COW, MIDDLE));
    }

    @GameTest(template = "floor", batch = "fearCreative", timeoutTicks = 120)
    public static void notFromACreativePlayer(GameTestHelper helper) {
        var player = player(helper, DANGER, Items.IRON_SWORD);
        player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
        stays(helper, player, mob(helper, EntityType.COW, MIDDLE));
    }

    /** The panic and recovery thresholds differ, which prevents flickering between the two states. */
    @GameTest(template = "floor", batch = "fearLight", timeoutTicks = 60)
    public static void lightHasAGap(GameTestHelper helper) {
        helper.setBlock(MIDDLE, Blocks.TORCH);
        // Light updates are processed a few ticks later.
        helper.runAtTickTime(40, () -> {
            var level = helper.getLevel();
            var layer = LightFear.Layer.BLOCK;
            BlockPos bright = helper.absolutePos(MIDDLE.east(2)), dim = helper.absolutePos(MIDDLE.east(4)), dark = helper.absolutePos(MIDDLE.east(8));
            var ofDark = new LightFear(true, LightFear.Mode.BELOW, 6, layer, 5);
            helper.assertTrue(ofDark.sampleBrightness(level, bright) == 12 && ofDark.sampleBrightness(level, dim) == 10 && ofDark.sampleBrightness(level, dark) == 6, "Light of the torch");
            helper.assertTrue(ofDark.isSafe(level, bright) && !ofDark.isViolation(level, bright), "Beside the torch it is safe");
            helper.assertFalse(ofDark.isSafe(level, dim) || ofDark.isViolation(level, dim), "In the gap it is neither");
            helper.assertTrue(ofDark.isViolation(level, dark) && !ofDark.isSafe(level, dark), "In the dark it is afraid");
            var ofLight = new LightFear(true, LightFear.Mode.ABOVE, 12, layer, 4);
            helper.assertTrue(ofLight.isViolation(level, bright) && !ofLight.isSafe(level, bright), "Who fears light is afraid beside the torch");
            helper.assertFalse(ofLight.isSafe(level, dim) || ofLight.isViolation(level, dim), "In the gap it is neither, again");
            helper.assertTrue(ofLight.isSafe(level, dark) && !ofLight.isViolation(level, dark), "And safe in the dark");
            helper.succeed();
        });
    }

    @GameTest(template = "floor", batch = "fearNames")
    public static void theDefaultsNameRealThings(GameTestHelper helper) {
        var unknown = new ArrayList<String>();
        for (Config group : ConfigHolder.FEAR_GROUPS.get()) for (String list : List.of("mobs", "feared_blocks", "feared_items", "feared_entities")) {
            for (Config one : group.<List<Config>>getOptional(list).orElse(List.of())) {
                String name = one.get("id");
                if (name.startsWith("#")) continue;
                var id = new ResourceLocation(name);
                // Block lists may also name entities, such as the end crystal.
                boolean known = switch (list) {
                    case "feared_blocks" -> ForgeRegistries.BLOCKS.containsKey(id) || ForgeRegistries.ENTITY_TYPES.containsKey(id);
                    case "feared_items" -> ForgeRegistries.ITEMS.containsKey(id);
                    default -> ForgeRegistries.ENTITY_TYPES.containsKey(id);
                };
                if (!known && id.getNamespace().equals("minecraft")) unknown.add(group.get("group_id") + " " + list + " " + id);
            }
        }
        helper.assertTrue(unknown.isEmpty(), "Unknown: " + unknown);
        helper.succeed();
    }

    // Trauma is disabled by default; each of these tests enables it and its batch disables it again.

    private static int stage(Mob mob) {
        return TraumaCapability.get(mob).orElseThrow(() -> new GameTestAssertException("No memory")).getStage(PEOPLE);
    }

    private static void learning(boolean on) {
        ConfigHolder.INTERGENERATIONAL_TRAUMA_ENABLED.set(on);
    }

    @AfterBatch(batch = "traumaHurt") public static void afterHurt(net.minecraft.server.level.ServerLevel level) { learning(false); }
    @AfterBatch(batch = "traumaChild") public static void afterChild(net.minecraft.server.level.ServerLevel level) { learning(false); }
    @AfterBatch(batch = "traumaForced") public static void afterForced(net.minecraft.server.level.ServerLevel level) { learning(false); }

    @GameTest(template = "floor", batch = "traumaHurt", timeoutTicks = 100)
    public static void aHurtLlamaLearnsAndSoDoesWhoSawIt(GameTestHelper helper) {
        learning(true);
        var victim = mob(helper, EntityType.LLAMA, MIDDLE.east(2));
        var witness = mob(helper, EntityType.LLAMA, MIDDLE);
        var blind = mob(helper, EntityType.LLAMA, MIDDLE.west(4));
        blind.setYRot(90);
        blind.setYHeadRot(90);
        blind.setYBodyRot(90);
        var player = player(helper, DANGER, Items.AIR);
        helper.runAtTickTime(10, () -> {
            helper.assertTrue(stage(victim) == 0, "Nothing has happened yet");
            victim.hurt(helper.getLevel().damageSources().generic(), 1);
            helper.assertTrue(stage(victim) == 0, "A fall teaches nothing about people");
            victim.invulnerableTime = 0;
            victim.hurt(helper.getLevel().damageSources().playerAttack(player), 1);
            helper.assertTrue(stage(victim) == 1, "It was hit by a player");
            helper.assertTrue(stage(witness) == 1, "It saw that");
            helper.assertTrue(stage(blind) == 0, "It looked the other way");
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "floor", batch = "traumaChild", timeoutTicks = 100)
    public static void aFoalInheritsTheFear(GameTestHelper helper) {
        learning(true);
        Llama mother = mob(helper, EntityType.LLAMA, MIDDLE), father = mob(helper, EntityType.LLAMA, MIDDLE.east(1));
        // Llamas created without finalizeSpawn have no strength, which breaks breeding.
        for (Llama parent : List.of(mother, father)) {
            var tag = new net.minecraft.nbt.CompoundTag();
            parent.addAdditionalSaveData(tag);
            tag.putInt("Strength", 3);
            parent.readAdditionalSaveData(tag);
        }
        TraumaCapability.get(mother).orElseThrow(IllegalStateException::new).setStage(PEOPLE, 1, 3);
        mother.spawnChildFromBreeding(helper.getLevel(), father);
        var foals = helper.getLevel().getEntitiesOfClass(Llama.class, mother.getBoundingBox().inflate(4), Llama::isBaby);
        helper.assertTrue(foals.size() == 1, "Foals: " + foals.size());
        helper.assertTrue(stage(foals.get(0)) == 1, "It has the fear of its mother");
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "traumaSave")
    public static void theMemoryIsSaved(GameTestHelper helper) {
        var data = new TraumaData();
        data.setStage(PEOPLE, 2, 3);
        var again = new TraumaData();
        again.deserializeNBT(data.serializeNBT());
        helper.assertTrue(again.getStage(PEOPLE) == 2, "Stage after loading: " + again.getStage(PEOPLE));
        again.setStage(PEOPLE, 9, 3);
        helper.assertTrue(again.getStage(PEOPLE) == 2, "It never passes the highest stage: " + again.getStage(PEOPLE));
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "traumaForced", timeoutTicks = 260)
    public static void pigsBreedAgainAfterTheirRest(GameTestHelper helper) {
        learning(true);
        Pig one = mob(helper, EntityType.PIG, MIDDLE), two = mob(helper, EntityType.PIG, MIDDLE.east(1));
        one.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        two.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        helper.runAtTickTime(200, () -> {
            int young = helper.getLevel().getEntitiesOfClass(Pig.class, one.getBoundingBox().inflate(16), Pig::isBaby).size();
            helper.assertTrue(young > 1, "Piglets after 200 ticks: " + young);
            helper.assertTrue(young < 13, "They must rest in between: " + young);
            helper.succeed();
        });
    }

    @GameTest(template = "floor", batch = "traumaNatural", timeoutTicks = 260)
    public static void sheepStopAtTheLimit(GameTestHelper helper) {
        Sheep one = mob(helper, EntityType.SHEEP, MIDDLE);
        mob(helper, EntityType.SHEEP, MIDDLE.east(1));
        helper.runAtTickTime(240, () -> {
            var all = helper.getLevel().getEntitiesOfClass(Sheep.class, one.getBoundingBox().inflate(24));
            long young = all.stream().filter(Sheep::isBaby).count();
            helper.assertTrue(young > 0, "No lambs");
            // The limit counts all nearby sheep, including the parents.
            helper.assertTrue(all.size() <= 6, "Sheep: " + all.size());
            helper.succeed();
        });
    }
}
