package com.example.spacecraft.client;

import com.example.spacecraft.Spacecraft;
import com.example.spacecraft.entity.PhysicsBoxEntity;
import java.util.UUID;
import com.example.spacecraft.network.AssemblerNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** Right-drag previews a state; releasing applies it. Buttons are a touch-friendly fallback. */
public final class AssemblerScreen extends Screen {
    private final BlockPos pos;
    private final boolean initialUp;
    private final ResourceKey<Level> dimension;
    private final LeverGesture gesture;
    private final int entityId;
    private final UUID entityUuid;

    private AssemblerScreen(BlockPos pos, boolean up, ResourceKey<Level> dimension, int entityId, UUID entityUuid) {
        super(Component.translatable("screen.spacecraft.assembler.title"));
        this.pos = pos.immutable();
        this.initialUp = up;
        this.dimension = dimension;
        this.gesture = new LeverGesture(up);
        this.entityId = entityId;
        this.entityUuid = entityUuid;
    }

    public static void open(BlockPos pos, boolean up) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null && minecraft.player != null) {
            minecraft.setScreen(new AssemblerScreen(pos, up, minecraft.level.dimension(), -1, null));
        }
    }

    public static void openEntity(PhysicsBoxEntity entity) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null && minecraft.player != null && entity.isAssembled()) {
            minecraft.setScreen(new AssemblerScreen(entity.blockPosition(), true, minecraft.level.dimension(), entity.getId(), entity.getUUID()));
        }
    }

    private boolean validTarget() {
        if (minecraft == null || minecraft.player == null || minecraft.level == null
                || !minecraft.level.dimension().equals(dimension)) return false;
        if (entityUuid != null) {
            var entity = minecraft.level.getEntity(entityId);
            return entity instanceof PhysicsBoxEntity box && box.isAssembled() && box.isAlive()
                && entityUuid.equals(box.getUUID()) && minecraft.player.distanceToSqr(box) <= 64.0;
        }
        return minecraft.level.hasChunkAt(pos) && minecraft.level.getBlockState(pos).is(Spacecraft.PHYSICS_ASSEMBLER.get())
            && minecraft.player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64.0;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        if (!validTarget()) onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        int x = width / 2, y = height / 2;
        graphics.fill(x - 113, y - 82, x + 113, y + 82, 0xff252b2b);
        graphics.fill(x - 110, y - 79, x + 110, y + 79, 0xff485451);
        graphics.drawCenteredString(font, title, x, y - 72, 0xffffff);
        // Two generous targets work with mouse or a touchscreen's virtual cursor.
        button(graphics, x - 94, y - 53, x - 9, y - 25, gesture.isUp(), "screen.spacecraft.assembler.up");
        button(graphics, x - 94, y + 3, x - 9, y + 31, !gesture.isUp(), "screen.spacecraft.assembler.down");
        // A simple visual lever in a recessed track.
        graphics.fill(x + 27, y - 54, x + 39, y + 33, 0xff222827);
        graphics.fill(x + 31, y - 50, x + 35, y + 29, 0xff8b9690);
        int knobY = gesture.isUp() ? y - 44 : y + 20;
        graphics.fill(x + 19, knobY - 7, x + 47, knobY + 8, 0xff292e2d);
        graphics.fill(x + 21, knobY - 6, x + 45, knobY + 5, 0xffc3c8c2);
        graphics.drawCenteredString(font, Component.translatable("screen.spacecraft.assembler.drag"), x, y + 44, 0xffffff);
        graphics.drawCenteredString(font, Component.translatable(entityUuid == null ? "screen.spacecraft.assembler.visual_only" : "screen.spacecraft.assembler.disassemble"), x, y + 60, 0xffd87c);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void button(GuiGraphics graphics, int x1, int y1, int x2, int y2, boolean selected, String label) {
        graphics.fill(x1, y1, x2, y2, selected ? 0xff9cb6a3 : 0xff252b2b);
        graphics.fill(x1 + 2, y1 + 2, x2 - 2, y2 - 2, selected ? 0xff597661 : 0xff53605d);
        graphics.drawCenteredString(font, Component.translatable(label), (x1 + x2) / 2, y1 + 10, 0xffffff);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 && button != 1) return super.mouseClicked(mouseX, mouseY, button);
        int x = width / 2, y = height / 2;
        if (mouseX >= x - 94 && mouseX < x - 9) {
            if (mouseY >= y - 53 && mouseY < y - 25) { gesture.choose(true); return true; }
            if (mouseY >= y + 3 && mouseY < y + 31) { gesture.choose(false); return true; }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 || button == 1) {
            gesture.drag(dragY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if ((button == 0 || button == 1) && gesture.hasChoice()) {
            applyAndClose();
            return true;
        }
        // A brief click without a drag leaves the screen open for the two buttons.
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_UP) { gesture.choose(true); return true; }
        if (key == GLFW.GLFW_KEY_DOWN) { gesture.choose(false); return true; }
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && gesture.hasChoice()) {
            applyAndClose();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    private void applyAndClose() {
        if (gesture.isUp() != initialUp && validTarget()) {
            if (entityUuid == null) AssemblerNetwork.sendLever(pos, gesture.isUp());
            else AssemblerNetwork.sendEntityLever(entityId, entityUuid, gesture.isUp());
        }
        onClose();
    }
}
