package dev.capsulearena.client.hud;

import dev.capsulearena.combat.SourceHitWordRegistry.Profile;

/** Only the bitmap is localized. The pack owns word selection, motion and world size. */
final class HitWordSprites {
    static final String ATLAS = "capsulearena:textures/hit_words.png";

    record Sprite(String texture, float u0, float v0, float u1, float v1) {}

    // Each column contains the same eleven badges. Weak hits reuse the corresponding
    // artwork, but still use their own profile for animation and scale.
    private static final Sprite[][] SPRITES = new Sprite[3][11];
    static {
        for (int col = 0; col < SPRITES.length; col++) {
            for (int row = 0; row < SPRITES[col].length; row++) {
                SPRITES[col][row] = new Sprite(ATLAS, col / 3f, row / 11f, (col + 1) / 3f, (row + 1) / 11f);
            }
        }
    }

    private HitWordSprites() {}

    static int column(String language) {
        if (language == null) return 0;
        return switch (language) {
            case "zh_tw", "zh_hk", "zh_mo", "zh_hant", "lzh" -> 2;
            default -> language.equals("zh") || language.startsWith("zh_") ? 1 : 0;
        };
    }

    static Sprite select(Profile p, int column) {
        int row = switch (p.id()) {
            case 110001, 110012 -> 0; // HIT
            case 110002, 110013 -> 1; // SMASH!
            case 110003, 110014 -> 2; // CRITICAL
            case 110004 -> 3;         // MISS!
            case 110005 -> 4;         // alternate critical colour
            case 110006 -> 5;         // HEAL
            case 110007, 110015 -> 6; // GUARD
            case 110008, 110016 -> 7; // BREAK
            case 110009 -> 8;         // GREAT
            case 110010 -> 9;         // FAILED
            case 110011 -> 10;        // BOSS
            default -> -1;
        };
        if (row >= 0) return SPRITES[column][row];
        return new Sprite(p.texture(),
                (float) p.x() / p.textureWidth(), (float) p.y() / p.textureHeight(),
                (float) (p.x() + p.widthPixels()) / p.textureWidth(),
                (float) (p.y() + p.heightPixels()) / p.textureHeight());
    }
}
