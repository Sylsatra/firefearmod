package com.example.firefearmod.trauma;

import com.example.firefearmod.manager.FearGroup;
import com.example.firefearmod.manager.IFearProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;

public class TraumaProfile implements IFearProfile {
    private static final double DEFAULT_FLEE_SPEED = 1.2;
    private static final int DEFAULT_SEARCH_RADIUS = 8;

    private final Mob mob;

    public TraumaProfile(Mob mob) {
        this.mob = mob;
    }
    
    private List<TraumaGroup> getGroups() {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        if (data == null) return java.util.Collections.emptyList();
        
        return TraumaGroupManager.getOrRefreshGroups(mob, data);
    }

    @Override
    public double fleeSpeed() {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            Double v = resolveFleeSpeed(group, stageIndex);
            if (v != null) return v;
        }
        return DEFAULT_FLEE_SPEED;
    }

    @Override
    public int searchRadius() {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            Integer v = resolveSearchRadius(group, stageIndex);
            if (v != null) return v;
        }
        return DEFAULT_SEARCH_RADIUS;
    }

    @Override
    public int fleeDistance() {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            
            Integer v = resolveFleeDistance(group, stageIndex);
            if (v != null) return v;
        }
        return searchRadius();
    }

    @Override
    public double getPanicAmplitude() {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            Double v = resolvePanicAmplitude(group, stageIndex);
            if (v != null) return v;
        }
        return DEFAULT_PANIC_AMPLITUDE;
    }

    @Override
    public double getPanicFrequency() {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            Double v = resolvePanicFrequency(group, stageIndex);
            if (v != null) return v;
        }
        return DEFAULT_PANIC_FREQUENCY;
    }

    @Nullable
    private Integer resolveFleeDistance(TraumaGroup group, int stageIndex) {
        for (int i = stageIndex; i >= 0; i--) {
            Integer v = group.stages().get(i).fleeDistance();
            if (v != null) return v;
        }
        return null;
    }

    @Nullable
    @Override
    public FearGroup.FearSourceDefinition findFearedBlock(BlockState blockState, @Nullable BlockEntity blockEntity) {
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(blockState.getBlock());
        if (blockId == null) {
            return null;
        }
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) {
                continue;
            }
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) {
                continue;
            }
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                    if (def.matches(blockId, blockState, blockEntity, null)) {
                        return def;
                    }
                }
            }
        }
        return null;
    }

    @Nullable
    @Override
    public FearGroup.FearSourceDefinition findFearedItem(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) {
            return null;
        }
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) {
                continue;
            }
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) {
                continue;
            }
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearSourceDefinition def : stage.fearedItems()) {
                    if (def.matches(itemId, null, null, stack)) {
                        return def;
                    }
                }
            }
        }
        return null;
    }

    @Override
    public boolean hasFearedEntities() {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) {
                continue;
            }
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) {
                continue;
            }
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                if (!stage.fearedEntities().isEmpty()) {
                    return true;
                }
                for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                    if (def.canMatchEntity()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public com.example.firefearmod.manager.IFearProfile.VisibilityMode getEntityVisibilityMode(Entity entity) {
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityId == null) {
            return com.example.firefearmod.manager.IFearProfile.VisibilityMode.LOOK_BASED;
        }
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) {
                continue;
            }
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) {
                continue;
            }
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearedEntityDefinition def : stage.fearedEntities()) {
                    if (def.matches(entityId, entity)) {
                        return def.visibilityMode();
                    }
                }
            }
        }
        return com.example.firefearmod.manager.IFearProfile.VisibilityMode.LOOK_BASED;
    }

    @Override
    public boolean isMutualVision(Entity entity) {
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityId == null) return false;
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearedEntityDefinition def : stage.fearedEntities()) {
                    if (def.matches(entityId, entity)) return def.source().mutualVision();
                }
                for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                    if (def.matchesEntity(entityId, entity)) return def.mutualVision();
                }
            }
        }
        return false;
    }

    @Override
    public boolean isMutualVision(ItemStack stack) {
        FearGroup.FearSourceDefinition def = findFearedItem(stack);
        return def != null && def.mutualVision();
    }

    @Override
    public boolean isMutualVision(BlockState state, @Nullable BlockEntity be) {
        FearGroup.FearSourceDefinition def = findFearedBlock(state, be);
        return def != null && def.mutualVision();
    }

    @Override
    public boolean isFearedEntity(Entity entity) {
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityId == null) {
            return false;
        }
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) {
                continue;
            }
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) {
                continue;
            }
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearedEntityDefinition def : stage.fearedEntities()) {
                    if (def.matches(entityId, entity)) {
                        return true;
                    }
                }
                for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                    if (def.matchesEntity(entityId, entity)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean shouldOverrideHostility(BlockState blockState, @Nullable BlockEntity blockEntity) {
        FearGroup.FearSourceDefinition def = findFearedBlock(blockState, blockEntity);
        return def != null && def.fearOverride();
    }

    @Override
    public boolean isPositionSafeFromLight(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        int blockLight = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos);
        int skyLight = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos) - level.getSkyDarken();
        if (skyLight < 0) skyLight = 0;
        
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearSourceDefinition def : stage.fearedLights()) {
                    if (def.matchesLight(blockLight, skyLight)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    @Override
    public boolean shouldOverrideHostility(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        int blockLight = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos);
        int skyLight = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos) - level.getSkyDarken();
        if (skyLight < 0) skyLight = 0;

        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearSourceDefinition def : stage.fearedLights()) {
                    if (def.matchesLight(blockLight, skyLight) && def.fearOverride()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean isTemptedByLight(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        int blockLight = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos);
        int skyLight = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos) - level.getSkyDarken();
        if (skyLight < 0) skyLight = 0;

        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearSourceDefinition def : stage.fearedLights()) {
                    if (def.matchesLight(blockLight, skyLight) && def.temptation()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean isTemptedBy(BlockState blockState, BlockEntity blockEntity) {
        if (com.example.firefearmod.integration.LureIntegration.isLuredByBlock(mob, blockState, blockEntity)) {
           return true;
        }
        FearGroup.FearSourceDefinition def = findFearedBlock(blockState, blockEntity);
        return def != null && def.temptation();
    }

    @Override
    public boolean shouldOverrideHostility(ItemStack stack) {
        if (stack.isEmpty()) return false;
        
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        com.example.firefearmod.util.PerformanceCache cache = (data != null) ? data.getCache() : null;
        String key = null;
        
        if (cache != null) {
            key = stack.getDescriptionId() + (stack.hasTag() ? stack.getTag().toString() : "") + "_override";
            Boolean cached = cache.getFeared(key);
            if (cached != null) return cached;
        }

        FearGroup.FearSourceDefinition def = findFearedItem(stack);
        boolean result = def != null && def.fearOverride();
        
        if (cache != null && key != null) {
            cache.putFeared(key, result);
        }
        return result;
    }

    @Override
    public boolean isTemptedBy(ItemStack stack) {
        if (stack.isEmpty()) return false;

        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        com.example.firefearmod.util.PerformanceCache cache = (data != null) ? data.getCache() : null;
        String key = null;

        if (cache != null) {
            key = stack.getDescriptionId() + (stack.hasTag() ? stack.getTag().toString() : "") + "_tempt";
            Boolean cached = cache.getTempted(key);
            if (cached != null) return cached;
        }

        if (com.example.firefearmod.integration.LureIntegration.isLuredByItem(mob, stack)) {
            if (cache != null && key != null) cache.putTempted(key, true);
            return true;
        }
        if (mob instanceof net.minecraft.world.entity.animal.Animal animal && animal.isFood(stack)) {
            if (cache != null && key != null) cache.putTempted(key, true);
            return true;
        }
        FearGroup.FearSourceDefinition def = findFearedItem(stack);
        boolean result = def != null && def.temptation();
        
        if (cache != null && key != null) {
            cache.putTempted(key, result);
        }
        return result;
    }

    @Override
    public boolean shouldSuppressAggression(ItemStack stack) {
        FearGroup.FearSourceDefinition def = findFearedItem(stack);
        return def != null && def.suppressAggression();
    }

    @Override
    public boolean shouldOverrideHostility(Entity entity) {
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityId == null) {
            return false;
        }
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) {
                continue;
            }
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) {
                continue;
            }
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearedEntityDefinition def : stage.fearedEntities()) {
                    if (def.matches(entityId, entity)) {
                        return def.overrideHostility();
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean isTemptedBy(Entity entity) {
        if (entity instanceof net.minecraft.world.entity.LivingEntity living && 
            com.example.firefearmod.integration.LureIntegration.isLured(mob, living)) {
            return true;
        }
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityId == null) {
            return false;
        }
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) {
                continue;
            }
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) {
                continue;
            }
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearedEntityDefinition def : stage.fearedEntities()) {
                    if (def.matches(entityId, entity)) {
                        if (def.source().temptation()) return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean shouldSuppressAggression(Entity entity) {
        if (entity instanceof net.minecraft.world.entity.LivingEntity living && 
            com.example.firefearmod.integration.LureIntegration.isLured(mob, living)) {
            return true;
        }
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityId == null) return false;
        
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearedEntityDefinition def : stage.fearedEntities()) {
                    if (def.matches(entityId, entity)) {
                        if (def.source().suppressAggression()) return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean areConditionsMet(TraumaGroup group) {
        if (group.conditions() == null || group.conditions().isEmpty()) {
            return true;
        }
        for (TraumaGroup.TraumaCondition condition : group.conditions()) {
            switch (condition.type()) {
                case HEALTH_PERCENT -> {
                    float healthPct = mob.getHealth() / mob.getMaxHealth();
                    if (condition.min() != null && healthPct < condition.min()) return false;
                    if (condition.max() != null && healthPct > condition.max()) return false;
                }
                case IS_DAY -> {
                    boolean isDay = mob.level().isDay();
                    if (condition.boolValue() != null && isDay != condition.boolValue()) return false;
                }
                case IS_RAINING -> {
                    boolean isRaining = mob.level().isRaining();
                    if (condition.boolValue() != null && isRaining != condition.boolValue()) return false;
                }
                case Y_LEVEL -> {
                    double y = mob.getY();
                    if (condition.min() != null && y < condition.min()) return false;
                    if (condition.max() != null && y > condition.max()) return false;
                }
            }
        }
        return true;
    }

    private static int getActiveStageIndex(TraumaGroup group, @Nullable ITraumaData data) {
        List<TraumaGroup.TraumaStage> stages = group.stages();
        if (stages.isEmpty()) {
            return -1;
        }
        int stage = 0;
        if (data != null) {
            stage = data.getStage(group.id());
        }
        if (stage < 0) {
            stage = 0;
        }
        int maxIndex = stages.size() - 1;
        if (stage > maxIndex) {
            stage = maxIndex;
        }
        return stage;
    }

    @Nullable
    private static Double resolveFleeSpeed(TraumaGroup group, int stageIndex) {
        List<TraumaGroup.TraumaStage> stages = group.stages();
        for (int i = stageIndex; i >= 0; i--) {
            Double v = stages.get(i).fleeSpeed();
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    @Nullable
    private static Integer resolveSearchRadius(TraumaGroup group, int stageIndex) {
        List<TraumaGroup.TraumaStage> stages = group.stages();
        for (int i = stageIndex; i >= 0; i--) {
            Integer v = stages.get(i).searchRadius();
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    @Nullable
    private static Double resolvePanicAmplitude(TraumaGroup group, int stageIndex) {
        List<TraumaGroup.TraumaStage> stages = group.stages();
        for (int i = stageIndex; i >= 0; i--) {
            Double v = stages.get(i).panicAmplitude();
            if (v != null) return v;
        }
        return null;
    }

    @Nullable
    private static Double resolvePanicFrequency(TraumaGroup group, int stageIndex) {
        List<TraumaGroup.TraumaStage> stages = group.stages();
        for (int i = stageIndex; i >= 0; i--) {
            Double v = stages.get(i).panicFrequency();
            if (v != null) return v;
        }
        return null;
    }

    @Override
    public double getFleeSpeedFor(Entity entity) {
         ITraumaData data = TraumaCapability.get(mob).orElse(null);
         ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
         
         for (TraumaGroup group : getGroups()) {
             if (!areConditionsMet(group)) continue;
             int stageIndex = getActiveStageIndex(group, data);
             if (stageIndex < 0) continue;
             
             if (entityId != null) {
                 for (int i = 0; i <= stageIndex; i++) {
                     TraumaGroup.TraumaStage stage = group.stages().get(i);
                     for (FearGroup.FearedEntityDefinition def : stage.fearedEntities()) {
                         if (def.matches(entityId, entity)) {
                             Double speed = resolveFleeSpeed(group, i);
                             if (speed != null) return speed;
                         }
                     }
                     for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                         if (def.matchesEntity(entityId, entity)) {
                             Double speed = resolveFleeSpeed(group, i);
                             if (speed != null) return speed;
                         }
                     }
                 }
             }
         }
         return fleeSpeed();
    }

    @Override
    public double getFleeSpeedFor(BlockState state) {
         ITraumaData data = TraumaCapability.get(mob).orElse(null);
         ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(state.getBlock());
         if (blockId == null) return fleeSpeed();
 
         for (TraumaGroup group : getGroups()) {
             if (!areConditionsMet(group)) continue;
             int stageIndex = getActiveStageIndex(group, data);
             if (stageIndex < 0) continue;
 
             for (int i = 0; i <= stageIndex; i++) {
                 TraumaGroup.TraumaStage stage = group.stages().get(i);
                 for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                      if (def.matches(blockId, state, null, null)) {
                          Double speed = resolveFleeSpeed(group, i);
                          if (speed != null) return speed;
                      }
                 }
             }
         }
         return fleeSpeed();
    }

    @Override
    public double getFleeSpeedFor(ItemStack stack) {
          ITraumaData data = TraumaCapability.get(mob).orElse(null);
          if (stack.isEmpty()) return fleeSpeed();
          ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
          if (itemId == null) return fleeSpeed();
 
         for (TraumaGroup group : getGroups()) {
             if (!areConditionsMet(group)) continue;
             int stageIndex = getActiveStageIndex(group, data);
             if (stageIndex < 0) continue;
 
             for (int i = 0; i <= stageIndex; i++) {
                 TraumaGroup.TraumaStage stage = group.stages().get(i);
                 for (FearGroup.FearSourceDefinition def : stage.fearedItems()) {
                      if (def.matches(itemId, null, null, stack)) {
                          Double speed = resolveFleeSpeed(group, i);
                          if (speed != null) return speed;
                      }
                 }
             }
         }
        return fleeSpeed();
    }

    @Override
    public int getFleeDistanceFor(Entity entity) {
         ITraumaData data = TraumaCapability.get(mob).orElse(null);
         ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
         
         for (TraumaGroup group : getGroups()) {
             if (!areConditionsMet(group)) continue;
             int stageIndex = getActiveStageIndex(group, data);
             if (stageIndex < 0) continue;
             
             if (entityId != null) {
                 for (int i = 0; i <= stageIndex; i++) {
                     TraumaGroup.TraumaStage stage = group.stages().get(i);
                     for (FearGroup.FearedEntityDefinition def : stage.fearedEntities()) {
                         if (def.matches(entityId, entity)) {
                             Integer distance = resolveFleeDistance(group, i);
                             if (distance != null) return distance;
                         }
                     }
                     for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                         if (def.matchesEntity(entityId, entity)) {
                             Integer distance = resolveFleeDistance(group, i);
                             if (distance != null) return distance;
                         }
                     }
                 }
             }
         }
         return fleeDistance();
    }

    @Override
    public int getFleeDistanceFor(BlockState state) {
         ITraumaData data = TraumaCapability.get(mob).orElse(null);
         ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(state.getBlock());
         if (blockId == null) return fleeDistance();
 
         for (TraumaGroup group : getGroups()) {
             if (!areConditionsMet(group)) continue;
             int stageIndex = getActiveStageIndex(group, data);
             if (stageIndex < 0) continue;
 
             for (int i = 0; i <= stageIndex; i++) {
                 TraumaGroup.TraumaStage stage = group.stages().get(i);
                 for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                      if (def.matches(blockId, state, null, null)) {
                          Integer distance = resolveFleeDistance(group, i);
                          if (distance != null) return distance;
                      }
                 }
             }
         }
         return fleeDistance();
    }

    @Override
    public int getFleeDistanceFor(ItemStack stack) {
          ITraumaData data = TraumaCapability.get(mob).orElse(null);
          if (stack.isEmpty()) return fleeDistance();
          ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
          if (itemId == null) return fleeDistance();
 
         for (TraumaGroup group : getGroups()) {
             if (!areConditionsMet(group)) continue;
             int stageIndex = getActiveStageIndex(group, data);
             if (stageIndex < 0) continue;
 
             for (int i = 0; i <= stageIndex; i++) {
                 TraumaGroup.TraumaStage stage = group.stages().get(i);
                 for (FearGroup.FearSourceDefinition def : stage.fearedItems()) {
                      if (def.matches(itemId, null, null, stack)) {
                          Integer distance = resolveFleeDistance(group, i);
                          if (distance != null) return distance;
                      }
                 }
             }
         }
        return fleeDistance();
    }

    @Override
    public int getAllowedSearchRadiusFor(Entity entity) {
         ITraumaData data = TraumaCapability.get(mob).orElse(null);
         ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
         
         for (TraumaGroup group : getGroups()) {
             if (!areConditionsMet(group)) continue;
             int stageIndex = getActiveStageIndex(group, data);
             if (stageIndex < 0) continue;
             
             if (entityId != null) {
                 for (int i = 0; i <= stageIndex; i++) {
                     TraumaGroup.TraumaStage stage = group.stages().get(i);
                     for (FearGroup.FearedEntityDefinition def : stage.fearedEntities()) {
                         if (def.matches(entityId, entity)) {
                             Integer custom = def.source().searchRadius();
                             if (custom != null) return custom;
                             Integer fallback = resolveSearchRadius(group, i);
                             if (fallback != null) return fallback;
                         }
                     }
                     for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                         if (def.matchesEntity(entityId, entity)) {
                             Integer custom = def.searchRadius();
                             if (custom != null) return custom;
                             Integer fallback = resolveSearchRadius(group, i);
                             if (fallback != null) return fallback;
                         }
                     }
                 }
             }
         }
         return searchRadius();
    }

    @Override
    public int getAllowedSearchRadiusFor(BlockState state) {
         ITraumaData data = TraumaCapability.get(mob).orElse(null);
         ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(state.getBlock());
         if (blockId == null) return searchRadius();
 
         for (TraumaGroup group : getGroups()) {
             if (!areConditionsMet(group)) continue;
             int stageIndex = getActiveStageIndex(group, data);
             if (stageIndex < 0) continue;
 
             for (int i = 0; i <= stageIndex; i++) {
                 TraumaGroup.TraumaStage stage = group.stages().get(i);
                 for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                      if (def.matches(blockId, state, null, null)) {
                          Integer custom = def.searchRadius();
                          if (custom != null) return custom;
                          Integer fallback = resolveSearchRadius(group, i);
                          if (fallback != null) return fallback;
                      }
                 }
             }
         }
         return searchRadius();
    }

    @Override
    public int getAllowedSearchRadiusFor(ItemStack stack) {
          ITraumaData data = TraumaCapability.get(mob).orElse(null);
          if (stack.isEmpty()) return searchRadius();
          ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
          if (itemId == null) return searchRadius();
  
         for (TraumaGroup group : getGroups()) {
             if (!areConditionsMet(group)) continue;
             int stageIndex = getActiveStageIndex(group, data);
             if (stageIndex < 0) continue;
  
             for (int i = 0; i <= stageIndex; i++) {
                 TraumaGroup.TraumaStage stage = group.stages().get(i);
                 for (FearGroup.FearSourceDefinition def : stage.fearedItems()) {
                      if (def.matches(itemId, null, null, stack)) {
                          Integer custom = def.searchRadius();
                          if (custom != null) return custom;
                          Integer fallback = resolveSearchRadius(group, i);
                          if (fallback != null) return fallback;
                      }
                 }
             }
         }
         return searchRadius();
    }
    @Override
    public double getPanicAmplitudeFor(Entity entity) {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            if (entityId != null) {
                for (int i = 0; i <= stageIndex; i++) {
                    TraumaGroup.TraumaStage stage = group.stages().get(i);
                    for (FearGroup.FearedEntityDefinition def : stage.fearedEntities()) {
                        if (def.matches(entityId, entity)) {
                            Double val = def.source().panicAmplitude();
                            if (val != null) return val;
                            Double fallback = resolvePanicAmplitude(group, i);
                            if (fallback != null) return fallback;
                        }
                    }
                    for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                        if (def.matchesEntity(entityId, entity)) {
                            Double val = def.panicAmplitude();
                            if (val != null) return val;
                            Double fallback = resolvePanicAmplitude(group, i);
                            if (fallback != null) return fallback;
                        }
                    }
                }
            }
        }
        return getPanicAmplitude();
    }

    @Override
    public double getPanicAmplitudeFor(BlockState state) {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (blockId == null) return getPanicAmplitude();
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                    if (def.matches(blockId, state, null, null)) {
                        Double val = def.panicAmplitude();
                        if (val != null) return val;
                        Double fallback = resolvePanicAmplitude(group, i);
                        if (fallback != null) return fallback;
                    }
                }
            }
        }
        return getPanicAmplitude();
    }

    @Override
    public double getPanicAmplitudeFor(ItemStack stack) {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        if (stack.isEmpty()) return getPanicAmplitude();
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) return getPanicAmplitude();
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearSourceDefinition def : stage.fearedItems()) {
                    if (def.matches(itemId, null, null, stack)) {
                        Double val = def.panicAmplitude();
                        if (val != null) return val;
                        Double fallback = resolvePanicAmplitude(group, i);
                        if (fallback != null) return fallback;
                    }
                }
            }
        }
        return getPanicAmplitude();
    }

    @Override
    public double getPanicFrequencyFor(Entity entity) {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            if (entityId != null) {
                for (int i = 0; i <= stageIndex; i++) {
                    TraumaGroup.TraumaStage stage = group.stages().get(i);
                    for (FearGroup.FearedEntityDefinition def : stage.fearedEntities()) {
                        if (def.matches(entityId, entity)) {
                            Double val = def.source().panicFrequency();
                            if (val != null) return val;
                            Double fallback = resolvePanicFrequency(group, i);
                            if (fallback != null) return fallback;
                        }
                    }
                    for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                        if (def.matchesEntity(entityId, entity)) {
                            Double val = def.panicFrequency();
                            if (val != null) return val;
                            Double fallback = resolvePanicFrequency(group, i);
                            if (fallback != null) return fallback;
                        }
                    }
                }
            }
        }
        return getPanicFrequency();
    }

    @Override
    public double getPanicFrequencyFor(BlockState state) {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (blockId == null) return getPanicFrequency();
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearSourceDefinition def : stage.fearedBlocks()) {
                    if (def.matches(blockId, state, null, null)) {
                        Double val = def.panicFrequency();
                        if (val != null) return val;
                        Double fallback = resolvePanicFrequency(group, i);
                        if (fallback != null) return fallback;
                    }
                }
            }
        }
        return getPanicFrequency();
    }

    @Override
    public double getPanicFrequencyFor(ItemStack stack) {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        if (stack.isEmpty()) return getPanicFrequency();
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) return getPanicFrequency();
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            for (int i = 0; i <= stageIndex; i++) {
                TraumaGroup.TraumaStage stage = group.stages().get(i);
                for (FearGroup.FearSourceDefinition def : stage.fearedItems()) {
                    if (def.matches(itemId, null, null, stack)) {
                        Double val = def.panicFrequency();
                        if (val != null) return val;
                        Double fallback = resolvePanicFrequency(group, i);
                        if (fallback != null) return fallback;
                    }
                }
            }
        }
        return getPanicFrequency();
    }

    @Override
    public boolean hasLightFear() {
        ITraumaData data = TraumaCapability.get(mob).orElse(null);
        for (TraumaGroup group : getGroups()) {
            if (!areConditionsMet(group)) continue;
            int stageIndex = getActiveStageIndex(group, data);
            if (stageIndex < 0) continue;
            for (int i = 0; i <= stageIndex; i++) {
                if (!group.stages().get(i).fearedLights().isEmpty()) return true;
            }
        }
        return false;
    }
}
