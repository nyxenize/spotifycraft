package com.spotifycraft;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Top-right overlay: album cover, title/artist, then the lyrics around the current line. */
public class LyricsHud implements HudElement {
    private static final int BOX_W = 210;

    private record Row(String text, int color, boolean current) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
        if (!Lyrics.visible) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        Theme t = Config.INSTANCE.theme();
        SpotifyApi.NowPlaying n = SpotifyApi.now;
        Lyrics.ensure(n);

        int textW = BOX_W - 20;
        long prog = 0;
        if (n != null) {
            prog = n.progressMs() + (n.playing() ? System.currentTimeMillis() - n.fetchedAt() : 0);
            prog = Math.max(0, Math.min(prog, n.durationMs()));
        }

        List<Row> rows = new ArrayList<>();
        List<Lyrics.Line> synced = Lyrics.synced;
        List<String> plain = Lyrics.plain;
        if (n == null) {
            rows.add(new Row("Nothing playing", t.sub, false));
        } else if (!synced.isEmpty()) {
            int idx = -1;
            for (int i = 0; i < synced.size(); i++) {
                if (synced.get(i).timeMs() <= prog + 250) idx = i; else break;
            }
            if (idx > 0) rows.add(new Row(trim(font, syncedText(synced, idx - 1), textW), t.sub, false));
            if (idx >= 0) {
                for (String s : wrap(font, syncedText(synced, idx), textW, 2)) rows.add(new Row(s, t.text, true));
            } else {
                rows.add(new Row("...", t.sub, false));
            }
            for (int k = 1; k <= 2; k++) {
                if (idx + k < synced.size()) rows.add(new Row(trim(font, syncedText(synced, idx + k), textW), t.sub, false));
            }
        } else if (!plain.isEmpty()) {
            // no timestamps available: scroll roughly in step with the song
            int idx = n.durationMs() > 0 ? (int) (plain.size() * (prog / (double) n.durationMs())) : 0;
            idx = Math.max(0, Math.min(plain.size() - 1, idx));
            for (int i = idx - 1; i <= idx + 2; i++) {
                if (i < 0 || i >= plain.size()) continue;
                rows.add(new Row(trim(font, plain.get(i), textW), i == idx ? t.text : t.sub, i == idx));
            }
        } else {
            rows.add(new Row(Lyrics.state.isEmpty() ? "No lyrics" : Lyrics.state, t.sub, false));
        }

        int h = 6 + 48 + 9 + rows.size() * 10 + 6;
        int x = mc.getWindow().getGuiScaledWidth() - BOX_W - 6;
        int y = 6;

        g.fill(x - 1, y - 1, x + BOX_W + 1, y + h + 1, t.accent);
        g.fill(x, y, x + BOX_W, y + h, (t.bg & 0x00FFFFFF) | 0xE6000000);

        // cover, with the title and artist next to it
        Identifier art = n == null ? null : AlbumArt.get(n.artUrl());
        if (art != null) AlbumArt.draw(g, art, x + 6, y + 6, 48);
        else g.fill(x + 6, y + 6, x + 54, y + 54, t.panel);

        int tx = x + 62;
        String title = n == null ? "Nothing playing" : n.title();
        String artist = n == null ? "" : n.artist();
        g.text(font, trim(font, title, BOX_W - 68), tx, y + 10, t.accent, true);
        g.text(font, trim(font, artist, BOX_W - 68), tx, y + 22, t.sub, true);
        if (n != null && n.durationMs() > 0) {
            int bw = BOX_W - 68;
            g.fill(tx, y + 42, tx + bw, y + 45, t.panel);
            g.fill(tx, y + 42, tx + (int) (bw * (prog / (double) n.durationMs())), y + 45, t.accent);
        }

        // lyrics under the title
        g.fill(x + 6, y + 58, x + BOX_W - 6, y + 59, t.panel);
        int ry = y + 64;
        for (Row r : rows) {
            if (r.current()) g.fill(x + 6, ry - 1, x + 8, ry + 9, t.accent);
            g.text(font, r.text(), x + 12, ry, r.color(), true);
            ry += 10;
        }
    }

    private static String syncedText(List<Lyrics.Line> lines, int i) {
        String s = lines.get(i).text();
        return s.isBlank() ? "..." : s;
    }

    private static String trim(Font font, String s, int maxWidth) {
        if (font.width(s) <= maxWidth) return s;
        while (!s.isEmpty() && font.width(s + "...") > maxWidth) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    private static List<String> wrap(Font font, String s, int maxWidth, int maxLines) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : s.split(" ")) {
            String test = cur.isEmpty() ? word : cur + " " + word;
            if (font.width(test) > maxWidth && !cur.isEmpty()) {
                out.add(cur.toString());
                cur = new StringBuilder(word);
            } else {
                cur = new StringBuilder(test);
            }
        }
        if (!cur.isEmpty()) out.add(cur.toString());
        if (out.size() > maxLines) {
            List<String> cut = new ArrayList<>(out.subList(0, maxLines));
            cut.set(maxLines - 1, trim(font, cut.get(maxLines - 1) + " ...", maxWidth));
            return cut;
        }
        return out;
    }
}
