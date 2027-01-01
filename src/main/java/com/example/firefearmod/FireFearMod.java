package com.example.firefearmod;

import com.example.firefearmod.config.ConfigHolder;
import com.example.firefearmod.manager.FearGroupManager;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod("firefearmod")
public class FireFearMod {
    private static final String MOD_VERSION = net.minecraftforge.fml.ModList.get().getModFileById("firefearmod").versionString();

    public FireFearMod() {
        ConfigHolder.setTargetSchemaVersion(MOD_VERSION);
        FMLJavaModLoadingContext.get().getModEventBus().addListener(this::onConfigReload);
        FMLJavaModLoadingContext.get().getModEventBus().addListener(this::setup);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, ConfigHolder.SPEC, "firefearmod-common.toml");
        
        com.example.firefearmod.integration.QuantifiedIntegration.init();
    }

    /**
     * Not at Loading: Forge may just have written the file, and its watcher then parses it again on its own thread while the
     * list would be read here. Reloading is fired by that thread after it is done.
     */
    public void onConfigReload(final ModConfigEvent.Reloading event) {
        FearGroupManager.reload();
    }

    private void setup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            FearGroupManager.reload();
            // Last, because it writes the file. The watcher then loads the result.
            ConfigHolder.update();
        });
    }
}