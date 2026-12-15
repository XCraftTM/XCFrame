package dev.xcrafttm.xcframe.fabric.media;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
//? if >=26.4 {
/*import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
*///?} else {
import net.minecraft.client.renderer.texture.AbstractTexture;
//?}
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * One image on the GPU with a full mipmap chain, linear filtering and up to 16× anisotropic filtering, so large
 * pictures and fine text stay razor-sharp even when viewed at an angle on a wall. The mip chain is built off-thread
 * with {@link #buildMips}; the constructor (render thread) only uploads.
 */
//? if >=26.4 {
/*public final class MediaTexture implements TextureHandle, AutoCloseable {
*///?} else {
public final class MediaTexture extends AbstractTexture {
//?}

    private static @Nullable GpuSampler sharedMipSampler;
    private static @Nullable GpuSampler sharedSharpMipSampler;

    //? if >=26.4 {
    /*private @Nullable GpuTexture texture;
    private @Nullable GpuTextureView textureView;
    private GpuSampler sampler;
    *///?}
    private final long bytes;
    private boolean mipmapped;

    /** Like the smooth sampler, but magnifies with square pixels (pixel art, block textures). */
    private static GpuSampler sharpSampler(GpuDevice device, boolean mipmapped) {
        if (!mipmapped) {
            return RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                    FilterMode.LINEAR, FilterMode.NEAREST, false);
        }
        if (sharedSharpMipSampler == null) {
            int aniso = Math.clamp(device.getDeviceInfo().limits().maxAnisotropy(), 1, 16);
            sharedSharpMipSampler = device.createSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                    FilterMode.LINEAR, FilterMode.NEAREST, aniso, OptionalDouble.empty());
        }
        return sharedSharpMipSampler;
    }

    /** Registers this smooth-sampled texture under {@code id}. */
    public void register(TextureManager textures, Identifier id) {
        //? if >=26.4 {
        /*textures.registerProvider(id, new ExternalTextureProvider(this, (ignoredId, ignoredPath) -> {}));
        *///?} else {
        textures.register(id, this);
        //?}
    }

    /**
     * Registers the same GPU texture with sharp magnification under a second id so each frame can choose. The sharp
     * view owns nothing: releasing it leaves the shared texture alone (closing the {@link MediaTexture} releases it).
     */
    public void registerSharpView(TextureManager textures, Identifier id) {
        GpuSampler sharp = sharpSampler(RenderSystem.getDevice(), mipmapped);
        //? if >=26.4 {
        /*MediaTexture owner = this;
        TextureHandle viewHandle = new TextureHandle() {
            @Override
            public GpuTextureView textureView() {
                return owner.textureView();
            }

            @Override
            public GpuSampler sampler() {
                return sharp;
            }
        };
        textures.registerProvider(id, new ExternalTextureProvider(viewHandle, (ignoredId, ignoredPath) -> {}));
        *///?} else {
        textures.register(id, sharpView(sharp));
        //?}
    }

    //? if <26.4 {
    private AbstractTexture sharpView(GpuSampler sharp) {
        MediaTexture owner = this;
        return new AbstractTexture() {
            @Override
            public GpuTexture getTexture() {
                return owner.getTexture();
            }

            @Override
            public GpuTextureView getTextureView() {
                return owner.getTextureView();
            }

            @Override
            public GpuSampler getSampler() {
                return sharp;
            }
        };
    }
    //?} else {
    /*@Override
    public GpuTextureView textureView() {
        if (textureView == null) {
            throw new IllegalStateException("Texture has been closed");
        }
        return textureView;
    }

    @Override
    public GpuSampler sampler() {
        return sampler;
    }

    @Override
    public void close() {
        if (textureView != null) {
            textureView.close();
            textureView = null;
        }
        if (texture != null) {
            texture.close();
            texture = null;
        }
    }
    *///?}

    private static GpuSampler mipSampler(GpuDevice device) {
        if (sharedMipSampler == null) {
            int aniso = Math.clamp(device.getDeviceInfo().limits().maxAnisotropy(), 1, 16);
            sharedMipSampler = device.createSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                    FilterMode.LINEAR, FilterMode.LINEAR, aniso, OptionalDouble.empty());
        }
        return sharedMipSampler;
    }

    /** Uploads the levels and closes them. */
    public MediaTexture(String label, List<NativeImage> mips) {
        try {
            NativeImage base = mips.getFirst();
            GpuDevice device = RenderSystem.getDevice();
            this.texture = device.createTexture(label, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                    GpuFormat.RGBA8_UNORM, base.getWidth(), base.getHeight(), 1, mips.size());
            this.textureView = device.createTextureView(this.texture);
            this.mipmapped = mips.size() > 1;
            this.sampler = mips.size() > 1
                    ? mipSampler(device)
                    : RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, false);
            CommandEncoder encoder = device.createCommandEncoder();
            long total = 0;
            for (int i = 0; i < mips.size(); i++) {
                NativeImage level = mips.get(i);
                //? if >=26.4 {
                /*level.writeToGpuTexture(encoder, this.texture, i, 0, 0, 0);
                *///?} else {
                encoder.writeToTexture(this.texture, level, i, 0, 0, 0);
                //?}
                total += (long) level.getWidth() * level.getHeight() * 4;
            }
            this.bytes = total;
        } catch (RuntimeException | Error e) {
            //? if >=26.4 {
            /*close();
            *///?} else {
            releaseTextures();
            //?}
            throw e;
        } finally {
            mips.forEach(NativeImage::close);
        }
    }

    public long bytes() {
        return bytes;
    }

    /** Converts ARGB pixels into a NativeImage plus mip levels. Safe off the render thread. */
    public static List<NativeImage> buildMips(int[] argb, int width, int height) {
        List<NativeImage> levels = new ArrayList<>();
        try {
            NativeImage base = new NativeImage(width, height, false);
            levels.add(base);
            for (int y = 0; y < height; y++) {
                int row = y * width;
                for (int x = 0; x < width; x++) {
                    base.setPixel(x, y, argb[row + x]);
                }
            }
            int count = mipLevels(width, height);
            NativeImage level = base;
            for (int i = 1; i < count; i++) {
                level = downsample(level);
                levels.add(level);
            }
            return levels;
        } catch (RuntimeException | Error e) {
            levels.forEach(NativeImage::close);
            throw e;
        }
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
