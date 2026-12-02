package com.spotifycraft;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.Util;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Thin Spotify Web API remote control (PKCE login, no client secret needed).
 * Audio plays in the Spotify app on one of your devices; this mod only controls it.
 */
public final class SpotifyApi {
    public static final String REDIRECT_URI = "http://127.0.0.1:8888/callback";
    private static final String SCOPES = "user-read-playback-state user-modify-playback-state user-read-currently-playing";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final AtomicBoolean POLLING = new AtomicBoolean();

    public record Track(String name, String artist, String uri) {}

    public record NowPlaying(String title, String artist, String mainArtist, String album, String uri, String artUrl,
                             int progressMs, int durationMs, boolean playing, int volume, long fetchedAt) {
        NowPlaying withPlaying(boolean p) {
            long now = System.currentTimeMillis();
            int prog = playing ? (int) Math.min(durationMs, progressMs + (now - fetchedAt)) : progressMs;
            return new NowPlaying(title, artist, mainArtist, album, uri, artUrl, prog, durationMs, p, volume, now);
        }
    }

    public static volatile NowPlaying now;
    public static volatile String status = "";

    private SpotifyApi() {}

    public static boolean isSignedIn() {
        return !Config.INSTANCE.refreshToken.isEmpty();
    }

    // ---------------------------------------------------------------- login

    public static void startLogin(String clientId) {
        Config cfg = Config.INSTANCE;
        cfg.clientId = clientId.trim();
        cfg.save();
        if (cfg.clientId.isEmpty()) {
            status = "Paste your Spotify Client ID first.";
            return;
        }
        final ServerSocket server;
        try {
            server = new ServerSocket(8888, 5, InetAddress.getByName("127.0.0.1"));
            server.setSoTimeout(180_000);
        } catch (IOException e) {
            status = "Port 8888 is busy. Close whatever uses it and retry.";
            return;
        }

        String verifier = randomString(64);
        String state = randomString(16);
        String challenge = base64Url(sha256(verifier));
        String url = "https://accounts.spotify.com/authorize"
                + "?client_id=" + enc(cfg.clientId)
                + "&response_type=code"
                + "&redirect_uri=" + enc(REDIRECT_URI)
                + "&code_challenge_method=S256"
                + "&code_challenge=" + challenge
                + "&state=" + state
                + "&scope=" + enc(SCOPES);

        status = "Finish logging in in your browser...";
        CompletableFuture.runAsync(() -> {
            try (server) {
                while (true) {
                    Socket s;
                    try {
                        s = server.accept();
                    } catch (IOException timeout) {
                        status = "Login timed out.";
                        return;
                    }
                    try (s) {
                        s.setSoTimeout(5000);
                        BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                        String line = in.readLine();
                        if (line == null || !line.startsWith("GET /callback")) {
                            respond(s, "404 Not Found", "");
                            continue;
                        }
                        Map<String, String> params = parseQuery(line);
                        boolean ok = params.containsKey("code") && state.equals(params.get("state"));
                        respond(s, "200 OK", "<html><body style='font-family:sans-serif;text-align:center;margin-top:80px'>"
                                + (ok ? "<h2>Spotify connected!</h2><p>You can close this tab and go back to Minecraft.</p>"
                                      : "<h2>Login failed</h2><p>Go back to Minecraft and try again.</p>")
                                + "</body></html>");
                        if (!ok) {
                            status = "Login cancelled or failed.";
                            return;
                        }
                        tokenRequest("grant_type=authorization_code"
                                + "&code=" + enc(params.get("code"))
                                + "&redirect_uri=" + enc(REDIRECT_URI)
                                + "&client_id=" + enc(cfg.clientId)
                                + "&code_verifier=" + verifier);
                        status = "";
                        refresh();
                        return;
                    } catch (IOException ignored) {
                        // stray connection (browser pre-connect); keep waiting
                    }
                }
            } catch (Exception e) {
                status = "Login failed: " + e.getMessage();
            }
        });

        try {
            Util.getPlatform().openUri(URI.create(url));
        } catch (Exception e) {
            status = "Couldn't open your browser.";
        }
    }

    private static void respond(Socket s, String statusLine, String html) throws IOException {
        byte[] body = html.getBytes(StandardCharsets.UTF_8);
        OutputStream o = s.getOutputStream();
        o.write(("HTTP/1.1 " + statusLine + "\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "
                + body.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        o.write(body);
        o.flush();
    }

    private static Map<String, String> parseQuery(String requestLine) {
        Map<String, String> map = new HashMap<>();
        String[] parts = requestLine.split(" ");
        if (parts.length < 2) return map;
        int q = parts[1].indexOf('?');
        if (q < 0) return map;
        for (String pair : parts[1].substring(q + 1).split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                map.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
            }
        }
        return map;
    }

    private static synchronized void tokenRequest(String form) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://accounts.spotify.com/api/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            if (res.statusCode() == 400 && form.startsWith("grant_type=refresh_token")) {
                Config.INSTANCE.refreshToken = "";
                Config.INSTANCE.save();
            }
            throw new IOException("token error " + res.statusCode());
        }
        JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
        Config c = Config.INSTANCE;
        c.accessToken = o.get("access_token").getAsString();
        if (o.has("refresh_token") && !o.get("refresh_token").isJsonNull()) {
            c.refreshToken = o.get("refresh_token").getAsString();
        }
        c.expiresAt = System.currentTimeMillis() + (o.get("expires_in").getAsLong() - 60) * 1000;
        c.save();
    }

    private static void ensureToken() throws Exception {
        Config c = Config.INSTANCE;
        if (System.currentTimeMillis() < c.expiresAt && !c.accessToken.isEmpty()) return;
        if (c.refreshToken.isEmpty()) throw new IOException("not signed in");
        tokenRequest("grant_type=refresh_token&refresh_token=" + enc(c.refreshToken)
                + "&client_id=" + enc(c.clientId));
    }

    // ------------------------------------------------------------- requests

    private static HttpResponse<String> call(String method, String path, String body) throws Exception {
        ensureToken();
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("https://api.spotify.com/v1" + path))
                .header("Authorization", "Bearer " + Config.INSTANCE.accessToken);
        if (body != null) b.header("Content-Type", "application/json");
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Fire-and-forget player command, then refresh the display. */
    private static void act(String method, String path, String body) {
        CompletableFuture.runAsync(() -> {
            try {
                HttpResponse<String> r = call(method, path, body);
                if (r.statusCode() == 404 && transferToFirstDevice()) {
                    r = call(method, path, body);
                }
                int s = r.statusCode();
                if (s == 404) status = "No device found. Open Spotify on your PC or phone first.";
                else if (s == 403) status = "Spotify Premium is required for playback control.";
                else if (s == 429) status = "Spotify rate limit hit. Slow down a bit.";
                else if (s >= 400) status = "Spotify error " + s;
                else status = "";
                Thread.sleep(350);
                refresh();
            } catch (Exception e) {
                status = "Can't reach Spotify.";
            }
        });
    }

    private static boolean transferToFirstDevice() throws Exception {
        HttpResponse<String> r = call("GET", "/me/player/devices", null);
        if (r.statusCode() != 200) return false;
        JsonArray devices = JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("devices");
        if (devices == null || devices.isEmpty()) return false;
        String id = devices.get(0).getAsJsonObject().get("id").getAsString();
        return call("PUT", "/me/player", "{\"device_ids\":[\"" + id + "\"],\"play\":false}").statusCode() < 300;
    }

    public static void refresh() {
        if (!isSignedIn() || !POLLING.compareAndSet(false, true)) return;
        CompletableFuture.runAsync(() -> {
            try {
                HttpResponse<String> r = call("GET", "/me/player", null);
                if (r.statusCode() == 200) {
                    now = parseState(JsonParser.parseString(r.body()).getAsJsonObject());
                } else if (r.statusCode() == 204) {
                    now = null;
                } else if (r.statusCode() == 429) {
                    status = "Spotify rate limit hit.";
                }
            } catch (Exception e) {
                status = "Can't reach Spotify.";
            } finally {
                POLLING.set(false);
            }
        });
    }

    private static NowPlaying parseState(JsonObject o) {
        String title = "Nothing playing", artist = "", mainArtist = "", album = "", uri = "", artUrl = "";
        int duration = 0;
        JsonElement itemEl = o.get("item");
        if (itemEl != null && itemEl.isJsonObject()) {
            JsonObject item = itemEl.getAsJsonObject();
            title = str(item, "name", title);
            uri = str(item, "uri", "");
            duration = intOr(item, "duration_ms", 0);
            if (item.has("artists") && item.get("artists").isJsonArray()) {
                List<String> names = new ArrayList<>();
                for (JsonElement a : item.getAsJsonArray("artists")) {
                    if (a.isJsonObject()) names.add(str(a.getAsJsonObject(), "name", ""));
                }
                artist = String.join(", ", names);
                if (!names.isEmpty()) mainArtist = names.get(0);
            }
            if (item.has("album") && item.get("album").isJsonObject()) {
                JsonObject alb = item.getAsJsonObject("album");
                album = str(alb, "name", "");
                if (alb.has("images") && alb.get("images").isJsonArray()) {
                    JsonArray imgs = alb.getAsJsonArray("images");
                    if (imgs.size() > 0 && imgs.get(imgs.size() > 1 ? 1 : 0).isJsonObject()) {
                        // images are listed largest first; the second (about 300px) is plenty
                        artUrl = str(imgs.get(imgs.size() > 1 ? 1 : 0).getAsJsonObject(), "url", "");
                    }
                }
            }
        }
        int volume = -1;
        if (o.has("device") && o.get("device").isJsonObject()) {
            volume = intOr(o.getAsJsonObject("device"), "volume_percent", -1);
        }
        boolean playing = o.has("is_playing") && o.get("is_playing").getAsBoolean();
        return new NowPlaying(title, artist, mainArtist, album, uri, artUrl,
                intOr(o, "progress_ms", 0), duration, playing, volume, System.currentTimeMillis());
    }

    // -------------------------------------------------------------- actions

    public static void togglePlay() {
        NowPlaying n = now;
        if (n != null && n.playing()) {
            now = n.withPlaying(false);
            act("PUT", "/me/player/pause", null);
        } else {
            if (n != null) now = n.withPlaying(true);
            act("PUT", "/me/player/play", null);
        }
    }

    public static void next() { act("POST", "/me/player/next", null); }

    public static void previous() { act("POST", "/me/player/previous", null); }

    public static void setVolume(int percent) {
        act("PUT", "/me/player/volume?volume_percent=" + Math.max(0, Math.min(100, percent)), null);
    }

    public static void play(String trackUri) {
        act("PUT", "/me/player/play", "{\"uris\":[\"" + trackUri + "\"]}");
    }

    public static void search(String query, Consumer<List<Track>> callback) {
        CompletableFuture.runAsync(() -> {
            try {
                HttpResponse<String> r = call("GET", "/search?type=track&limit=5&q=" + enc(query), null);
                if (r.statusCode() != 200) {
                    status = "Search failed (" + r.statusCode() + ")";
                    return;
                }
                List<Track> out = new ArrayList<>();
                JsonObject tracks = JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonObject("tracks");
                for (JsonElement el : tracks.getAsJsonArray("items")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject t = el.getAsJsonObject();
                    String artist = "";
                    if (t.has("artists") && t.getAsJsonArray("artists").size() > 0) {
                        artist = str(t.getAsJsonArray("artists").get(0).getAsJsonObject(), "name", "");
                    }
                    out.add(new Track(str(t, "name", "?"), artist, str(t, "uri", "")));
                }
                status = out.isEmpty() ? "No results." : "";
                callback.accept(out);
            } catch (Exception e) {
                status = "Search failed.";
            }
        });
    }

    // -------------------------------------------------------------- helpers

    private static String str(JsonObject o, String key, String fallback) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : fallback;
    }

    private static int intOr(JsonObject o, String key, int fallback) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsInt() : fallback;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String randomString(int bytes) {
        byte[] b = new byte[bytes];
        new SecureRandom().nextBytes(b);
        return base64Url(b);
    }

    private static String base64Url(byte[] b) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static byte[] sha256(String s) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.US_ASCII));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
