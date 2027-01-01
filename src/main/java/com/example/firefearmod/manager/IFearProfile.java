package com.example.firefearmod.manager;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

public interface IFearProfile {
    enum VisibilityMode {
        LOOK_BASED,
        ALWAYS
    }
    
    double DEFAULT_PANIC_AMPLITUDE = 0.0;
    double DEFAULT_PANIC_FREQUENCY = 0.1;


    double fleeSpeed();

    int searchRadius();

    default int fleeDistance() { return searchRadius(); }

    default double getPanicAmplitude() { return DEFAULT_PANIC_AMPLITUDE; }
    default double getPanicFrequency() { return DEFAULT_PANIC_FREQUENCY; }


    @Nullable
    FearGroup.FearSourceDefinition findFearedBlock(BlockState blockState, @Nullable BlockEntity blockEntity);

    @Nullable
    FearGroup.FearSourceDefinition findFearedItem(ItemStack stack);

    boolean hasFearedEntities();

    boolean isFearedEntity(Entity entity);

    boolean shouldOverrideHostility(BlockState blockState, @Nullable BlockEntity blockEntity);

    boolean shouldOverrideHostility(ItemStack stack);

    boolean shouldOverrideHostility(Entity entity);

    default boolean isTemptedBy(Entity entity) { return false; }
    default boolean isTemptedBy(ItemStack stack) { return false; }
    default boolean isTemptedBy(BlockState state, BlockEntity be) { return false; }

    default boolean shouldSuppressAggression(Entity entity) { return false; }
    default boolean shouldSuppressAggression(ItemStack stack) { return false; }

    default double getFleeSpeedFor(Entity entity) { return fleeSpeed(); }
    default double getFleeSpeedFor(BlockState state) { return fleeSpeed(); }
    default double getFleeSpeedFor(ItemStack stack) { return fleeSpeed(); }

    default int getFleeDistanceFor(Entity entity) { return fleeDistance(); }
    default int getFleeDistanceFor(BlockState state) { return fleeDistance(); }
    default int getFleeDistanceFor(ItemStack stack) { return fleeDistance(); }

    default int getAllowedSearchRadiusFor(Entity entity) { return searchRadius(); }
    default int getAllowedSearchRadiusFor(BlockState state) { return searchRadius(); }
    default int getAllowedSearchRadiusFor(ItemStack stack) { return searchRadius(); }

    default double getPanicAmplitudeFor(Entity entity) { return getPanicAmplitude(); }
    default double getPanicAmplitudeFor(BlockState state) { return getPanicAmplitude(); }
    default double getPanicAmplitudeFor(ItemStack stack) { return getPanicAmplitude(); }

    default double getPanicFrequencyFor(Entity entity) { return getPanicFrequency(); }
    default double getPanicFrequencyFor(BlockState state) { return getPanicFrequency(); }
    default double getPanicFrequencyFor(ItemStack stack) { return getPanicFrequency(); }

    VisibilityMode getEntityVisibilityMode(Entity entity);

    boolean isMutualVision(Entity entity);
    boolean isMutualVision(ItemStack stack);
    boolean isMutualVision(BlockState state, @Nullable BlockEntity be);

    default boolean isPositionSafeFromLight(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) { return true; }
    default boolean shouldOverrideHostility(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) { return false; }
    default boolean isTemptedByLight(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) { return false; }
    default boolean hasLightFear() { return false; }
}
