package dev.capsulearena.client.hud;

import dev.capsulearena.combat.SourceHitWordRegistry.Profile;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HitWordSpritesTest {
    private static Profile profile(int id) {
        return new Profile(id, "word", "example:badge.png", 34, 16, 2, 3, 4, 6, 8, 12, 0, 1);
    }

    @Test void followsMinecraftSelectionOnEveryPass() {
        for (String tag : new String[]{"en_us", "fr_fr", "ja_jp", "ko_kr", "de_de", "en_gb", "unknown", "", null})
            assertEquals(0, HitWordSprites.column(tag));
        for (String tag : Set.of("zh_cn", "zh_sg", "zh_hans", "zh"))
            assertEquals(1, HitWordSprites.column(tag));
        for (String tag : Set.of("zh_tw", "zh_hk", "zh_hant", "zh_mo", "lzh"))
            assertEquals(2, HitWordSprites.column(tag));
        var word = profile(110002);
        var en = HitWordSprites.select(word, HitWordSprites.column("en_us"));
        assertNotEquals(en, HitWordSprites.select(word, HitWordSprites.column("zh_cn")));
        assertSame(en, HitWordSprites.select(word, HitWordSprites.column("ja_jp")));
    }

    @Test void everyStandardGridHasVisibleArtAndTransparentGutters() throws Exception {
        int[] rows = {0,1,2,3,4,5,6,7,8,9,10,0,1,2,6,7};
        var resource = HitWordSprites.select(profile(110001), 0).texture();
        try (var stream = getClass().getResourceAsStream("/assets/" + resource.replace(':', '/'))) {
            assertNotNull(stream);
            var image = ImageIO.read(stream);
            assertEquals(960, image.getWidth());
            assertEquals(704, image.getHeight());
            for (int col = 0; col < 3; col++) {
                for (int i = 0; i < rows.length; i++) {
                    var s = HitWordSprites.select(profile(110001 + i), col);
                    assertEquals(resource, s.texture());
                    assertEquals(col / 3f, s.u0());
                    assertEquals((col + 1) / 3f, s.u1());
                    assertEquals(rows[i] / 11f, s.v0());
                    assertEquals((rows[i] + 1) / 11f, s.v1());
                    int solid = 0;
                    for (int y = 0; y < 64; y++) for (int x = 0; x < 320; x++) {
                        int alpha = image.getRGB(col * 320 + x, rows[i] * 64 + y) >>> 24;
                        if (x == 0 || x == 319 || y == 0 || y == 63) assertEquals(0, alpha);
                        if (alpha == 255) solid++;
                    }
                    assertTrue(solid > 0);
                }
            }
        }
    }

    @Test void customGridKeepsPackTextureAndBounds() {
        var s = HitWordSprites.select(profile(200000), 2);
        assertEquals("example:badge.png", s.texture());
        assertEquals(.25f, s.u0());
        assertEquals(.25f, s.v0());
        assertEquals(.75f, s.u1());
        assertEquals(.75f, s.v1());
    }
}
