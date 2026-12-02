package com.spotifycraft;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lyrics come from LRCLIB (https://lrclib.net), a free community lyrics database. Spotify's API has no lyrics. */
public final class Lyrics {
    public record Line(long timeMs, String text) {}

    public static volatile boolean visible;
    public static volatile List<Line> synced = List.of();
    public static volatile List<String> plain = List.of();
    public static volatile String state = "";

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final Pattern TS = Pattern.compile("^\\[(\\d+):(\\d+(?:\\.\\d+)?)](.*)$");
    private static volatile String forUri = "";

    private Lyrics() {}

    /** Call every frame while the overlay is visible; fetches once per song. */
    public static void ensure(SpotifyApi.NowPlaying n) {
        if (n == null || n.uri().isEmpty() || n.uri().equals(forUri)) return;
        final String uri = n.uri();
        forUri = uri;
        synced = List.of();
        plain = List.of();
        state = "Loading lyrics...";
        CompletableFuture.runAsync(() -> fetch(n, uri));
    }

    private static void fetch(SpotifyApi.NowPlaying n, String uri) {
        try {
            JsonObject hit = null;
            HttpResponse<String> r = get("https://lrclib.net/api/get?track_name=" + enc(n.title())
                    + "&artist_name=" + enc(n.mainArtist())
                    + "&album_name=" + enc(n.album())
                    + "&duration=" + (n.durationMs() / 1000));
            if (r.statusCode() == 200) {
                hit = JsonParser.parseString(r.body()).getAsJsonObject();
            } else {
                r = get("https://lrclib.net/api/search?track_name=" + enc(n.title()) + "&artist_name=" + enc(n.mainArtist()));
                if (r.statusCode() == 200) {
                    JsonArray arr = JsonParser.parseString(r.body()).getAsJsonArray();
                    if (arr.size() > 0) hit = arr.get(0).getAsJsonObject();
                }
            }
            if (!uri.equals(forUri)) return; // song changed while we were loading

            String s = hit == null ? "" : str(hit, "syncedLyrics");
            String p = hit == null ? "" : str(hit, "plainLyrics");
            if (!s.isEmpty()) {
                synced = parseSynced(s);
                state = "";
            } else if (!p.isEmpty()) {
                plain = p.lines().toList();
                state = "";
            } else {
                state = "No lyrics found";
            }
        } catch (Exception e) {
            if (uri.equals(forUri)) state = "Couldn't load lyrics";
        }
    }

    private static List<Line> parseSynced(String lrc) {
        List<Line> out = new ArrayList<>();
        for (String raw : lrc.split("\n")) {
            Matcher m = TS.matcher(raw.trim());
            if (!m.matches()) continue;
            long ms = (long) ((Integer.parseInt(m.group(1)) * 60 + Double.parseDouble(m.group(2))) * 1000);
            out.add(new Line(ms, m.group(3).trim()));
        }
        return out;
    }

    private static HttpResponse<String> get(String url) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", "SpotifyCraft/1.0 (Minecraft Fabric mod)")
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
