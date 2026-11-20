package dev.xcrafttm.xcframe.fabric.media;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.AbstractTexture;

/**
 * One image on the GPU with a full mipmap chain and linear filtering, so large pictures stay smooth from far away
 * instead of shimmering like vanilla's nearest-filtered textures. The mip chain is built off-thread with
 * {@link #buildMips}; the constructor (render thread) only uploads.
 */
public final class MediaTexture extends AbstractTexture {

    private final long bytes;

    /** Uploads the levels and closes them. */
    public MediaTexture(String label, List<NativeImage> mips) {
        NativeImage base = mips.getFirst();
        GpuDevice device = RenderSystem.getDevice();
        this.texture = device.createTexture(label, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                GpuFormat.RGBA8_UNORM, base.getWidth(), base.getHeight(), 1, mips.size());
        this.textureView = device.createTextureView(this.texture);
        this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, mips.size() > 1);
        CommandEncoder encoder = device.createCommandEncoder();
        long total = 0;
        for (int i = 0; i < mips.size(); i++) {
            NativeImage level = mips.get(i);
            encoder.writeToTexture(this.texture, level, i, 0, 0, 0);
            total += (long) level.getWidth() * level.getHeight() * 4;
        }
        mips.forEach(NativeImage::close);
        this.bytes = total;
    }

    public long bytes() {
        return bytes;
    }

    /** Converts ARGB pixels into a NativeImage plus mip levels. Safe off the render thread. */
    public static List<NativeImage> buildMips(int[] argb, int width, int height) {
        NativeImage base = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) {
            int row = y * width;
            for (int x = 0; x < width; x++) {
                base.setPixel(x, y, argb[row + x]);
            }
        }
        List<NativeImage> levels = new ArrayList<>();
        levels.add(base);
        int count = mipLevels(width, height);
        NativeImage level = base;
        for (int i = 1; i < count; i++) {
            level = downsample(level);
            levels.add(level);
        }
        return levels;
    }

    static int mipLevels(int width, int height) {
        int levels = 1;
        int size = Math.min(width, height);
        while (size > 8 && levels < 8) {
            size /= 2;
            levels++;
        }
        return levels;
    }

    /** 2×2 box filter, alpha-weighted so transparent edges do not turn dark. */
    private static NativeImage downsample(NativeImage src) {
        int w = Math.max(1, src.getWidth() / 2);
        int h = Math.max(1, src.getHeight() / 2);
        NativeImage dst = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                long a = 0;
                long r = 0;
                long g = 0;
                long b = 0;
                for (int dy = 0; dy < 2; dy++) {
                    for (int dx = 0; dx < 2; dx++) {
                        int sx = Math.min(src.getWidth() - 1, x * 2 + dx);
                        int sy = Math.min(src.getHeight() - 1, y * 2 + dy);
                        int p = src.getPixel(sx, sy);
                        int pa = p >>> 24;
                        a += pa;
                        r += (long) ((p >> 16) & 0xFF) * pa;
                        g += (long) ((p >> 8) & 0xFF) * pa;
                        b += (long) (p & 0xFF) * pa;
                    }
                }
                int argb = a == 0 ? 0 : (int) ((a / 4) << 24 | (r / a) << 16 | (g / a) << 8 | (b / a));
                dst.setPixel(x, y, argb);
            }
        }
        return dst;
    }
}
