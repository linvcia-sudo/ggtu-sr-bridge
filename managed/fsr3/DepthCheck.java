package ggtusr.fsr3;

import static org.lwjgl.opengl.GL45C.*;

/** Never block on a depth readback or interpret a clear sky as a failed pack. */
final class DepthCheck implements AutoCloseable {
    private final int shader;
    private final int buffer = glCreateBuffers();
    private final int[] result = new int[1];
    private long fence;
    private int delay, invalid;
    private boolean valid, empty;

    DepthCheck(int shader) {
        this.shader = shader;
        glNamedBufferData(buffer, 4L, GL_STREAM_READ);
    }

    void reset() {
        if (fence != 0) glDeleteSync(fence);
        fence = 0;
        valid = empty = false;
        delay = invalid = 0;
    }

    boolean valid() { return valid; }
    boolean empty() { return empty; }

    void sample(int depth, int point) {
        if (fence != 0) {
            int ready = glClientWaitSync(fence, 0, 0);
            if (ready == GL_TIMEOUT_EXPIRED) return;
            glDeleteSync(fence);
            fence = 0;
            if (ready == GL_WAIT_FAILED) throw new IllegalStateException("Depth check fence failed");
            glGetNamedBufferSubData(buffer, 0, result);
            valid = (result[0] & 1) != 0;
            empty = result[0] == 2;
            invalid = result[0] == 0 ? invalid + 1 : 0;
            if (invalid >= 3) throw new IllegalStateException("World depth is invalid or zero on three checks");
            delay = valid ? 60 : 8;
        }
        if (delay-- > 0) return;
        int binding = glGetInteger(GL_SHADER_STORAGE_BUFFER_BINDING);
        int id = glGetIntegeri(GL_SHADER_STORAGE_BUFFER_BINDING, 0);
        long start = glGetInteger64i(GL_SHADER_STORAGE_BUFFER_START, 0);
        long size = glGetInteger64i(GL_SHADER_STORAGE_BUFFER_SIZE, 0);
        try {
            // The surrounding ComputeState restores program, sampler and texture.
            glUseProgram(shader);
            glBindTextureUnit(0, depth);
            glBindSampler(0, point);
            glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 0, buffer);
            glDispatchCompute(1, 1, 1);
            glMemoryBarrier(GL_BUFFER_UPDATE_BARRIER_BIT);
            fence = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        } finally {
            if (id != 0 && size > 0) glBindBufferRange(GL_SHADER_STORAGE_BUFFER, 0, id, start, size);
            else glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 0, id);
            glBindBuffer(GL_SHADER_STORAGE_BUFFER, binding);
        }
    }

    @Override public void close() {
        reset();
        glDeleteBuffers(buffer);
    }
}
