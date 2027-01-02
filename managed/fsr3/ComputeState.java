package ggtusr.fsr3;

import static org.lwjgl.opengl.GL45C.*;

// Raw GL between GGTU passes. Restore even bindings that Minecraft does not track.
final class ComputeState implements AutoCloseable {
    private int program, active, uniform;
    private final int[] textures = new int[9], samplers = new int[9];
    private final int[] images = new int[8], levels = new int[8], layered = new int[8],
            layers = new int[8], access = new int[8], formats = new int[8];
    private final int[] buffers = new int[2];
    private final long[] offsets = new long[2], sizes = new long[2];

    ComputeState capture() {
        program = glGetInteger(GL_CURRENT_PROGRAM);
        active = glGetInteger(GL_ACTIVE_TEXTURE);
        uniform = glGetInteger(GL_UNIFORM_BUFFER_BINDING);
        for (int i = 0; i < textures.length; i++) {
            textures[i] = glGetIntegeri(GL_TEXTURE_BINDING_2D, i);
            samplers[i] = glGetIntegeri(GL_SAMPLER_BINDING, i);
        }
        for (int i = 0; i < images.length; i++) {
            images[i] = glGetIntegeri(GL_IMAGE_BINDING_NAME, i);
            levels[i] = glGetIntegeri(GL_IMAGE_BINDING_LEVEL, i);
            layered[i] = glGetIntegeri(GL_IMAGE_BINDING_LAYERED, i);
            layers[i] = glGetIntegeri(GL_IMAGE_BINDING_LAYER, i);
            access[i] = glGetIntegeri(GL_IMAGE_BINDING_ACCESS, i);
            formats[i] = glGetIntegeri(GL_IMAGE_BINDING_FORMAT, i);
        }
        for (int i = 0; i < buffers.length; i++) {
            buffers[i] = glGetIntegeri(GL_UNIFORM_BUFFER_BINDING, i);
            offsets[i] = glGetInteger64i(GL_UNIFORM_BUFFER_START, i);
            sizes[i] = glGetInteger64i(GL_UNIFORM_BUFFER_SIZE, i);
        }
        return this;
    }

    @Override public void close() {
        glUseProgram(program);
        for (int i = 0; i < textures.length; i++) {
            // Binding texture zero with glBindTextureUnit would clear other targets too.
            glActiveTexture(GL_TEXTURE0 + i);
            glBindTexture(GL_TEXTURE_2D, textures[i]);
            glBindSampler(i, samplers[i]);
        }
        glActiveTexture(active);
        for (int i = 0; i < images.length; i++)
            glBindImageTexture(i, images[i], levels[i], layered[i] != 0, layers[i], access[i], formats[i]);
        for (int i = 0; i < buffers.length; i++) {
            if (sizes[i] > 0 && buffers[i] != 0)
                glBindBufferRange(GL_UNIFORM_BUFFER, i, buffers[i], offsets[i], sizes[i]);
            else glBindBufferBase(GL_UNIFORM_BUFFER, i, buffers[i]);
        }
        glBindBuffer(GL_UNIFORM_BUFFER, uniform);
    }
}
