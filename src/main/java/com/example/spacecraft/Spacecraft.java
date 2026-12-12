package com.example.spacecraft;

import com.example.spacecraft.physics.RapierNative;
import com.example.spacecraft.entity.PhysicsBoxEntity;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;
import java.util.Arrays;
import java.util.Locale;

@Mod(Spacecraft.MOD_ID)
public class Spacecraft {
    public static final String MOD_ID = "spacecraft";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MOD_ID);
    public static final RegistryObject<EntityType<PhysicsBoxEntity>> PHYSICS_BOX = ENTITY_TYPES.register("physics_box", () ->
        EntityType.Builder.<PhysicsBoxEntity>of(PhysicsBoxEntity::new, MobCategory.MISC)
            .sized(1.0F, 1.0F).clientTrackingRange(8).updateInterval(1).build("spacecraft:physics_box"));

    public Spacecraft() {
        ENTITY_TYPES.register(FMLJavaModLoadingContext.get().getModEventBus());
        MinecraftForge.EVENT_BUS.addListener(this::registerCommands);
    }

    private void registerCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("spacecraft").requires(source -> source.hasPermission(2))
            .then(Commands.literal("physics_test").executes(context -> runTest(context.getSource())))
            .then(Commands.literal("physics_box").executes(context -> spawnBox(context.getSource()))));
    }

    private int spawnBox(CommandSourceStack source) {
        PhysicsBoxEntity box = null;
        try {
            ServerLevel level = source.getLevel();
            var location = source.getPosition();
            box = PHYSICS_BOX.get().create(level);
            if (box == null) throw new IllegalStateException("Could not create physics box");
            box.moveTo(Math.floor(location.x) + 2.5, location.y + 3.0, Math.floor(location.z) + 0.5, 0, 0);
            if (!level.noCollision(box.getBoundingBox())) throw new IllegalStateException("Spawn position is blocked; try an open area");
            box.initializePhysics();
            if (!level.addFreshEntity(box)) throw new IllegalStateException("Could not add box to world");
            source.sendSuccess(() -> Component.literal("Spawned Rapier stone box (+2 X, +3 Y). Terrain is a temporary snapshot."), false);
            return 1;
        } catch (Exception | LinkageError error) {
            if (box != null) box.discard();
            LOGGER.error("Could not spawn physics box", error);
            source.sendFailure(Component.literal("Physics box failed: " + error + " (see latest.log)"));
            return 0;
        }
    }

    private int runTest(CommandSourceStack source) {
        try {
            long start = System.nanoTime();
            RapierNative.load();
            long beforeSimulation = System.nanoTime();
            double[] result = RapierNative.dropTest();
            double simulationMs = (System.nanoTime() - beforeSimulation) / 1_000_000.0;
            double loadMs = (beforeSimulation - start) / 1_000_000.0;
            if (!RapierNative.validResult(result)) {
                throw new IllegalStateException("Unexpected result: " + Arrays.toString(result));
            }
            String message = String.format(Locale.ROOT,
                "Rapier OK: y=%.3f, min=%.3f, velocity=%.3f, 180 steps, simulation=%.2f ms, load=%.2f ms (isolated test)",
                result[2], result[1], result[3], simulationMs, loadMs);
            LOGGER.info(message);
            source.sendSuccess(() -> Component.literal(message), false);
            return 1;
        } catch (Exception | LinkageError error) {
            LOGGER.error("Spacecraft Rapier test failed", error);
            source.sendFailure(Component.literal("Rapier test failed: " + error + " (see latest.log)"));
            return 0;
        }
    }
}
