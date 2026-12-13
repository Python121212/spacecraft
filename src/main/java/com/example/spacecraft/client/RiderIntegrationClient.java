package com.example.spacecraft.client;

import com.example.spacecraft.Spacecraft;
import com.example.spacecraft.network.RiderDiagnostics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Creates an isolated disposable integrated world only when explicitly enabled in CI. */
@Mod.EventBusSubscriber(modid = Spacecraft.MOD_ID, value = Dist.CLIENT)
public final class RiderIntegrationClient {
    private static boolean started;
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (!RiderDiagnostics.ENABLED || event.phase != TickEvent.Phase.END || started) return;
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof TitleScreen) && !(mc.screen instanceof AccessibilityOnboardingScreen)) return;
        started = true;
        mc.options.pauseOnLostFocus = false;
        System.out.println("SPACECRAFT_INTEGRATION_STARTING_WORLD");
        mc.createWorldOpenFlows().createFreshLevel("rider-integration-" + System.nanoTime(),
            new LevelSettings("Rider integration", GameType.SURVIVAL, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT),
            WorldOptions.defaultWithRandomSeed(), WorldPresets::createNormalWorldDimensions);
    }
}
