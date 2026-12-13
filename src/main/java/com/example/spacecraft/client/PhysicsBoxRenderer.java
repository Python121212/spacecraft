package com.example.spacecraft.client;

import com.example.spacecraft.Spacecraft;
import com.example.spacecraft.entity.PhysicsBoxEntity;
import com.example.spacecraft.block.PhysicsAssemblerBlock;
import com.example.spacecraft.block.ChestSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.EntityBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;

public class PhysicsBoxRenderer extends EntityRenderer<PhysicsBoxEntity> {
    private final EntityRendererProvider.Context context;

    public PhysicsBoxRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.context = context;
        this.shadowRadius = 0.5F;
    }

    @Override
    public void render(PhysicsBoxEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(0, 0.5, 0);
        double[] previous = entity.previousRenderRotation();
        Quaternionf rotation = new Quaternionf((float) previous[0], (float) previous[1], (float) previous[2], (float) previous[3]);
        rotation.slerp(new Quaternionf(entity.qx(), entity.qy(), entity.qz(), entity.qw()), partialTick).normalize();
        pose.mulPose(rotation);
        pose.translate(-0.5, -0.5, -0.5);
        if (ChestSnapshot.isChest(entity.carriedBlock())) {
            // A client-only empty preview renders the actual chest type and facing; contents remain server-side.
            var preview = ((EntityBlock) entity.carriedBlock().getBlock()).newBlockEntity(entity.blockPosition(), entity.carriedBlock());
            if (preview != null) {
                preview.setLevel(entity.level());
                Minecraft.getInstance().getBlockEntityRenderDispatcher().renderItem(preview, pose, buffers, light, OverlayTexture.NO_OVERLAY);
            }
            if (entity.hasDoubleChest()) {
                var direction = entity.extraPartDirection();
                var state = ChestSnapshot.partnerState(entity.carriedBlock());
                var partner = ((EntityBlock) state.getBlock()).newBlockEntity(entity.blockPosition().relative(direction), state);
                if (partner != null) {
                    partner.setLevel(entity.level());
                    pose.pushPose();
                    pose.translate(direction.getStepX(), direction.getStepY(), direction.getStepZ());
                    Minecraft.getInstance().getBlockEntityRenderDispatcher().renderItem(partner, pose, buffers, light, OverlayTexture.NO_OVERLAY);
                    pose.popPose();
                }
            }
        } else {
            context.getBlockRenderDispatcher().renderSingleBlock(entity.carriedBlock(), pose, buffers, light, OverlayTexture.NO_OVERLAY);
            if (entity.hasExtraPart()) {
                var direction = entity.extraPartDirection();
                pose.pushPose();
                pose.translate(direction.getStepX(), direction.getStepY(), direction.getStepZ());
                context.getBlockRenderDispatcher().renderSingleBlock(entity.extraPartState(), pose, buffers, light, OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
        }
        if (entity.isAssembled()) {
            var direction = entity.assemblerFacing();
            pose.translate(direction.getStepX(), direction.getStepY(), direction.getStepZ());
            var state = Spacecraft.PHYSICS_ASSEMBLER.get().defaultBlockState()
                .setValue(PhysicsAssemblerBlock.FACING, direction).setValue(PhysicsAssemblerBlock.LEVER_UP, true);
            context.getBlockRenderDispatcher().renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        }
        pose.popPose();
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(PhysicsBoxEntity entity) { return TextureAtlas.LOCATION_BLOCKS; }

    @Mod.EventBusSubscriber(modid = Spacecraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent
        public static void register(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(Spacecraft.PHYSICS_BOX.get(), PhysicsBoxRenderer::new);
        }
    }
}
