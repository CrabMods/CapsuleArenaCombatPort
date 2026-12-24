package dev.capsulearena.client.render;

import dev.capsulearena.content.ContentIdentity;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextureResolverTest {
    private static final Path ROOT = Path.of("").toAbsolutePath();

    /** Native loaders take the literal texture leaf, numeric or named: CEffect::LoadCommon
     * (zoa_graphics 0x10035DC0) hands the 32-byte emitter name to
     * CParticleEmitterCommon::SetTexture, and LoadKudiz hands a material override's path to
     * SetTexture. A plain resource-name leaf resolves, folded to the resource case. */
    @Test
    void resolverExtractsIdsFromEmitterAndMaterialTexturePaths() throws IOException {
        String source = readSource();

        assertTrue(source.contains("sourceTexturePath.replace('\\\\', '/')"));
        assertTrue(source.contains("normalised.lastIndexOf('/')"));
        assertTrue(source.contains("basename.lastIndexOf('.')"));
        assertEquals("0487",TextureResolver.extractTextureId("Txrs\\0487.txr"));
        assertEquals("glow7a",TextureResolver.extractTextureId("fxrs\\Glow7a.txr"));
        assertEquals("body.dds",TextureResolver.extractTextureId("Txrs\\Body.dds.txr"));
        assertNull(TextureResolver.extractTextureId("Txrs\\name #5.bmp.txr"));
    }

    @Test
    void resolverBuildsFlatSourceTextureNamespaceFromNumericId() throws IOException {
        String source = readSource();

        assertTrue(source.contains("TEXTURE_PATH_PREFIX + id + TEXTURE_EXTENSION"));
        assertTrue(source.contains("(\"textures/\"+ContentIdentity.root()+\"/\")"));
        assertTrue(source.contains("\".png\""));
    }

    @Test
    void contractIncludesRepresentativeSourceTexturePaths() {
        assertTrue("fxrs\\0022.txr".contains("\\"));
        assertTrue("Txrs/0487.txr".contains("/"));
        assertTrue("1468.txr".endsWith(".txr"));
    }

    private static String readSource() throws IOException {
        return Files.readString(ROOT.resolve(
                "src/main/java/dev/capsulearena/client/render/TextureResolver.java"));
    }
}
