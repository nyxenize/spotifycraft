package com.spotifycraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class SpotifyScreen extends Screen {
    private static final int W = 340, H = 232;

    private int px, py, ticks;
    private EditBox clientField, searchField;
    private ThemedButton themeBtn, lyricsBtn, connectBtn, prevBtn, playBtn, nextBtn, goBtn;
    private VolumeSlider volume;
    private final ThemedButton[] resultBtns = new ThemedButton[5];
    private final SpotifyApi.Track[] results = new SpotifyApi.Track[5];
    /** Widgets in draw order. We draw them ourselves (see extractRenderState) to skip the vanilla background. */
    private final List<AbstractWidget> widgets = new ArrayList<>();

    public SpotifyScreen() {
        super(Component.literal("SpotifyCraft"));
    }

    private <T extends AbstractWidget> T add(T widget) {
        widgets.add(widget);
        addWidget(widget); // registers for mouse/keyboard events
        return widget;
    }

    @Override
    protected void init() {
        widgets.clear();
        px = (width - W) / 2;
        py = (height - H) / 2;
        Config cfg = Config.INSTANCE;

        themeBtn = add(new ThemedButton(px + W - 96, py + 6, 90, 14,
                Component.literal(cfg.theme().label), 0, () -> {
            cfg.theme = cfg.theme().next().name();
            cfg.save();
            themeBtn.setMessage(Component.literal(cfg.theme().label));
        }));

        lyricsBtn = add(new ThemedButton(px + W - 96 - 56, py + 6, 50, 14,
                Component.literal("Lyrics"), 0, () -> Lyrics.visible = !Lyrics.visible));

        // --- not signed in
        clientField = add(new EditBox(font, px + 12, py + 92, W - 24, 16, Component.literal("Client ID")));
        clientField.setMaxLength(64);
        clientField.setValue(cfg.clientId);
        clientField.setHint(Component.literal("Paste your Spotify Client ID"));
        connectBtn = add(new ThemedButton(px + (W - 150) / 2, py + 116, 150, 18,
                Component.literal("Connect Spotify"), 1, () -> SpotifyApi.startLogin(clientField.getValue())));

        // --- signed in
        prevBtn = add(new ThemedButton(px + 75, py + 78, 55, 18, Component.literal("|<"), 0, SpotifyApi::previous));
        playBtn = add(new ThemedButton(px + 135, py + 78, 70, 18, Component.literal("Play"), 1, SpotifyApi::togglePlay));
        nextBtn = add(new ThemedButton(px + 210, py + 78, 55, 18, Component.literal(">|"), 0, SpotifyApi::next));
        volume = add(new VolumeSlider(px + 40, py + 103, W - 52, 10));

        searchField = add(new EditBox(font, px + 12, py + 120, W - 24 - 56, 16, Component.literal("Search")));
        searchField.setMaxLength(100);
        searchField.setHint(Component.literal("Search songs..."));
        goBtn = add(new ThemedButton(px + W - 12 - 50, py + 120, 50, 16, Component.literal("Search"), 1, this::doSearch));

        for (int i = 0; i < resultBtns.length; i++) {
            final int idx = i;
            resultBtns[i] = add(new ThemedButton(px + 12, py + 142 + i * 13, W - 24, 12,
                    Component.literal(""), 2, () -> {
                if (results[idx] != null) SpotifyApi.play(results[idx].uri());
            }));
            if (results[i] != null) setResultLabel(i, results[i]);
        }
        if (SpotifyApi.isSignedIn()) SpotifyApi.refresh();
    }

    private void doSearch() {
        String q = searchField.getValue().trim();
        if (q.isEmpty()) return;
        SpotifyApi.search(q, list -> Minecraft.getInstance().execute(() -> showResults(list)));
    }

    private void showResults(List<SpotifyApi.Track> list) {
        for (int i = 0; i < results.length; i++) {
            results[i] = i < list.size() ? list.get(i) : null;
            if (results[i] != null) setResultLabel(i, results[i]);
        }
    }

    private void setResultLabel(int i, SpotifyApi.Track t) {
        String label = t.name() + (t.artist().isEmpty() ? "" : "  -  " + t.artist());
        resultBtns[i].setMessage(Component.literal(trim(font, label, W - 36)));
    }

    @Override
    public void tick() {
        super.tick();
        if (SpotifyApi.isSignedIn() && ticks++ % 40 == 0) SpotifyApi.refresh();

        // send the volume only after the slider has been still for a moment
        if (volume.dirty && System.currentTimeMillis() - volume.lastChange > 350) {
            volume.dirty = false;
            SpotifyApi.setVolume((int) Math.round(volume.value * 100));
        }
        SpotifyApi.NowPlaying n = SpotifyApi.now;
        if (n != null && !volume.isBusy() && n.volume() >= 0) volume.value = n.volume() / 100.0;
    }

    @Override
    public boolean isPauseScreen() {
        return false; // keep the world running while the panel is open
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (searchField.isFocused() && searchField.visible) {
                doSearch();
                return true;
            }
            if (clientField.isFocused() && clientField.visible) {
                SpotifyApi.startLogin(clientField.getValue());
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        Theme t = Config.INSTANCE.theme();
        boolean in = SpotifyApi.isSignedIn();
        SpotifyApi.NowPlaying n = SpotifyApi.now;

        clientField.setVisible(!in);
        connectBtn.visible = !in;
        lyricsBtn.visible = in;
        lyricsBtn.style = Lyrics.visible ? 1 : 0;
        prevBtn.visible = in;
        playBtn.visible = in;
        nextBtn.visible = in;
        volume.visible = in;
        goBtn.visible = in;
        searchField.setVisible(in);
        for (int i = 0; i < resultBtns.length; i++) resultBtns[i].visible = in && results[i] != null;
        playBtn.setMessage(Component.literal(n != null && n.playing() ? "Pause" : "Play"));

        // our own backdrop instead of the vanilla one
        g.fill(0, 0, width, height, 0x99000000);
        g.fill(px - 2, py - 2, px + W + 2, py + H + 2, t.accent);
        g.fill(px, py, px + W, py + H, t.bg);
        drawParticles(g, t);
        if (t == Theme.CHRISTMAS) drawGarland(g);

        for (AbstractWidget w : widgets) w.extractRenderState(g, mx, my, delta);

        text(g, "SpotifyCraft", px + 12, py + 10, t.accent);
        if (!t.greeting.isEmpty()) text(g, t.greeting, px + 88, py + 10, t.sub);
        g.fill(px + 8, py + 26, px + W - 8, py + 27, t.panel);

        if (!in) {
            String[] lines = {
                    "1. Create an app at developer.spotify.com/dashboard",
                    "2. Add this redirect URI: " + SpotifyApi.REDIRECT_URI,
                    "3. Paste its Client ID below and press Connect",
                    "Needs Spotify Premium, and the Spotify app open somewhere."
            };
            for (int i = 0; i < lines.length; i++) text(g, lines[i], px + 12, py + 34 + i * 12, t.sub);
        } else {
            String title = n == null ? "Nothing playing" : n.title();
            String artist = n == null ? "Start something in Spotify, or search below" : n.artist();

            int artSize = 40;
            int tx = px + 12 + artSize + 8;
            Identifier art = n == null ? null : AlbumArt.get(n.artUrl());
            if (art != null) AlbumArt.draw(g, art, px + 12, py + 32, artSize);
            else g.fill(px + 12, py + 32, px + 12 + artSize, py + 32 + artSize, t.panel);

            text(g, trim(font, title, px + W - 12 - tx), tx, py + 34, t.text);
            text(g, trim(font, artist, px + W - 12 - tx), tx, py + 46, t.sub);

            int bx = tx, bw = px + W - 12 - tx, by = py + 60;
            g.fill(bx, by, bx + bw, by + 4, t.panel);
            if (n != null && n.durationMs() > 0) {
                long prog = n.progressMs() + (n.playing() ? System.currentTimeMillis() - n.fetchedAt() : 0);
                prog = Mth.clamp(prog, 0, n.durationMs());
                g.fill(bx, by, bx + (int) (bw * (prog / (double) n.durationMs())), by + 4, t.accent);
                text(g, fmt(prog), bx, py + 66, t.sub);
                String total = fmt(n.durationMs());
                text(g, total, bx + bw - font.width(total), py + 66, t.sub);
            }
            text(g, "Vol", px + 12, py + 104, t.sub);
        }

        String status = SpotifyApi.status;
        if (!status.isEmpty()) text(g, trim(font, status, W - 24), px + 12, py + H - 12, t.sub);
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, s, x, y, color, true);
    }

    private static String trim(Font font, String s, int maxWidth) {
        if (font.width(s) <= maxWidth) return s;
        while (!s.isEmpty() && font.width(s + "...") > maxWidth) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    private static String fmt(long ms) {
        long s = ms / 1000;
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    private void drawParticles(GuiGraphicsExtractor g, Theme t) {
        if (t.particleMode == 0) return;
        g.enableScissor(px, py, px + W, py + H);
        long now = System.currentTimeMillis();
        for (int i = 0; i < 45; i++) {
            double rx = frac(Math.sin(i * 12.9898) * 43758.5453);
            double rs = 0.6 + frac(Math.sin(i * 78.233) * 12345.678);
            double ro = frac(Math.sin(i * 39.346) * 9999.123);
            double prog = (now * 0.00015 * rs + ro) % 1.0;
            int x = px + (int) (rx * W + Math.sin(now * 0.0015 * rs + i) * 5);
            int y = t.particleMode == 1 ? py + (int) (prog * H) : py + H - (int) (prog * H);
            int s = (i % 4 == 0) ? 2 : 1;
            g.fill(x, y, x + s, y + s, (t.particleColor & 0x00FFFFFF) | 0xCC000000);
        }
        g.disableScissor();
    }

    private void drawGarland(GuiGraphicsExtractor g) {
        long phase = System.currentTimeMillis() / 400;
        for (int x = 0, i = 0; x < W; x += 10, i++) {
            g.fill(px + x, py, Math.min(px + x + 10, px + W), py + 3, i % 2 == 0 ? 0xFFD62F2F : 0xFF2E9B4F);
            if ((phase + i) % 2 == 0) g.fill(px + x + 4, py + 4, px + x + 6, py + 6, 0xFFFFE066);
        }
    }

    private static double frac(double v) {
        return v - Math.floor(v);
    }

    // ------------------------------------------------------------ widgets

    /** style: 0 = panel button, 1 = accent-filled, 2 = left-aligned list row */
    static class ThemedButton extends AbstractWidget {
        private final Runnable action;
        int style;

        ThemedButton(int x, int y, int w, int h, Component label, int style, Runnable action) {
            super(x, y, w, h, label);
            this.style = style;
            this.action = action;
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            Theme t = Config.INSTANCE.theme();
            int bg = style == 1 ? t.accent : t.panel;
            if (isHovered()) bg = brighten(bg);
            g.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), bg);
            Font font = Minecraft.getInstance().font;
            int ty = getY() + (getHeight() - 8) / 2;
            int tx = style == 2 ? getX() + 4 : getX() + (getWidth() - font.width(getMessage())) / 2;
            g.text(font, getMessage(), tx, ty, t.text, true);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            action.run();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
        }

        private static int brighten(int argb) {
            int r = Math.min(255, ((argb >> 16) & 0xFF) + 32);
            int g = Math.min(255, ((argb >> 8) & 0xFF) + 32);
            int b = Math.min(255, (argb & 0xFF) + 32);
            return 0xFF000000 | (r << 16) | (g << 8) | b;
        }
    }

    static class VolumeSlider extends AbstractWidget {
        double value = 0.5;
        boolean dirty;
        long lastChange;

        VolumeSlider(int x, int y, int w, int h) {
            super(x, y, w, h, Component.literal("Volume"));
        }

        boolean isBusy() {
            return dirty || System.currentTimeMillis() - lastChange < 1500;
        }

        private void setFromMouse(double mx) {
            value = Mth.clamp((mx - getX()) / (double) getWidth(), 0.0, 1.0);
            dirty = true;
            lastChange = System.currentTimeMillis();
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            Theme t = Config.INSTANCE.theme();
            int midY = getY() + getHeight() / 2;
            g.fill(getX(), midY - 2, getX() + getWidth(), midY + 2, t.panel);
            int filled = (int) (getWidth() * value);
            g.fill(getX(), midY - 2, getX() + filled, midY + 2, t.accent);
            g.fill(getX() + filled - 2, getY(), getX() + filled + 2, getY() + getHeight(), t.text);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            setFromMouse(event.x());
        }

        @Override
        protected void onDrag(MouseButtonEvent event, double dx, double dy) {
            setFromMouse(event.x());
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
        }
    }
}
