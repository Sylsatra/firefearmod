package com.example.firefearmod.ai;

import com.example.firefearmod.config.ConfigHolder;
import com.example.firefearmod.manager.FearGroup;
import com.example.firefearmod.manager.FearGroup.FearSourceDefinition;
import com.example.firefearmod.manager.IFearProfile;
import com.example.firefearmod.util.VisionHelper;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.pathfinder.Path;

import javax.annotation.Nullable;

import java.util.EnumSet;
import java.util.List;

public class FireFearGoal extends Goal {
    private final Mob mob;
    private final IFearProfile fearGroup;
    private Vec3 dangerPos;
    private int scanCooldown = 0;
    private Vec3 fleeTarget;
    private int repathCooldown = 0;
    private int lostSightTicks = 0;
    private Vec3 fleeDirection = Vec3.ZERO;
    private Vec3 dangerClusterCenter = null;
    private boolean overrideHostilityActive = false;
    private boolean targetingSuppressed = false;
    private IFearProfile.VisibilityMode dangerVisibilityMode = IFearProfile.VisibilityMode.LOOK_BASED;
    private double activeFleeSpeed = 1.2;
    private int activeFleeDistance = 8;
    private Entity dangerEntity;
    private BlockState dangerBlockState;
    private Vec3 lastScanPos = null;
    private boolean lastScanFoundBlockDanger = false;
    private java.lang.ref.WeakReference<Entity> ignoredEntityRef = null;
    private BlockPos ignoredBlock = null;
    private double ignoredToleranceSqr = 0.0;

    private static final int REPATH_INTERVAL_TICKS = 12;
    private static final int MAX_LOST_SIGHT_TICKS = 40;
    private static final double OVERRIDE_PRIORITY_BONUS = 16.0;
    private static final double DIRECTION_RETENTION = 0.7;

    public FireFearGoal(Mob mob, IFearProfile fearGroup) {
        this.mob = mob;
        this.fearGroup = fearGroup;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (scanCooldown > 0) {
            scanCooldown--;
            return false;
        }
        
        if (mob.level().getNearestPlayer(mob, 64.0) == null) {
            scanCooldown = 20; 
            return false;
        }

        scanCooldown = ConfigHolder.SCAN_COOLDOWN_TICKS.get();
        
        Player nearest = mob.level().getNearestPlayer(mob, fearGroup.searchRadius());

        this.activeFleeDistance = fearGroup.fleeDistance();
        dangerPos = findNearestThreat(nearest);
        if (dangerPos == null) return false;

        if (!this.overrideHostilityActive && (mob.getTarget() != null || isBeingTempted(nearest))) {
            return false;
        }
        return true;
    }

    private boolean isBeingTempted(@Nullable Player nearest) {
        if (nearest == null) return false;
        return fearGroup.isTemptedBy(nearest) || fearGroup.isTemptedBy(nearest.getMainHandItem()) || fearGroup.isTemptedBy(nearest.getOffhandItem());
    }

    @Override
    public boolean canContinueToUse() {
        if (dangerPos == null) return false;
        
        if (dangerEntity != null) {
            if (!dangerEntity.isAlive()) return false;
            if (dangerEntity instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
            
            boolean isTempted = fearGroup.isTemptedBy(dangerEntity) || 
                                (dangerEntity instanceof Player p && (fearGroup.isTemptedBy(p.getMainHandItem()) || fearGroup.isTemptedBy(p.getOffhandItem())));
            
            boolean isOverride = fearGroup.shouldOverrideHostility(dangerEntity) || 
                                 (dangerEntity instanceof net.minecraft.world.entity.LivingEntity le && 
                                  (fearGroup.shouldOverrideHostility(le.getMainHandItem()) || fearGroup.shouldOverrideHostility(le.getOffhandItem())));

            if (isTempted && !isOverride) {
                return false;
            }
            
            if (!isOverride && !fearGroup.isFearedEntity(dangerEntity)) {
                if (dangerEntity instanceof net.minecraft.world.entity.LivingEntity le) {
                    FearSourceDefinition held = getHeldFearSource(le);
                    if (held == null) {
                        return false;
                    }
                } else {
                    return false;
                }
            }
        }

        Player nearest = mob.level().getNearestPlayer(mob, fearGroup.searchRadius());
        if (!this.overrideHostilityActive && (mob.getTarget() != null || isBeingTempted(nearest))) {
            return false;
        }

        double stopFleeDistSq = (this.activeFleeDistance + 2) * (this.activeFleeDistance + 2);
        if (mob.position().distanceToSqr(dangerPos) >= stopFleeDistSq) {
            return false;
        }
        return lostSightTicks <= MAX_LOST_SIGHT_TICKS;
    }

    @Override
    public void start() {
        repathCooldown = 0;
        fleeTarget = null;
        lostSightTicks = 0;
        if (overrideHostilityActive) {
            suppressHostileTarget();
        }
        updateFleePath(true);
    }

    @Override
    public void stop() {
        com.example.firefearmod.integration.GoalRouteAdapter.cancel(mob, this);
        if (dangerPos != null) {
            if (dangerEntity != null) {
                ignoredEntityRef = new java.lang.ref.WeakReference<>(dangerEntity);
                ignoredToleranceSqr = mob.position().distanceToSqr(dangerPos);
                ignoredBlock = null;
            } else {
                ignoredBlock = BlockPos.containing(dangerPos);
                ignoredToleranceSqr = mob.position().distanceToSqr(dangerPos);
                ignoredEntityRef = null;
            }
        }
        dangerPos = null;
        this.dangerEntity = null;
        this.dangerBlockState = null;
        repathCooldown = 0;
        lostSightTicks = 0;
        fleeDirection = Vec3.ZERO;
        dangerClusterCenter = null;
        overrideHostilityActive = false;
        dangerVisibilityMode = IFearProfile.VisibilityMode.LOOK_BASED;
        restoreTargetControl();
        mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        com.example.firefearmod.integration.GoalRouteAdapter.advance(mob, this);
        if (dangerPos == null) return;

            int interval = getUpdateInterval();
            if ((mob.tickCount + mob.getId()) % interval == 0) {
                Player nearest = mob.level().getNearestPlayer(mob, 64.0);
                if (nearest == null) {
                    stop();
                    return;
                }
                Vec3 refreshed = findNearestThreat(nearest);
            if (refreshed != null) {
                dangerPos = refreshed;
            } else if (dangerEntity != null) {
                boolean isTempted = fearGroup.isTemptedBy(dangerEntity) || 
                                    (dangerEntity instanceof net.minecraft.world.entity.LivingEntity le && 
                                     (fearGroup.isTemptedBy(le.getMainHandItem()) || fearGroup.isTemptedBy(le.getOffhandItem())));
                
                boolean isOverride = fearGroup.shouldOverrideHostility(dangerEntity) || 
                                     (dangerEntity instanceof net.minecraft.world.entity.LivingEntity le && 
                                      (fearGroup.shouldOverrideHostility(le.getMainHandItem()) || fearGroup.shouldOverrideHostility(le.getOffhandItem())));

                if (dangerEntity.isRemoved() || (dangerEntity instanceof Player p && (p.isCreative() || p.isSpectator())) || (isTempted && !isOverride)) {
                    stop();
                    return;
                }
            }
        }

        if (dangerVisibilityMode == IFearProfile.VisibilityMode.ALWAYS) {
            Vec3 refreshed = findNearestThreat(null);
            if (refreshed != null) {
                dangerPos = refreshed;
                lostSightTicks = 0;
            } else {
                lostSightTicks++;
                if (lostSightTicks > MAX_LOST_SIGHT_TICKS) {
                    stop();
                    return;
                }
            }
        } else {
            if (!VisionHelper.canSeePosition(mob, dangerPos, true)) {
                Vec3 refreshed = findNearestThreat(null);
                if (refreshed != null) {
                    dangerPos = refreshed;
                    lostSightTicks = 0;
                } else {
                    lostSightTicks++;
                    if (lostSightTicks > MAX_LOST_SIGHT_TICKS) {
                        stop();
                        return;
                    }
                }
            } else {
                lostSightTicks = 0;
            }
        }

        if (overrideHostilityActive) {
            suppressHostileTarget();
        } else {
            restoreTargetControl();
        }

        if (repathCooldown > 0) {
            repathCooldown--;
        }
        updateFleePath(false);
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    private Vec3 getFleePos() {
        if (dangerPos == null) return mob.position();

        double amp = fearGroup.getPanicAmplitude();
        double freq = fearGroup.getPanicFrequency();

        if (dangerEntity != null) {
            amp = fearGroup.getPanicAmplitudeFor(dangerEntity);
            freq = fearGroup.getPanicFrequencyFor(dangerEntity);
        } else if (dangerBlockState != null) {
            amp = fearGroup.getPanicAmplitudeFor(dangerBlockState);
            freq = fearGroup.getPanicFrequencyFor(dangerBlockState);
        }

        Vec3 away = mob.position().subtract(dangerPos);
        double distSqr = mob.position().distanceToSqr(dangerPos);
        double fleeDistance = this.activeFleeDistance;

        if (amp >= 0.0) {
            if (distSqr < 0.01 && !fearGroup.isPositionSafeFromLight(mob.level(), mob.blockPosition())) {
                Vec3 safeTarget = findSafeTarget();
                if (safeTarget != null) return safeTarget;
            }

            if (away.lengthSqr() < 1.0e-4) {
                away = new Vec3(mob.getRandom().nextDouble() - 0.5, 0, mob.getRandom().nextDouble() - 0.5);
            }
            away = away.normalize();

            Vec3 perp = new Vec3(-away.z, 0, away.x);
            if (perp.lengthSqr() < 1.0e-4) perp = new Vec3(1, 0, 0); 
            perp = perp.normalize();

            double time = (mob.tickCount + mob.getId()) * freq;
            double offset = Math.sin(time) * amp;

            Vec3 desired = mob.position().add(away.scale(fleeDistance)).add(perp.scale(offset));
            return new Vec3(desired.x, mob.getY(), desired.z);
        }

        if (mob instanceof PathfinderMob pathfinderMob) {
            if (dangerClusterCenter != null) {
                Vec3 awayPos = DefaultRandomPos.getPosAway(pathfinderMob, (int) Math.ceil(fleeDistance), 4, dangerClusterCenter);
                if (awayPos != null) return awayPos;
            } else if (dangerPos != null) {
                Vec3 awayPos = DefaultRandomPos.getPosAway(pathfinderMob, (int) Math.ceil(fleeDistance), 4, dangerPos);
                if (awayPos != null) return awayPos;
            }
        }
        return mob.position().add(away.scale(fleeDistance));
    }

    private boolean isPositionSafeFromLight(BlockPos pos) {
        return fearGroup.isPositionSafeFromLight(mob.level(), pos);
    }

    private void updateFleePath(boolean force) {
        if (dangerPos == null) {
            return;
        }
        Vec3 desiredTarget = getFleePos();
        
        double amp = fearGroup.getPanicAmplitude();
        if (dangerEntity != null) amp = fearGroup.getPanicAmplitudeFor(dangerEntity);
        else if (dangerBlockState != null) amp = fearGroup.getPanicAmplitudeFor(dangerBlockState);
        
        double threshold = amp > 0.1 ? 2.5 : 1.0;

        if (force || fleeTarget == null || fleeTarget.distanceToSqr(desiredTarget) > threshold) {
            fleeTarget = desiredTarget;
            moveToFleeTarget(desiredTarget);
            repathCooldown = amp > 0.1 ? 5 : REPATH_INTERVAL_TICKS;
            return;
        }

        PathNavigation navigation = mob.getNavigation();
        if (navigation.isDone() || repathCooldown <= 0) {
            moveToFleeTarget(fleeTarget);
            repathCooldown = amp > 0.1 ? 5 : REPATH_INTERVAL_TICKS;
        }
    }

    private void moveToFleeTarget(Vec3 target) {
        if (com.example.firefearmod.integration.GoalRouteAdapter.tryMove(mob, BlockPos.containing(target), activeFleeSpeed, null)) return;
        PathNavigation navigation = mob.getNavigation();
        Path path = navigation.createPath(BlockPos.containing(target), 0);
        boolean moved;
        if (path != null) {
            moved = navigation.moveTo(path, this.activeFleeSpeed);
        } else {
            moved = navigation.moveTo(target.x, target.y, target.z, this.activeFleeSpeed);
        }
        if (moved) com.example.firefearmod.integration.GoalRouteAdapter.request(mob, this, this.activeFleeSpeed);
    }

    private Vec3 findNearestThreat(@Nullable Player nearestPlayer) {
        Level level = mob.level();
        double bestPriority = Double.MAX_VALUE;
        Vec3 closestThreatPos = null;
        Entity closestThreatEntity = null;
        Vec3 clusterSum = Vec3.ZERO;
        int threatCount = 0;
        IFearProfile.VisibilityMode bestMode = IFearProfile.VisibilityMode.LOOK_BASED;
        double bestSpeed = fearGroup.fleeSpeed();
        int bestDistance = fearGroup.fleeDistance();
        boolean anyOverrideActive = false;

        int radius = fearGroup.searchRadius();
        if (this.dangerPos != null) {
            radius = Math.max(radius, this.activeFleeDistance);
        }
        boolean foundBlock = false;


        boolean skipBlockScan = false;
        

        if (!fearGroup.isPositionSafeFromLight(level, mob.blockPosition())) {
             boolean isOverride = fearGroup.shouldOverrideHostility(level, mob.blockPosition());
             boolean isTempted = fearGroup.isTemptedByLight(level, mob.blockPosition());

             if (isOverride || !isTempted) {
                 bestPriority = 0.0;
                 closestThreatPos = mob.position();
                 closestThreatEntity = null;
                 anyOverrideActive = isOverride;
                 
                 bestSpeed = fearGroup.fleeSpeed();
                 bestDistance = fearGroup.fleeDistance();
                 
                 threatCount++;
             }
        }

        if (lastScanPos != null && mob.position().distanceToSqr(lastScanPos) < 0.01 && !lastScanFoundBlockDanger) {
            skipBlockScan = true;
        }

        if (!skipBlockScan && canCheckBlocksNow(nearestPlayer) && !shouldSkipBlockCheckBecauseFireTick()) {
            BlockPos mobPos = mob.blockPosition();
            java.util.function.Predicate<BlockPos> sections = null;
            if (level instanceof net.minecraft.server.level.ServerLevel server && fearGroup instanceof FearGroup group) {
                sections = com.example.firefearmod.integration.CandidateSections.open(server, state -> {
                    for (var definition : group.fearedBlocks()) {
                        if (definition.isTag()) {
                            if (state.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, definition.id()))) return true;
                        } else if (net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(state.getBlock()) != null
                            && net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(state.getBlock()).equals(definition.id())) return true;
                    }
                    return false;
                });
            }
            BlockPos.MutableBlockPos checkPos = new BlockPos.MutableBlockPos();
            int minX = mobPos.getX() - radius, maxX = mobPos.getX() + radius;
            int minY = mobPos.getY() - radius / 2, maxY = mobPos.getY() + radius / 2;
            for (int z = mobPos.getZ() - radius; z <= mobPos.getZ() + radius; z++)
                for (int y = minY; y <= maxY; y++)
                    for (int x = minX; x <= maxX; x++) {
                checkPos.set(x, y, z);
                if (sections != null && !sections.test(checkPos)) {
                    x = Math.min(maxX, x | 15);
                    continue;
                }
                BlockState blockState = level.getBlockState(checkPos);
                if (!blockState.isAir()) {
                    BlockEntity blockEntity = blockState.hasBlockEntity() ? level.getBlockEntity(checkPos) : null;
                    
                    int allowedRadius = fearGroup.getAllowedSearchRadiusFor(blockState);
                    if (this.dangerPos != null && this.dangerEntity == null) {
                        if (checkPos.equals(BlockPos.containing(this.dangerPos))) {
                            allowedRadius = Math.max(allowedRadius, this.activeFleeDistance);
                        }
                    }
                    if (mob.position().distanceToSqr(Vec3.atCenterOf(checkPos)) > allowedRadius * allowedRadius) {
                        continue;
                    }

                    boolean isTempted = fearGroup.isTemptedBy(blockState, blockEntity);
                    boolean isOverride = fearGroup.shouldOverrideHostility(blockState, blockEntity);
                    
                    if (isOverride) {
                        anyOverrideActive = true;
                    } else if (isTempted) {
                        continue;
                    }
                    
                    FearSourceDefinition blockDef = fearGroup.findFearedBlock(blockState, blockEntity);
                    if (blockDef != null) {
                        Vec3 threatPos = Vec3.atCenterOf(checkPos);
                        if (VisionHelper.canSeePosition(mob, threatPos, true)) {
                            double distSqr = mob.position().distanceToSqr(threatPos);

                            if (ignoredBlock != null && ignoredBlock.equals(checkPos)) {
                                if (distSqr >= ignoredToleranceSqr - 0.5) {
                                    continue;
                                } else {
                                    ignoredBlock = null;
                                }
                            }

                            if (distSqr < bestPriority) {
                                bestPriority = distSqr;
                                closestThreatPos = threatPos;
                                closestThreatEntity = null;
                                dangerBlockState = blockState;
                                bestSpeed = fearGroup.getFleeSpeedFor(blockState);
                                bestDistance = fearGroup.getFleeDistanceFor(blockState);
                            }
                            clusterSum = clusterSum.add(threatPos);
                            threatCount++;
                            foundBlock = true;
                        }
                    }
                }
            }
        }
        
        lastScanPos = mob.position();
        lastScanFoundBlockDanger = foundBlock;

        if (fearGroup.hasFearedEntities()) {
            double vertical = Math.max(3.0, radius * 0.75);
            AABB entityBox = mob.getBoundingBox().inflate(radius, vertical, radius);
            List<Entity> entities = level.getEntities(mob, entityBox, entity -> entity != mob);
            for (Entity entity : entities) {
                if (entity instanceof Player) continue; 

                if (fearGroup.isTemptedBy(entity)) continue;
                
                boolean isTemptedByHeldItem = false;
                boolean isOverrideByHeldItem = false;
                FearSourceDefinition heldFear = null;
                
                if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
                     if (ConfigHolder.CHECK_ALL_MOB_HELD_ITEMS.get()) {
                        int checkRadius = ConfigHolder.MOB_HELD_ITEM_CHECK_RADIUS.get();
                        if (nearestPlayer != null && entity.distanceToSqr(nearestPlayer) <= checkRadius * checkRadius) {
                             if (fearGroup.isTemptedBy(living.getMainHandItem()) || fearGroup.isTemptedBy(living.getOffhandItem())) {
                                 isTemptedByHeldItem = true;
                             }
                             if (fearGroup.shouldOverrideHostility(living.getMainHandItem()) || fearGroup.shouldOverrideHostility(living.getOffhandItem())) {
                                 isOverrideByHeldItem = true;
                             }
                             heldFear = getHeldFearSource(living);
                        }
                    }
                }
                
                if (isTemptedByHeldItem && !isOverrideByHeldItem) {
                    continue;
                }

                boolean isOverride = fearGroup.shouldOverrideHostility(entity) || isOverrideByHeldItem;
                if (isOverride) {
                    anyOverrideActive = true;
                }
                

                if (mob.getTarget() == entity && !isOverride) {
                    continue;
                }

                int allowedRadius = fearGroup.getAllowedSearchRadiusFor(entity);
                if (entity == this.dangerEntity) {
                    allowedRadius = Math.max(allowedRadius, this.activeFleeDistance);
                }
                if (mob.distanceToSqr(entity) > allowedRadius * allowedRadius) {
                    continue;
                }

                boolean isFeared = fearGroup.isFearedEntity(entity);
                
                if (!isFeared && heldFear == null) {
                    continue;
                }
                
                double distSqrEntity = mob.distanceToSqr(entity);
                if (ignoredEntityRef != null) {
                    Entity ignored = ignoredEntityRef.get();
                    if (ignored != null && ignored == entity) {
                        if (distSqrEntity >= ignoredToleranceSqr - 0.5) {
                            continue;
                        } else {
                            ignoredEntityRef = null;
                        }
                    } else if (ignored == null) {
                        ignoredEntityRef = null;
                    }
                }
                
                IFearProfile.VisibilityMode mode = isFeared ? fearGroup.getEntityVisibilityMode(entity) : IFearProfile.VisibilityMode.LOOK_BASED;
                
                boolean mutualNeeded = fearGroup.isMutualVision(entity) || (heldFear != null && heldFear.mutualVision());
                if (isOverride && !mutualNeeded) {
                    mode = IFearProfile.VisibilityMode.ALWAYS;
                }

                boolean visible;
                if (mode == IFearProfile.VisibilityMode.ALWAYS) {
                    visible = VisionHelper.hasLineOfSight(mob, entity);
                } else {
                    visible = isMutuallyVisible(entity);
                }
                if (!visible) {
                    continue;
                }
                
                if (heldFear != null && heldFear.fearOverride()) {
                    anyOverrideActive = true;
                }
                
                Vec3 center = entity.position().add(0.0, entity.getBbHeight() * 0.5, 0.0);
                double distSqr = mob.position().distanceToSqr(center);
                if (distSqr < bestPriority) {
                    bestPriority = distSqr;
                    closestThreatPos = center;
                    closestThreatEntity = entity;
                    bestMode = mode;
                    
                    if (isFeared) {
                        bestSpeed = fearGroup.getFleeSpeedFor(entity);
                        bestDistance = fearGroup.getFleeDistanceFor(entity);
                    } else if (heldFear != null && entity instanceof net.minecraft.world.entity.LivingEntity living) {
                        ItemStack stack = living.getMainHandItem();
                        if (fearGroup.findFearedItem(stack) == null) stack = living.getOffhandItem();
                        bestSpeed = fearGroup.getFleeSpeedFor(stack);
                        bestDistance = fearGroup.getFleeDistanceFor(stack);
                    } else {
                        bestSpeed = fearGroup.fleeSpeed();
                        bestDistance = fearGroup.fleeDistance();
                    }
                }
                clusterSum = clusterSum.add(center);
                threatCount++;
            }
        }

        double vertical = Math.max(3.0, radius * 0.75);
        AABB playerBox = mob.getBoundingBox().inflate(radius, vertical, radius);
        List<Player> players = level.getEntitiesOfClass(Player.class, playerBox);

        for (Player player : players) {
            if (player.isCreative() || player.isSpectator()) continue;

            if (fearGroup.isTemptedBy(player)) continue;
            
            boolean isTemptedByHeldItem = fearGroup.isTemptedBy(player.getMainHandItem()) || fearGroup.isTemptedBy(player.getOffhandItem());
            boolean isOverrideByHeldItem = fearGroup.shouldOverrideHostility(player.getMainHandItem()) || fearGroup.shouldOverrideHostility(player.getOffhandItem());
            
            if (isTemptedByHeldItem && !isOverrideByHeldItem) {
                 continue;
            }

            boolean isOverride = fearGroup.shouldOverrideHostility(player) || isOverrideByHeldItem;
            if (isOverride) {
                anyOverrideActive = true;
            }


            if (mob.getTarget() == player && !isOverride) {
                 continue;
            }

            int allowedRadius = fearGroup.getAllowedSearchRadiusFor(player);
            if (player == this.dangerEntity) {
                allowedRadius = Math.max(allowedRadius, this.activeFleeDistance);
            }
            if (mob.distanceToSqr(player) > allowedRadius * allowedRadius) {
                continue;
            }

            boolean isFeared = fearGroup.isFearedEntity(player);
            FearSourceDefinition heldFear = isFeared ? null : getHeldFearSource(player);

            if (!isFeared && heldFear == null) {
                continue;
            }

                IFearProfile.VisibilityMode mode = (isFeared) ? fearGroup.getEntityVisibilityMode(player) : IFearProfile.VisibilityMode.LOOK_BASED;
                
                boolean mutualNeeded = fearGroup.isMutualVision(player) || (heldFear != null && heldFear.mutualVision());
                if (isOverride && !mutualNeeded) {
                    mode = IFearProfile.VisibilityMode.ALWAYS;
                }

                boolean visible;
                if (mode == IFearProfile.VisibilityMode.ALWAYS) {
                    visible = VisionHelper.hasLineOfSight(mob, player);
                } else {
                    visible = isMutuallyVisible(player);
                }

            if (visible) {
                 if (heldFear != null && heldFear.fearOverride()) {
                     anyOverrideActive = true;
                 }
                 
                 double distSqr = mob.distanceToSqr(player);
                 if (ignoredEntityRef != null) {
                     Entity ignored = ignoredEntityRef.get();
                     if (ignored != null && ignored == player) {
                         if (distSqr >= ignoredToleranceSqr - 0.5) {
                             continue;
                         } else {
                             ignoredEntityRef = null;
                         }
                     } else if (ignored == null) {
                         ignoredEntityRef = null;
                     }
                 }

                 if (distSqr < bestPriority) {
                     bestPriority = distSqr;
                     closestThreatPos = player.getEyePosition();
                     closestThreatEntity = player;
                     bestMode = mode;
                     
                     if (isFeared) {
                         bestSpeed = fearGroup.getFleeSpeedFor(player);
                         bestDistance = fearGroup.getFleeDistanceFor(player);
                     } else if (heldFear != null) {
                         ItemStack stack = player.getMainHandItem();
                         if (fearGroup.findFearedItem(stack) == null) stack = player.getOffhandItem();
                         bestSpeed = fearGroup.getFleeSpeedFor(stack);
                         bestDistance = fearGroup.getFleeDistanceFor(stack);
                     } else {
                         bestSpeed = fearGroup.fleeSpeed();
                         bestDistance = fearGroup.fleeDistance();
                     }
                 }
                 Vec3 center = player.position().add(0.0, player.getBbHeight() * 0.5, 0.0);
                 clusterSum = clusterSum.add(center);
                 threatCount++;
            }
        }

        if (threatCount > 0) {
            dangerClusterCenter = clusterSum.scale(1.0 / threatCount);
            this.activeFleeSpeed = bestSpeed;
            this.activeFleeDistance = bestDistance;
            
            Vec3 away = mob.position().subtract(dangerClusterCenter);
            Vec3 newDir = Vec3.ZERO;
            if (away.lengthSqr() > 1.0e-4) {
                newDir = away.normalize();
            } else if (closestThreatPos != null) {
                Vec3 candidate = mob.position().subtract(closestThreatPos).normalize();
                if (candidate.lengthSqr() > 1.0e-4) {
                    newDir = candidate;
                }
            }
            if (newDir.lengthSqr() > 1.0e-4) {
                if (fleeDirection.lengthSqr() > 1.0e-4) {
                    Vec3 blended = fleeDirection.scale(DIRECTION_RETENTION).add(newDir.scale(1.0 - DIRECTION_RETENTION));
                    double len = blended.length();
                    fleeDirection = len > 1.0e-4 ? blended.scale(1.0 / len) : newDir;
                } else {
                    fleeDirection = newDir;
                }
            }
        } else {
            dangerClusterCenter = null;
            fleeDirection = Vec3.ZERO;
        }
        
        this.overrideHostilityActive = anyOverrideActive;
        this.dangerVisibilityMode = bestMode;
        this.dangerEntity = closestThreatEntity;
        return closestThreatPos;
    }

    private boolean isMutuallyVisible(Entity entity) {
        if (!VisionHelper.canSeeEntity(mob, entity, true)) {
            return false;
        }
        if (entity instanceof Mob otherMob) {
            return VisionHelper.canSeeEntity(otherMob, mob, true);
        }
        if (entity instanceof Player player) {
            Vec3 playerEye = player.getEyePosition();
            Vec3 view = player.getViewVector(1.0F);
            Vec3 toMob = mob.getEyePosition().subtract(playerEye);
            double length = toMob.length();
            if (length < 1.0E-6) {
                return true;
            }
            Vec3 toMobNorm = toMob.scale(1.0 / length);
            if (Double.isNaN(toMobNorm.x) || Double.isNaN(toMobNorm.y) || Double.isNaN(toMobNorm.z)) {
                return false;
            }
            Vec3 viewHorizontal = new Vec3(view.x, 0.0, view.z);
            Vec3 targetHorizontal = new Vec3(toMobNorm.x, 0.0, toMobNorm.z);
            if (viewHorizontal.lengthSqr() < 1.0E-6 || targetHorizontal.lengthSqr() < 1.0E-6) {
                return true;
            }
            double dotHorizontal = viewHorizontal.normalize().dot(targetHorizontal.normalize());
            double clampedHorizontal = Math.max(-1.0, Math.min(1.0, dotHorizontal));
            double angleHorizontal = Math.toDegrees(Math.acos(clampedHorizontal));
            if (angleHorizontal > 60.0) {
                return false;
            }
            double lookPitch = Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, view.y))));
            double targetPitch = Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, toMobNorm.y))));
            double verticalDiff = Math.abs(targetPitch - lookPitch);
            return verticalDiff <= 60.0;
        }
        return true;
    }

    @Nullable
private FearSourceDefinition getHeldFearSource(net.minecraft.world.entity.LivingEntity living) {
    FearSourceDefinition main = fearGroup.findFearedItem(living.getMainHandItem());
    if (main != null) {
        return main;
    }
    return fearGroup.findFearedItem(living.getOffhandItem());
}    

    private void suppressHostileTarget() {
        if (mob.getTarget() != null) {
            mob.setTarget(null);
        }
        mob.setLastHurtByMob(null);
        mob.setAggressive(false);
        if (!targetingSuppressed) {
            GoalSelector selector = mob.targetSelector;
            if (selector != null) {
                selector.disableControlFlag(Goal.Flag.TARGET);
                targetingSuppressed = true;
            }
        }
    }

    private void restoreTargetControl() {
        if (!targetingSuppressed) {
            return;
        }
        GoalSelector selector = mob.targetSelector;
        if (selector != null) {
            selector.enableControlFlag(Goal.Flag.TARGET);
        }
        targetingSuppressed = false;
    }

    private boolean canCheckBlocksNow(Player nearest) {
        if (nearest == null) return false;
        return mob.distanceToSqr(nearest) < (ConfigHolder.BLOCK_CHECK_PLAYER_RADIUS.get() * ConfigHolder.BLOCK_CHECK_PLAYER_RADIUS.get());
    }

    private boolean shouldSkipBlockCheckBecauseFireTick() {
        if (!ConfigHolder.SKIP_BLOCK_CHECK_IF_FIRE_TICK_OFF.get()) {
            return false;
        }
        return !mob.level().getGameRules().getBoolean(GameRules.RULE_DOFIRETICK);
    }

    private int getUpdateInterval() {
        float tickTime = mob.level().getServer().getAverageTickTime();
        if (tickTime > 100.0f) {
            return 1000; 
        } else if (tickTime > 66.0f) {
            return 20;
        } else if (tickTime > 50.0f) {
            return 10;
        }
        return 5;
    }

    @Nullable
    protected Vec3 findSafeTarget() {
        Level level = this.mob.level();
        
        if (this.fleeTarget != null) {
            BlockPos currentTargetPos = BlockPos.containing(this.fleeTarget);
            if (this.fearGroup.isPositionSafeFromLight(level, currentTargetPos) && 
                this.mob.position().distanceToSqr(this.fleeTarget) > 2.0) {
                 return this.fleeTarget;
            }
        }

        net.minecraft.util.RandomSource random = this.mob.getRandom();
        BlockPos origin = this.mob.blockPosition();
        int radius = Math.max(this.fearGroup.searchRadius(), 6); 
        
        Vec3 forward = this.mob.getLookAngle();
        Vec3 bestSafePos = null;
        double bestSafeScore = -Double.MAX_VALUE;

        Vec3 bestUnsafePos = null;
        int bestLightLevel = 255; 
        double bestUnsafeScore = -Double.MAX_VALUE;

        int currentLight = getLightScore(level, origin);

        for (int i = 0; i < 30; i++) {
            int dx = random.nextInt(radius * 2 + 1) - radius;
            int dy = random.nextInt(5) - 2;
            int dz = random.nextInt(radius * 2 + 1) - radius;
            BlockPos candidate = origin.offset(dx, dy, dz);

            if (level.getBlockState(candidate).isAir() && level.getBlockState(candidate.above()).isAir()) {
                boolean safe = this.fearGroup.isPositionSafeFromLight(level, candidate);
                int light = getLightScore(level, candidate);
                
                Vec3 candidateVec = Vec3.atCenterOf(candidate);
                Vec3 directionToCandidate = candidateVec.subtract(this.mob.position()).normalize();
                double dot = forward.dot(directionToCandidate);
                double distSqr = this.mob.position().distanceToSqr(candidateVec);
                double score = dot * 2.0 + Math.min(distSqr, 100.0) * 0.05;

                if (safe) {
                    if (score > bestSafeScore) {
                        bestSafeScore = score;
                        bestSafePos = candidateVec;
                    }
                } else if (light < currentLight) { 
                    if (light < bestLightLevel) {
                        bestLightLevel = light;
                        bestUnsafeScore = score;
                        bestUnsafePos = candidateVec;
                    } else if (light == bestLightLevel && score > bestUnsafeScore) {
                        bestUnsafeScore = score;
                        bestUnsafePos = candidateVec;
                    }
                }
            }
        }
        
        return bestSafePos != null ? bestSafePos : bestUnsafePos; 
    }

    private int getLightScore(Level level, BlockPos pos) {
        int blockLight = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos);
        int skyLight = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos) - level.getSkyDarken();
        return blockLight + Math.max(0, skyLight);
    }
}