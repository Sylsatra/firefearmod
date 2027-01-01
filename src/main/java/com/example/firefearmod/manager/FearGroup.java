package com.example.firefearmod.manager;

import com.electronwill.nightconfig.core.Config;
import com.example.firefearmod.api.JavaPredicates;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

public record FearGroup(
        String groupId,
        double fleeSpeed,
        int searchRadius,
        int fleeDistance,
        double panicAmplitude,
        double panicFrequency,
        List<MobDefinition> mobs,
        List<MobDefinition> blacklist,
        List<FearSourceDefinition> fearedBlocks,
        List<FearSourceDefinition> fearedItems,
        List<FearedEntityDefinition> fearedEntities,
        List<FearSourceDefinition> fearedLights
) implements IFearProfile {

    public static FearGroup fromConfig(Config config) {
        String groupId = config.get("group_id");
        double fleeSpeed = config.getOptional("flee_speed").map(o -> ((Number) o).doubleValue()).orElse(1.2);
        int searchRadius = config.getOptional("search_radius").map(o -> ((Number) o).intValue()).orElse(8);
        int fleeDistance = config.getOptional("flee_distance").map(o -> ((Number) o).intValue()).orElse(searchRadius);
        double panicAmplitude = config.getOptional("panic_amplitude").map(o -> ((Number)o).doubleValue()).orElse(IFearProfile.DEFAULT_PANIC_AMPLITUDE);
        double panicFrequency = config.getOptional("panic_frequency").map(o -> ((Number)o).doubleValue()).orElse(IFearProfile.DEFAULT_PANIC_FREQUENCY);
        List<MobDefinition> mobs = config.getOptional("mobs").map(o -> ((List<Config>)o).stream().map(MobDefinition::fromConfig).collect(Collectors.toList())).orElse(List.of());
        List<MobDefinition> blacklist = config.getOptional("blacklist")
                .map(o -> (List<Config>) o)
                .map(list -> list.stream().map(MobDefinition::fromConfig).collect(Collectors.toList()))
                .orElse(List.of());
        List<FearSourceDefinition> fearedBlocks = ((List<Config>) config.get("feared_blocks")).stream()
                .map(FearSourceDefinition::fromConfig).collect(Collectors.toList());
        List<FearSourceDefinition> fearedItems = ((List<Config>) config.get("feared_items")).stream()
                .map(FearSourceDefinition::fromConfig).collect(Collectors.toList());
        List<FearedEntityDefinition> fearedEntities = config.getOptional("feared_entities")
                .map(o -> (List<Config>) o)
                .map(list -> list.stream().map(FearedEntityDefinition::fromConfig).collect(Collectors.toList()))
                .orElse(List.of());
        List<FearSourceDefinition> fearedLights = ((List<Config>) config.getOptional("feared_lights").orElse(List.of())).stream()
                .map(FearSourceDefinition::fromConfig).collect(Collectors.toList());
        return new FearGroup(groupId, fleeSpeed, searchRadius, fleeDistance, panicAmplitude, panicFrequency, mobs, blacklist, fearedBlocks, fearedItems, fearedEntities, fearedLights);
    }

    public int getMatchScore(Mob mob) {
        ResourceLocation mobId = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
        if (mobId == null) return -1;
        int bestScore = -1;
        for (MobDefinition def : mobs) {
            int score = def.getMatchScore(mob, mobId);
            if (score > bestScore) {
                bestScore = score;
            }
        }
        return bestScore;
    }
    
    @Nullable
    public FearSourceDefinition findFearedBlock(BlockState blockState, @Nullable BlockEntity blockEntity) {
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(blockState.getBlock());
        if (blockId == null) return null;
        for (FearSourceDefinition def : fearedBlocks) {
            if (def.matches(blockId, blockState, blockEntity, null)) { return def; }
        }
        return null;
    }

    @Nullable
    public FearSourceDefinition findFearedItem(ItemStack stack) {
        if (stack.isEmpty()) return null;
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) return null;
        for (FearSourceDefinition def : fearedItems) {
            if (def.matches(itemId, null, null, stack)) { return def; }
        }
        return null;
    }

    public boolean hasFearedEntities() {
        if (!fearedEntities.isEmpty()) {
            return true;
        }
        for (FearSourceDefinition def : fearedBlocks) {
            if (def.canMatchEntity()) { return true; }
        }
        return false;
    }

    public boolean shouldOverrideHostility(BlockState blockState, @Nullable BlockEntity blockEntity) {
        FearSourceDefinition def = findFearedBlock(blockState, blockEntity);
        return def != null && def.fearOverride();
    }

    public boolean shouldOverrideHostility(ItemStack stack) {
        FearSourceDefinition def = findFearedItem(stack);
        return def != null && def.fearOverride();
    }

    public boolean isFearedEntity(Entity entity) {
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityId == null) return false;
        for (FearedEntityDefinition def : fearedEntities) {
            if (def.matches(entityId, entity)) { return true; }
        }
        for (FearSourceDefinition def : fearedBlocks) {
            if (def.matchesEntity(entityId, entity)) { return true; }
        }
        return false;
    }

    public boolean shouldOverrideHostility(Entity entity) {
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityId == null) return false;
        for (FearedEntityDefinition def : fearedEntities) {
            if (def.matches(entityId, entity)) {
                return def.overrideHostility();
            }
        }
        return false;
    }

    @Override
    public IFearProfile.VisibilityMode getEntityVisibilityMode(Entity entity) {
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityId == null) {
            return IFearProfile.VisibilityMode.LOOK_BASED;
        }
        for (FearedEntityDefinition def : fearedEntities) {
            if (def.matches(entityId, entity)) {
                return def.visibilityMode();
            }
        }
        return IFearProfile.VisibilityMode.LOOK_BASED;
    }

    @Override
    public boolean isMutualVision(Entity entity) {
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityId == null) return false;
        for (FearedEntityDefinition def : fearedEntities) {
            if (def.matches(entityId, entity)) {
                return def.source().mutualVision();
            }
        }
        for (FearSourceDefinition def : fearedBlocks) {
            if (def.matchesEntity(entityId, entity)) {
                return def.mutualVision();
            }
        }
        return false;
    }

    @Override
    public boolean isMutualVision(ItemStack stack) {
        FearSourceDefinition def = findFearedItem(stack);
        return def != null && def.mutualVision();
    }

    @Override
    public boolean isMutualVision(BlockState state, @Nullable BlockEntity be) {
        FearSourceDefinition def = findFearedBlock(state, be);
        return def != null && def.mutualVision();
    }

    @Override
    public int getAllowedSearchRadiusFor(Entity entity) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (id == null) return searchRadius();
        
        for (FearedEntityDefinition def : fearedEntities()) {
            if (def.matches(id, entity)) {
                return def.source().searchRadius() != null ? def.source().searchRadius() : searchRadius();
            }
        }
        return searchRadius();
    }

    @Override
    public int getAllowedSearchRadiusFor(BlockState state) {
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (id == null) return searchRadius();

        for (FearSourceDefinition def : fearedBlocks()) {
            if (def.matches(id, state, null, null)) {
                return def.searchRadius() != null ? def.searchRadius() : searchRadius();
            }
        }
         return searchRadius();
    }

    @Override
    public int getAllowedSearchRadiusFor(ItemStack stack) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null) return searchRadius();

        for (FearSourceDefinition def : fearedItems()) {
            if (def.matches(id, null, null, stack)) {
                return def.searchRadius() != null ? def.searchRadius() : searchRadius();
            }
        }
        return searchRadius();
    }

    @Override
    public boolean isPositionSafeFromLight(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        return !FearGroupManager.isLightFearEnabledForGroup(this) || 
               FearGroupManager.getLightFearForGroup(this).isSafe(level, pos);
    }

    @Override
    public boolean hasLightFear() {
        return FearGroupManager.isLightFearEnabledForGroup(this);
    }

    @Override
    public boolean isTemptedByLight(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        if (!FearGroupManager.isLightFearEnabledForGroup(this)) return false;
        
        int blockLight = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos);
        int skyLight = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos) - level.getSkyDarken();
        if (skyLight < 0) skyLight = 0;
        
        for (FearSourceDefinition def : fearedLights) {
            if (def.matchesLight(blockLight, skyLight) && def.temptation()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean shouldOverrideHostility(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        if (!FearGroupManager.isLightFearEnabledForGroup(this)) return false;
        
        int blockLight = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos);
        int skyLight = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos) - level.getSkyDarken();
        if (skyLight < 0) skyLight = 0;
        
        for (FearSourceDefinition def : fearedLights) {
            if (def.matchesLight(blockLight, skyLight) && def.fearOverride()) {
                return true;
            }
        }
        return false;
    }

    public boolean isBlacklisted(Mob mob) {
        ResourceLocation mobId = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
        if (mobId == null) return false;
        for (MobDefinition def : blacklist) {
            if (def.getMatchScore(mob, mobId) >= 0) {
                return true;
            }
        }
        return false;
    }

    public record MobDefinition(ResourceLocation id, @Nullable String customName, @Nullable CompoundTag nbt, List<NbtRule> nbtRules, @Nullable JavaPredicates.Rule javaRule) {
        public MobDefinition(ResourceLocation id, String customName, CompoundTag nbt, List<NbtRule> rules) {
            this(id, customName, nbt, rules, null);
        }
        public MobDefinition(ResourceLocation id, @Nullable String customName, @Nullable CompoundTag nbt) {
            this(id, customName, nbt, java.util.Collections.emptyList());
        }

        public static MobDefinition fromConfig(Config config) {
            ResourceLocation id = ResourceLocation.tryParse((String)config.get("id"));
            if (id == null) throw new IllegalArgumentException("Invalid ResourceLocation: " + config.get("id"));
            String customName = config.getOptional("custom_name").map(String::valueOf).orElse(null);
            CompoundTag nbt = config.getOptional("nbt").map(nbtStr -> {
                try {
                    return TagParser.parseTag((String) nbtStr);
                } catch (Exception e) { throw new IllegalArgumentException("Invalid NBT: " + e.getMessage()); }
            }).orElse(null);
            List<NbtRule> rules = config.getOptional("nbt_rules")
                    .map(o -> (List<Config>) o)
                    .map(list -> list.stream().map(NbtRule::fromConfig).collect(Collectors.toList()))
                    .orElse(List.of());
            return new MobDefinition(id, customName, nbt, rules, JavaPredicates.resolve(config));
        }

        public int getMatchScore(Mob mob, ResourceLocation mobId) {
            if (!this.id.equals(mobId)) return -1;
            
            if (customName != null && (!mob.hasCustomName() || !mob.getName().getString().equals(customName))) return -1;
            if (javaRule != null && !javaRule.entity().test(mob)) return -1;
            if (nbt != null || !nbtRules.isEmpty()) {
                CompoundTag mobTag = mob.saveWithoutId(new CompoundTag());
                if (mob instanceof TamableAnimal tamable && tamable.isTame() && tamable.getOwnerUUID() != null) {
                    var uuid = tamable.getOwnerUUID();
                    if (!mobTag.contains("Owner")) mobTag.putUUID("Owner", uuid);
                    if (!mobTag.contains("OwnerUUID")) mobTag.putUUID("OwnerUUID", uuid);
                    if (!mobTag.contains("OwnerId")) mobTag.putUUID("OwnerId", uuid);
                }
                if (nbt != null && !NbtUtils.compareNbt(nbt, mobTag, true)) return -1;
                for (NbtRule rule : nbtRules) if (!rule.matches(mobTag)) return -1;
            }
            int score = 0;
            if (this.customName != null) score += 2;
            if (this.nbt != null) score += 1;
            if (!this.nbtRules.isEmpty()) score += this.nbtRules.size();
            if (javaRule != null) score += 1;
            return score;
        }
    }

    public enum LightMode { ABOVE, BELOW }
    public enum LightLayer { BLOCK, SKY, ANY }

    public record FearSourceDefinition(ResourceLocation id, boolean isTag, @Nullable String customName, @Nullable Config states, @Nullable CompoundTag nbt, boolean fearOverride, boolean passiveTemptation, boolean activeTemptation, boolean mutualVision, @Nullable Integer searchRadius, @Nullable Double panicAmplitude, @Nullable Double panicFrequency, @Nullable LightMode lightMode, int lightThreshold, LightLayer lightLayer, @Nullable JavaPredicates.Rule javaRule) {
        public FearSourceDefinition(ResourceLocation id, boolean isTag, String customName, Config states, CompoundTag nbt,
                boolean fearOverride, boolean passiveTemptation, boolean activeTemptation, boolean mutualVision,
                Integer searchRadius, Double panicAmplitude, Double panicFrequency, LightMode lightMode, int lightThreshold, LightLayer lightLayer) {
            this(id, isTag, customName, states, nbt, fearOverride, passiveTemptation, activeTemptation, mutualVision,
                searchRadius, panicAmplitude, panicFrequency, lightMode, lightThreshold, lightLayer, null);
        }
        public static FearSourceDefinition fromConfig(Config config) {
            String idStr = config.getOptional("id").map(String::valueOf).orElse("");
            String type = config.getOptional("type").map(String::valueOf).orElse("");
            

            LightMode lightMode = null;
            int lightThreshold = 0;
            LightLayer lightLayer = LightLayer.BLOCK;
            
            if ("light".equals(type) || (idStr.isEmpty() && config.getOptional("threshold").isPresent())) {
                 String modeStr = config.getOptional("mode").map(String::valueOf).orElse("ABOVE");
                 try { lightMode = LightMode.valueOf(modeStr.toUpperCase(Locale.ROOT)); } catch (Exception e) { lightMode = LightMode.ABOVE; }
                 
                 lightThreshold = config.getOptional("threshold").map(o -> ((Number)o).intValue()).orElse(0);
                 
                 String layerStr = config.getOptional("layer").map(String::valueOf).orElse("BLOCK");
                 try { lightLayer = LightLayer.valueOf(layerStr.toUpperCase(Locale.ROOT)); } catch (Exception e) { lightLayer = LightLayer.BLOCK; }
                 
                 idStr = "firefearmod:light"; 
            }

            String raw = idStr;
            boolean isTag = false;
            if (raw.startsWith("#")) {
                isTag = true;
                raw = raw.substring(1);
            }
            ResourceLocation id = ResourceLocation.tryParse(raw);
            if (id == null) id = new ResourceLocation("minecraft", "air"); 

            String customName = config.getOptional("custom_name").map(String::valueOf).orElse(null);
            Config states = config.getOptional("states").map(o -> (Config) o).orElse(null);
            CompoundTag nbt = config.getOptional("nbt").map(nbtStr -> {
                try {
                    return TagParser.parseTag((String) nbtStr);
                } catch (Exception e) { throw new IllegalArgumentException("Invalid NBT: " + e.getMessage()); }
            }).orElse(null);
            boolean fearOverride = config.getOptional("fear_override").map(o -> (Boolean) o).orElse(false);
            boolean passiveTemptation = config.getOptional("temptation").map(o -> (Boolean) o).orElse(false);
            boolean activeTemptation = config.getOptional("is_tempted_by").map(o -> (Boolean) o).orElse(false);
            boolean mutualVision = config.getOptional("mutual_vision").map(o -> (Boolean) o).orElse(false);
            Integer searchRadius = config.getOptional("search_radius").map(o -> ((Number)o).intValue()).orElse(null);
            Double panicAmplitude = config.getOptional("panic_amplitude").map(o -> ((Number)o).doubleValue()).orElse(null);
            Double panicFrequency = config.getOptional("panic_frequency").map(o -> ((Number)o).doubleValue()).orElse(null);
            return new FearSourceDefinition(id, isTag, customName, states, nbt, fearOverride, passiveTemptation, activeTemptation, mutualVision, searchRadius, panicAmplitude, panicFrequency, lightMode, lightThreshold, lightLayer, JavaPredicates.resolve(config));
        }
        
        public boolean temptation() {
            return passiveTemptation || activeTemptation;
        }

        public boolean suppressAggression() {
             return passiveTemptation;
        }
        
        public boolean matchesLight(int blockLight, int skyLight) {
            if (lightMode == null) return false;
            
            int effectiveLight;
            if (lightLayer == LightLayer.BLOCK) effectiveLight = blockLight;
            else if (lightLayer == LightLayer.SKY) effectiveLight = skyLight;
            else effectiveLight = Math.max(blockLight, skyLight);
            
            if (lightMode == LightMode.ABOVE) return effectiveLight > lightThreshold;
            else return effectiveLight < lightThreshold;
        }
        
        public boolean matches(ResourceLocation targetId, @Nullable BlockState blockState, @Nullable BlockEntity blockEntity, @Nullable ItemStack itemStack) {
            if (blockState != null) {
                if (this.isTag) {
                    TagKey<Block> tagKey = TagKey.create(Registries.BLOCK, this.id);
                    if (!blockState.is(tagKey)) return false;
                } else {
                    if (!this.id.equals(targetId)) return false;
                }
                if (states != null) {
                    for (Config.Entry entry : states.entrySet()) {
                        String key = entry.getKey();
                        if (key == null) { continue; }
                        Property<?> property = blockState.getBlock().getStateDefinition().getProperty(key);
                        if (property == null) return false;
                        Optional<?> value = property.getValue(entry.getValue().toString());
                        if (value.isEmpty() || !blockState.getValue(property).equals(value.get())) { return false; }
                    }
                }
                if (javaRule != null && !javaRule.block().test(blockState, blockEntity)) return false;
                if (nbt != null) {
                    if (blockEntity == null) return false;
                    CompoundTag blockNbt = blockEntity.saveWithoutMetadata();
                    if (!NbtUtils.compareNbt(nbt, blockNbt, true)) { return false; }
                }
                return true;
            }
            if (itemStack != null) {
                if (this.isTag) {
                    TagKey<Item> tagKey = TagKey.create(Registries.ITEM, this.id);
                    if (!itemStack.is(tagKey)) return false;
                } else {
                    if (!this.id.equals(targetId)) return false;
                }
                if (this.customName != null && (!itemStack.hasCustomHoverName() || !itemStack.getHoverName().getString().equals(this.customName))) return false;
                if (javaRule != null && !javaRule.item().test(itemStack)) return false;
                if (this.nbt != null) {
                    CompoundTag itemNbt = itemStack.getTag();
                    if (itemNbt == null || !NbtUtils.compareNbt(this.nbt, itemNbt, true)) return false;
                }
                return true;
            }
            return false;
        }

        public boolean matchesEntity(ResourceLocation targetId, Entity entity) {
            if (!canMatchEntity()) {
                return false;
            }
            if (this.isTag) {
                TagKey<EntityType<?>> tagKey = TagKey.create(Registries.ENTITY_TYPE, this.id);
                if (!entity.getType().is(tagKey)) return false;
            } else {
                if (!this.id.equals(targetId)) return false;
            }
            if (this.customName != null) {
                if (entity instanceof Player player) {
                    String playerName = player.getScoreboardName();
                    String displayName = player.getName().getString();
                    if (!this.customName.equals(playerName) && !this.customName.equals(displayName)) {
                        return false;
                    }
                } else {
                    if (!entity.hasCustomName() || !entity.getCustomName().getString().equals(this.customName)) return false;
                }
            }
            if (javaRule != null && !javaRule.entity().test(entity)) return false;
            if (this.nbt != null) {
                CompoundTag entityNbt = new CompoundTag();
                entity.saveWithoutId(entityNbt);
                
                if (entity instanceof TamableAnimal tamable && tamable.isTame() && tamable.getOwnerUUID() != null) {
                    java.util.UUID uuid = tamable.getOwnerUUID();
                    if (!entityNbt.contains("Owner")) entityNbt.putUUID("Owner", uuid);
                    if (!entityNbt.contains("OwnerUUID")) entityNbt.putUUID("OwnerUUID", uuid);
                    if (!entityNbt.contains("OwnerId")) entityNbt.putUUID("OwnerId", uuid);
                }
                
                if (!NbtUtils.compareNbt(this.nbt, entityNbt, true)) return false;
            }
            return true;
        }

        public boolean canMatchEntity() {
            if (this.isTag) {
                return true;
            }
            return ForgeRegistries.ENTITY_TYPES.containsKey(this.id);
        }
    }

    public record FearedEntityDefinition(FearSourceDefinition source, boolean overrideHostility, IFearProfile.VisibilityMode visibilityMode) {
        public static FearedEntityDefinition fromConfig(Config config) {
            FearSourceDefinition src = FearSourceDefinition.fromConfig(config);
            boolean override = config.getOptional("fear_override").map(o -> (Boolean) o).orElse(false);
            String modeStr = config.getOptional("visibility_mode").map(String::valueOf).orElse("LOOK_BASED");
            IFearProfile.VisibilityMode mode;
            try {
                mode = IFearProfile.VisibilityMode.valueOf(modeStr.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                mode = IFearProfile.VisibilityMode.LOOK_BASED;
            }
            return new FearedEntityDefinition(src, override, mode);
        }

        public boolean matches(ResourceLocation entityId, Entity entity) {
            return source.matchesEntity(entityId, entity);
        }
    }
}