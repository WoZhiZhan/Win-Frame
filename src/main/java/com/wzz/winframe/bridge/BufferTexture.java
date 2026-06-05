package com.wzz.winframe.bridge;

import java.nio.ByteBuffer;

import org.lwjgl.opengl.GL33;

import com.mojang.blaze3d.platform.GlStateManager;

/**
 * GPU 纹理缓冲区包装（Windows 版只保留 SHM 和单像素路径，移除 DMA-BUF）。
 */
public abstract class BufferTexture {

    public static final int FORMAT_ARGB8888 = 0;
    public static final int FORMAT_XRGB8888 = 1;

    public final int id;
    public final int width;
    public final int height;
    public final int format;

    protected BufferTexture(int width, int height, int format) {
        this.width  = width;
        this.height = height;
        this.format = format;
        this.id     = GlStateManager._genTexture();
    }

    public void release() {
        GlStateManager._deleteTexture(id);
    }

    // ── SHM 缓冲区（PrintWindow DIB 指针）────────────────────────────────────

    public static class ShmBufferTexture extends BufferTexture {

        private int stride;

        public ShmBufferTexture(long ptr, int width, int height, int format, int stride) {
            super(width, height, format);
            this.stride = stride;
            allocAndUpload(ptr);   // 首次：分配显存 + 上传
        }

        private void setupParams() {
            GlStateManager._bindTexture(id);
            GlStateManager._texParameter(GL33.GL_TEXTURE_2D, GL33.GL_TEXTURE_MAX_LEVEL, 0);
            GlStateManager._texParameter(GL33.GL_TEXTURE_2D, GL33.GL_TEXTURE_MIN_FILTER, GL33.GL_LINEAR);
            GlStateManager._texParameter(GL33.GL_TEXTURE_2D, GL33.GL_TEXTURE_MAG_FILTER, GL33.GL_NEAREST);
            GlStateManager._pixelStore(GL33.GL_UNPACK_ROW_LENGTH, stride / 4);
            GlStateManager._pixelStore(GL33.GL_UNPACK_SKIP_PIXELS, 0);
            GlStateManager._pixelStore(GL33.GL_UNPACK_SKIP_ROWS,   0);
            GlStateManager._pixelStore(GL33.GL_UNPACK_ALIGNMENT,   4);
        }

        /** 首次分配显存并上传（glTexImage2D）。 */
        private void allocAndUpload(long ptr) {
            setupParams();
            // GDI DIB 内存布局 [B][G][R][X] == GL_BGRA + GL_UNSIGNED_INT_8_8_8_8_REV
            GL33.nglTexImage2D(GL33.GL_TEXTURE_2D, 0, GL33.GL_RGBA8,
                    width, height, 0,
                    GL33.GL_BGRA, GL33.GL_UNSIGNED_INT_8_8_8_8_REV, ptr);
        }

        /**
         * 复用更新：尺寸/格式不变时只更新像素（glTexSubImage2D），不重新分配显存。
         * 这是关键优化——避免每帧 glTexImage2D 重建纹理。
         */
        public void update(long ptr, int newStride) {
            this.stride = newStride;
            setupParams();
            GL33.nglTexSubImage2D(GL33.GL_TEXTURE_2D, 0, 0, 0,
                    width, height,
                    GL33.GL_BGRA, GL33.GL_UNSIGNED_INT_8_8_8_8_REV, ptr);
        }
    }

    // ── 单像素缓冲区（占位用）────────────────────────────────────────────────

    public static class SinglePixelBufferTexture extends BufferTexture {

        public SinglePixelBufferTexture(byte r, byte g, byte b, byte a) {
            super(1, 1, FORMAT_ARGB8888);
            init(r, g, b, a);
        }

        private void init(byte r, byte g, byte b, byte a) {
            GlStateManager._bindTexture(id);
            GlStateManager._texParameter(GL33.GL_TEXTURE_2D, GL33.GL_TEXTURE_MAX_LEVEL, 0);
            GlStateManager._texParameter(GL33.GL_TEXTURE_2D, GL33.GL_TEXTURE_MIN_FILTER, GL33.GL_NEAREST);
            GlStateManager._texParameter(GL33.GL_TEXTURE_2D, GL33.GL_TEXTURE_MAG_FILTER, GL33.GL_NEAREST);
            GlStateManager._pixelStore(GL33.GL_UNPACK_ROW_LENGTH, 0);
            GlStateManager._pixelStore(GL33.GL_UNPACK_ALIGNMENT,  4);

            ByteBuffer buf = ByteBuffer.allocateDirect(4);
            buf.put(b).put(g).put(r).put(a).rewind();
            GL33.glTexImage2D(GL33.GL_TEXTURE_2D, 0, GL33.GL_RGBA8, 1, 1, 0,
                    GL33.GL_BGRA, GL33.GL_UNSIGNED_INT_8_8_8_8_REV, buf);
        }
    }
}
