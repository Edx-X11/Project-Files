package io.github.edxx11.rbi.archive;

import io.github.edxx11.rbi.util.ImageSize;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextureSetsTest {

    @TempDir
    Path root;

    private void image(String path, int w, int h, String format) throws IOException {
        Path p = root.resolve(path);
        Files.createDirectories(p.getParent());
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), format, p.toFile());
    }

    @Test
    void readsPngAndJpegSizes() throws IOException {
        image("a.png", 300, 200, "png");
        image("b.jpg", 64, 32, "jpg");
        assertEquals(new ImageSize.Size(300, 200), ImageSize.of(root.resolve("a.png")).orElseThrow());
        assertEquals(new ImageSize.Size(64, 32), ImageSize.of(root.resolve("b.jpg")).orElseThrow());
        Files.writeString(root.resolve("c.png"), "not an image");
        assertTrue(ImageSize.of(root.resolve("c.png")).isEmpty());
        assertTrue(new ImageSize.Size(1024, 512).powerOfTwo());
        assertFalse(new ImageSize.Size(1000, 1024).powerOfTwo());
    }

    @Test
    void groupsMapsAndFindsProblems() throws IOException {
        image("Tex/Tex_Book_Albedo.png", 256, 256, "png");
        image("Tex/Tex_Book_Normal.png", 256, 256, "png");
        image("Tex/Tex_Sign_BaseColor.png", 300, 300, "png");
        image("Tex/Tex_Sign_Normal.png", 256, 256, "png");
        image("Tex/Tex_Can_Normal.png", 128, 128, "png");
        image("Tex/photo.png", 10, 10, "png");
        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        List<TextureSets.TextureSet> sets = TextureSets.find(db.entries(), root);
        assertEquals(List.of("Tex/Tex_Book", "Tex/Tex_Can", "Tex/Tex_Sign"), sets.stream().map(TextureSets.TextureSet::name).toList());
        assertTrue(sets.get(0).ok());
        assertTrue(sets.get(1).problems().contains("no albedo (colour) map"));
        assertTrue(sets.get(2).problems().stream().anyMatch(p -> p.contains("power of two")));
        assertTrue(sets.get(2).problems().contains("maps have different sizes"));
    }
}
