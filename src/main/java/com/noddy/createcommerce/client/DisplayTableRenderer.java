package com.noddy.createcommerce.client;

import com.noddy.createcommerce.blockentity.DisplayTableBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Renders one representative sale item above the Display Table's surface. */
public final class DisplayTableRenderer implements BlockEntityRenderer<DisplayTableBlockEntity> {
    private final ItemRenderer itemRenderer;

    public DisplayTableRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(DisplayTableBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        ItemStack stack = blockEntity.getDisplayedItem();
        if (stack.isEmpty() || blockEntity.getLevel() == null) return;
        poseStack.pushPose();
        poseStack.translate(0.5D, 0.78D, 0.5D);
        poseStack.scale(0.42F, 0.42F, 0.42F);
        itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, packedLight,
                OverlayTexture.NO_OVERLAY, poseStack, buffer, blockEntity.getLevel(), 0);
        poseStack.popPose();
    }
}
