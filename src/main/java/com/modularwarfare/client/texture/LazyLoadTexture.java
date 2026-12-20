package com.modularwarfare.client.texture;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.modularwarfare.client.compat.TextureSamplingRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

/**
 * Registers immediately with a 1x1 placeholder; decodes and uploads full image asynchronously.
 * Used for effect / mask / overlay / flash textures that are not force-preloaded at startup.
 */
public class LazyLoadTexture extends AbstractTexture {
    private static final ExecutorService DECODE_POOL = Executors.newFixedThreadPool(2, new ThreadFactory() {
        private final AtomicInteger n = new AtomicInteger();

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "mwf-lazy-tex-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        }
    });

    private final ResourceLocation location;
    private final boolean linearSampling;
    // TextureManager reuses the same object on F3+T. Only the latest decode may publish.
    private volatile int generation;
    private volatile boolean ready;
    private volatile boolean failed;

    public LazyLoadTexture(ResourceLocation location, boolean linearSampling) {
        this.location = location;
        this.linearSampling = linearSampling;
    }

    public boolean isReady() {
        return ready;
    }

    public boolean isFailed() {
        return failed;
    }

    @Override
    public void loadTexture(IResourceManager resourceManager) throws IOException {
        final int request = ++generation;
        boolean keepPrevious = ready && glTextureId != -1;
        int id = getGlTextureId();
        if (!keepPrevious) {
            uploadPlaceholder(id);
            ready = false;
        }
        failed = false;
        TextureSamplingRegistry.register(location, linearSampling);
        DECODE_POOL.execute(() -> decode(resourceManager, request, id));
    }

    @Override
    public void deleteGlTexture() {
        ++generation;
        ready = false;
        failed = false;
        super.deleteGlTexture();
    }

    private void decode(IResourceManager resourceManager, int request, int id) {
        if (request != generation) {
            return;
        }
        final int w, h;
        final int[] pixels;
        try (IResource res = resourceManager.getResource(location)) {
            BufferedImage image = TextureUtil.readBufferedImage(res.getInputStream());
            if (image == null) {
                throw new IOException("null image");
            }
            try {
                w = image.getWidth();
                h = image.getHeight();
                pixels = image.getRGB(0, 0, w, h, null, 0, w);
            } finally {
                image.flush();
            }
        } catch (IOException | RuntimeException e) {
            Minecraft.getMinecraft().addScheduledTask(() -> {
                if (request == generation && glTextureId == id) {
                    if (ready) uploadPlaceholder(id);
                    ready = false;
                    failed = true;
                }
            });
            return;
        }
        if (request != generation) return;
        Minecraft.getMinecraft().addScheduledTask(() -> {
            if (request != generation || glTextureId != id) return;
            try {
                uploadRgba(id, w, h, pixels);
                applyFilter(linearSampling);
                ready = true;
            } catch (RuntimeException e) {
                ready = false;
                failed = true;
                e.printStackTrace();
            }
        });
    }

    private static void uploadPlaceholder(int texId) {
        GlStateManager.bindTexture(texId);
        ByteBuffer buf = org.lwjgl.BufferUtils.createByteBuffer(4);
        buf.put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0);
        buf.flip();
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 1, 1, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
    }

    private static void uploadRgba(int texId, int w, int h, int[] argb) {
        ByteBuffer buf = org.lwjgl.BufferUtils.createByteBuffer(w * h * 4);
        for (int i = 0; i < argb.length; i++) {
            int p = argb[i];
            buf.put((byte) ((p >> 16) & 0xFF));
            buf.put((byte) ((p >> 8) & 0xFF));
            buf.put((byte) (p & 0xFF));
            buf.put((byte) ((p >> 24) & 0xFF));
        }
        buf.flip();
        GlStateManager.bindTexture(texId);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
    }

    private static void applyFilter(boolean linear) {
        int minMag = linear ? GL11.GL_LINEAR : GL11.GL_NEAREST;
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, minMag);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, minMag);
    }
}
