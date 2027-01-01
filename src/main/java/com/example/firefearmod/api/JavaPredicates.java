package com.example.firefearmod.api;

import com.electronwill.nightconfig.core.Config;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import javax.annotation.Nullable;

/** Register read-only predicates during common setup, before profile configuration loads. */
public final class JavaPredicates {
    private static final Map<ResourceLocation, Predicate<Entity>> ENTITIES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, BiPredicate<BlockState, BlockEntity>> BLOCKS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Predicate<ItemStack>> ITEMS = new ConcurrentHashMap<>();
    private JavaPredicates() {}

    public static <T extends Entity> void registerEntity(ResourceLocation id, Class<T> type, Predicate<? super T> test) {
        java.util.Objects.requireNonNull(type); java.util.Objects.requireNonNull(test);
        if (ENTITIES.putIfAbsent(id, e -> type.isInstance(e) && test.test(type.cast(e))) != null)
            throw new IllegalArgumentException("Duplicate entity predicate: " + id);
    }

    public static void registerBlock(ResourceLocation id, BiPredicate<BlockState, BlockEntity> test) {
        if (BLOCKS.putIfAbsent(id, java.util.Objects.requireNonNull(test)) != null) throw new IllegalArgumentException("Duplicate block predicate: " + id);
    }

    public static void registerItem(ResourceLocation id, Predicate<ItemStack> test) {
        if (ITEMS.putIfAbsent(id, java.util.Objects.requireNonNull(test)) != null) throw new IllegalArgumentException("Duplicate item predicate: " + id);
    }

    public record Rule(Predicate<Entity> entity, BiPredicate<BlockState, BlockEntity> block, Predicate<ItemStack> item) {}
    private static final Predicate<Entity> NO_ENTITY = e -> false;
    private static final BiPredicate<BlockState, BlockEntity> NO_BLOCK = (s, b) -> false;
    private static final Predicate<ItemStack> NO_ITEM = s -> false;

    @Nullable public static Rule resolve(Config config) {
        var value = config.getOptional("java_predicate");
        if (value.isEmpty()) return null;
        var id = ResourceLocation.tryParse(String.valueOf(value.get()));
        if (id == null || !(ENTITIES.containsKey(id) || BLOCKS.containsKey(id) || ITEMS.containsKey(id))) {
            System.getLogger(JavaPredicates.class.getName()).log(System.Logger.Level.WARNING, "Unknown Java predicate: " + value.get());
            return new Rule(NO_ENTITY, NO_BLOCK, NO_ITEM);
        }
        return new Rule(ENTITIES.getOrDefault(id, NO_ENTITY), BLOCKS.getOrDefault(id, NO_BLOCK), ITEMS.getOrDefault(id, NO_ITEM));
    }
}
