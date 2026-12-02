package com.spotifycraft;

/** Add your own themes here: just add another line. Colors are 0xAARRGGBB. */
public enum Theme {
    //        label        background  accent      text        subtext     panel       particles(0 none,1 fall,2 rise) color       greeting
    CLASSIC  ("Classic",   0xFF121212, 0xFF1DB954, 0xFFFFFFFF, 0xFFB3B3B3, 0xFF282828, 0, 0xFFFFFFFF, ""),
    CHRISTMAS("Christmas", 0xFF0B2B1A, 0xFFD62F2F, 0xFFFFFFFF, 0xFFD9E8D0, 0xFF174A2E, 1, 0xFFFFFFFF, "Merry Christmas!"),
    HALLOWEEN("Halloween", 0xFF140A1E, 0xFFFF7518, 0xFFFFFFFF, 0xFFC8B6D8, 0xFF2A1640, 2, 0xFFFF9A3C, "Spooky season"),
    OCEAN    ("Ocean",     0xFF07192B, 0xFF2EC4F1, 0xFFFFFFFF, 0xFF9CC9E0, 0xFF0E2F4F, 2, 0xFF9BE3FF, ""),
    SUNSET   ("Sunset",    0xFF2A1033, 0xFFFF6F61, 0xFFFFFFFF, 0xFFF3C9B8, 0xFF4A1D4F, 0, 0xFFFFFFFF, ""),
    SAKURA   ("Sakura",    0xFF2B1620, 0xFFFF8FB8, 0xFFFFFFFF, 0xFFE8C4D4, 0xFF44243A, 1, 0xFFFFB7D0, ""),
    NETHER   ("Nether",    0xFF2A0A0A, 0xFFFF5A1F, 0xFFFFFFFF, 0xFFD9A99A, 0xFF4A1414, 2, 0xFFFF8A3D, ""),
    CYBERPUNK("Cyberpunk", 0xFF0A0A1A, 0xFFE020C0, 0xFFFFFFFF, 0xFF8FF7FF, 0xFF1A1A3A, 0, 0xFFFFFFFF, "");

    public final String label;
    public final int bg, accent, text, sub, panel, particleMode, particleColor;
    public final String greeting;

    Theme(String label, int bg, int accent, int text, int sub, int panel,
          int particleMode, int particleColor, String greeting) {
        this.label = label;
        this.bg = bg;
        this.accent = accent;
        this.text = text;
        this.sub = sub;
        this.panel = panel;
        this.particleMode = particleMode;
        this.particleColor = particleColor;
        this.greeting = greeting;
    }

    public Theme next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public static Theme byName(String name) {
        try {
            return valueOf(name);
        } catch (Exception e) {
            return CLASSIC;
        }
    }
}
