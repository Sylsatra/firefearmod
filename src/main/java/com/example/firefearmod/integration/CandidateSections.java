package com.example.firefearmod.integration;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fml.ModList;
import java.lang.reflect.Method;
import java.util.function.Predicate;

public final class CandidateSections {
    private CandidateSections() {}

    private static final class Api {
        static final Method OPEN = resolve();

        private static Method resolve() {
            if (!ModList.get().isLoaded("ese")) return null;
            try {
                return Class.forName("org.brs.ese.spatial.BlockCandidates")
                    .getMethod("open", ServerLevel.class, Predicate.class);
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                return null;
            }
        }
    }

    public static boolean enabled() {
        return Boolean.getBoolean("ese.candidates.enabled") && Api.OPEN != null;
    }

    @SuppressWarnings("unchecked")
    public static Predicate<BlockPos> open(ServerLevel level, Predicate<BlockState> possible) {
        if (!enabled()) return null;
        try {
            return (Predicate<BlockPos>) Api.OPEN.invoke(null, level, possible);
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return null;
        }
    }
}
