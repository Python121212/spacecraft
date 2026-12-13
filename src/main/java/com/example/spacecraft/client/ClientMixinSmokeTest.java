package com.example.spacecraft.client;

import com.example.spacecraft.Spacecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Optional development-only startup probe; never enabled by the published JAR. */
@Mod.EventBusSubscriber(modid = Spacecraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientMixinSmokeTest {
    private ClientMixinSmokeTest() { }
    @SubscribeEvent
    public static void check(EntityRenderersEvent.RegisterRenderers event) {
        if (Boolean.getBoolean("spacecraft.clientSmoke")) {
            // Reflectively resolving methods forces the target to be transformed before reporting success.
            LocalPlayer.class.getDeclaredMethods();
            System.out.println("SPACECRAFT_CLIENT_MIXIN_LOADED");
        }
    }
}
