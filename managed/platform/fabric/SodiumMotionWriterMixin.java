package ggtusr.mixin;

import com.maxim.resolutionscaler.render.GeometryMotion;
import com.maxim.resolutionscaler.render.MotionHistory;
import com.maxim.resolutionscaler.render.MotionVertexConsumer;
import net.caffeinemc.mods.sodium.api.vertex.attributes.CommonVertexAttribute;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.caffeinemc.mods.sodium.api.vertex.format.VertexFormatDescription;
import net.minecraft.class_4588;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.*;

@Mixin(value = MotionVertexConsumer.class, remap = false)
abstract class SodiumMotionWriterMixin implements VertexBufferWriter {
    @Shadow private class_4588 delegate;
    @Shadow private MotionHistory.Mesh mesh;
    @Shadow @Final private Matrix4f transform;
    @Shadow private boolean particle;

    public boolean canUseIntrinsics() {
        return delegate == null || VertexBufferWriter.tryOf(delegate) != null;
    }

    public void push(MemoryStack stack, long vertices, int count, VertexFormatDescription format) {
        if (format.containsElement(CommonVertexAttribute.POSITION)) {
            long pos = vertices + format.getElementOffset(CommonVertexAttribute.POSITION);
            for (int i = 0; i < count; i++, pos += format.stride()) {
                GeometryMotion.vertex(mesh, transform, MemoryUtil.memGetFloat(pos),
                        MemoryUtil.memGetFloat(pos + 4), MemoryUtil.memGetFloat(pos + 8), particle);
            }
        }
        if (delegate != null) VertexBufferWriter.of(delegate).push(stack, vertices, count, format);
    }
}
