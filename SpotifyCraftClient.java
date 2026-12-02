package com.spotifycraft;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class SpotifyCraftClient implements ClientModInitializer {
    public static KeyMapping OPEN_KEY;
    public static KeyMapping LYRICS_KEY;
    private int hudTicks;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("spotifycraft", "main"));

        // If KEYBOARD doesn't compile on your exact 26.3 build, try InputConstants.Type.KEYSYM.
        OPEN_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.spotifycraft.open", InputConstants.Type.KEYBOARD, InputConstants.KEY_P, category));
        LYRICS_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.spotifycraft.lyrics", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, category));

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("spotifycraft", "lyrics_overlay"), new LyricsHud());

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (OPEN_KEY.consumeClick()) {
                if (client.gui.screen() == null) {
                    client.gui.setScreen(new SpotifyScreen());
                }
            }
            while (LYRICS_KEY.consumeClick()) {
                Lyrics.visible = !Lyrics.visible;
            }
            // keep the overlay's now-playing info fresh even when the panel is closed
            if (Lyrics.visible && SpotifyApi.isSignedIn() && client.gui.screen() == null && ++hudTicks % 40 == 0) {
                SpotifyApi.refresh();
            }
        });
    }
}
