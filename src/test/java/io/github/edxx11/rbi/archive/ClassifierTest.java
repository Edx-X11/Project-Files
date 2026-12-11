package io.github.edxx11.rbi.archive;

import io.github.edxx11.rbi.lore.Baa;
import io.github.edxx11.rbi.lore.Department;
import io.github.edxx11.rbi.lore.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClassifierTest {

    @Test
    void guessesWorldsFromPaths() {
        assertEquals(World.MARSHINTINE, Classifier.guess("datapacks/rbi-marshintine-seasons/pack.mcmeta", "Minecraft pack metadata").world());
        assertEquals(World.MARSHINTINE, Classifier.guess("lua/SeedGen.lua", "Lua").world());
        assertEquals(World.HARBORLIGHT_LOFT, Classifier.guess("Assets/Udon/Board.cs", "C#").world());
        assertEquals(World.RBIFARMS, Classifier.guess("mods/stardew/config.json", "JSON").world());
        assertEquals(World.MARSHINTINE_CAMPAIGN, Classifier.guess("dnd/kashmir-map.png", "Image").world());
        assertEquals(World.HQ, Classifier.guess("notes/todo.txt", "Text").world());
    }

    @Test
    void guessesDepartments() {
        assertEquals(Department.ARCHIVE, Classifier.guess("archive/web/index.html", "HTML").department());
        assertEquals(Department.QA, Classifier.guess("src/test/java/FooTest.java", "Java").department());
        assertEquals(Department.BAABOOST, Classifier.guess("src/main/java/Foo.java", "Java").department());
        assertEquals(Department.WEB, Classifier.guess("site/style.css", "CSS").department());
        assertEquals(Department.INFRA, Classifier.guess("replit.nix", "Nix").department());
        assertEquals(Department.SURVEYING, Classifier.guess("tools/seed_finder.py", "Python").department());
    }

    @Test
    void loreNamesParse() {
        assertEquals(Baa.OW2, Baa.parse("OW2"));
        assertEquals(Baa.REDBAA, Baa.parse("Red Baa"));
        assertEquals(Department.RND, Department.parse("R&D"));
        assertEquals(Department.IMPORT_EXPORT, Department.parse("import-export"));
        assertEquals(World.HARBORLIGHT_LOFT, World.parse("VRChat"));
        assertEquals(World.BALDURS_GATE, World.parse("bg3"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Baa.parse("blackbaa"));
        assertTrue(e.getMessage().contains("redbaa"));
    }

    @Test
    void languages() {
        assertEquals("Rust (Cargo manifest)", Language.of("Cargo.toml"));
        assertEquals("C++", Language.of("x.CPP"));
        assertEquals("No extension", Language.of("advanced_fs"));
        assertEquals("Other (.xyz)", Language.of("a.xyz"));
    }
}
