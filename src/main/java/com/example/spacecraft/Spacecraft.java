package com.example.spacecraft;

import com.example.spacecraft.physics.RapierNative;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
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

    public Spacecraft() {
        MinecraftForge.EVENT_BUS.addListener(this::registerCommands);
    }

    private void registerCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("spacecraft").requires(source -> source.hasPermission(2))
            .then(Commands.literal("physics_test").executes(context -> runTest(context.getSource()))));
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
