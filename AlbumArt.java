package com.spotifycraft;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;

/** Downloads the current album cover and keeps it as one GPU texture. */
public final class AlbumArt {
    public static final int SIZE = 128;
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private static volatile String loadedUrl = "";
    private static volatile String requestedUrl = "";
    private static volatile Identifier texture;
    private static int counter;

    private AlbumArt() {}

    /** Returns the texture for this cover once it has loaded, otherwise null (and starts loading it). */
    public static Identifier get(String url) {
        if (url == null || url.isEmpty()) return null;
        if (url.equals(loadedUrl)) return texture;
        if (!url.equals(requestedUrl)) {
            requestedUrl = url;
            CompletableFuture.runAsync(() -> load(url));
        }
        return null;
    }

    public static void draw(GuiGraphicsExtractor g, Identifier tex, int x, int y, int size) {
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0, 0, size, size, SIZE, SIZE, SIZE, SIZE);
    }

    private static void load(String url) {
        try {
            HttpResponse<byte[]> r = HTTP.send(HttpRequest.newBuilder(URI.create(url)).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            if (r.statusCode() != 200) return;
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(r.body()));
            if (src == null) return;

            // downscale smoothly (GUI blits use nearest-neighbour, so big covers look jagged otherwise)
            BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = out.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2.drawImage(src, 0, 0, SIZE, SIZE, null);
            g2.dispose();

            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(out, "png", png);
            NativeImage image = NativeImage.read(new ByteArrayInputStream(png.toByteArray()));
            Minecraft.getInstance().execute(() -> install(url, image));
        } catch (Exception ignored) {
            // leave the placeholder; requestedUrl stays set so we don't retry every frame
        }
    }

    private static void install(String url, NativeImage image) {
        Minecraft mc = Minecraft.getInstance();
        Identifier id = Identifier.fromNamespaceAndPath("spotifycraft", "album_art/" + (counter++));
        mc.getTextureManager().register(id, new DynamicTexture(() -> "spotifycraft album art", image));
        Identifier old = texture;
        texture = id;
        loadedUrl = url;
        if (old != null) mc.getTextureManager().release(old);
    }
}
