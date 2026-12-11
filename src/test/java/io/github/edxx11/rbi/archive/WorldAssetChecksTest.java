package io.github.edxx11.rbi.archive;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** UdonSharp, OBJ mesh and Unity GUID checks, on small made-up files. */
class WorldAssetChecksTest {

    @TempDir
    Path root;

    private static final String HEADER = "using UdonSharp;\nusing UnityEngine;\nusing VRC.SDKBase;\n\n";

    @Test
    void publicMethodsWithoutUnderscoreAreNetworkExposed() {
        String src = HEADER + """
                [UdonBehaviourSyncMode(BehaviourSyncMode.None)]
                public class Lamp : UdonSharpBehaviour
                {
                    public GameObject bulb;
                    public override void Interact() { _Toggle(); }
                    public void _Toggle() { bulb.SetActive(!bulb.activeSelf); }
                    public void Toggle() { _Toggle(); }
                    public void Guarded() { if (NetworkCalling.InNetworkCall) return; _Toggle(); }
                    public void WithArg(int x) { }
                }
                """;
        UdonScan.Script s = UdonScan.analyse("Lamp.cs", src).orElseThrow();
        assertEquals("Lamp", s.className());
        assertEquals("None", s.syncMode());
        assertEquals(List.of("Toggle"), s.networkExposed());
        assertTrue(s.fields().contains("bulb"));
        assertFalse(s.ok());
    }

    @Test
    void methodsSentAsNetworkEventsAreListedSeparately() {
        String src = HEADER + """
                public class Reset : UdonSharpBehaviour
                {
                    public void _Request() { SendCustomNetworkEvent(VRC.Udon.Common.Interfaces.NetworkEventTarget.All, nameof(ResetAll)); }
                    public void ResetAll() { }
                }
                """;
        UdonScan.Script s = UdonScan.analyse("Reset.cs", src).orElseThrow();
        assertTrue(s.networkExposed().isEmpty());
        assertEquals(List.of("ResetAll"), s.networkEvents());
    }

    @Test
    void flagsUdonIncompatibleCode() {
        String src = HEADER + """
                using System.Collections.Generic;
                public class Bad : UdonSharpBehaviour
                {
                    private List<int> items = new List<int>();
                    void Start() { try { } catch { } var x = System.Array.Find(new int[0], i => i > 1); }
                    void Update() { Debug.Log("tick"); }
                }
                """;
        UdonScan.Script s = UdonScan.analyse("Bad.cs", src).orElseThrow();
        String all = String.join("\n", s.warnings());
        assertTrue(all.contains("List<"), all);
        assertTrue(all.contains("try"), all);
        assertTrue(all.contains("lambda"), all);
    }

    @Test
    void masterGuardedSyncedWritesAreFlagged() {
        String src = HEADER + """
                [UdonBehaviourSyncMode(BehaviourSyncMode.Manual)]
                public class Board : UdonSharpBehaviour
                {
                    [UdonSynced] private string log = "";
                    public override void OnPlayerJoined(VRCPlayerApi p) { if (Networking.IsMaster) { log += p.displayName; RequestSerialization(); } }
                }
                """;
        UdonScan.Script s = UdonScan.analyse("Board.cs", src).orElseThrow();
        assertEquals(1, s.syncedFields());
        assertTrue(s.warnings().stream().anyMatch(w -> w.contains("IsMaster")), s.warnings().toString());
    }

    @Test
    void editorToolsSettingFieldsTheTargetLacksAreFlagged() {
        UdonScan.Script door = UdonScan.analyse("Door.cs", HEADER + """
                public class Door : UdonSharpBehaviour
                {
                    public Transform destination;
                    public string destinationName = "Room";
                }
                """).orElseThrow();
        UdonScan.Script tool = UdonScan.analyse("DoorBuilder.cs", """
                #if UNITY_EDITOR
                using UnityEditor;
                public static class DoorBuilder
                {
                    [MenuItem("Tools/Build Doors")]
                    public static void Build()
                    {
                        System.Type t = FindType("Door");
                        var f = t.GetField("destinationPoint");
                        var so = new SerializedObject(null);
                        so.FindProperty("destination");
                    }
                    static System.Type FindType(string n) { return null; }
                }
                #endif
                """).orElseThrow();
        assertEquals("editor tool", tool.kind());
        assertEquals(List.of("Tools/Build Doors"), tool.menuItems());
        List<UdonScan.Script> checkedScripts = UdonScan.crossCheck(List.of(door, tool));
        UdonScan.Script t = checkedScripts.get(1);
        assertTrue(t.warnings().stream().anyMatch(w -> w.contains("destinationPoint") && !w.contains("destination,")), t.warnings().toString());
    }

    @Test
    void plainCSharpIsNotAnUdonScript() {
        assertTrue(UdonScan.analyse("Plain.cs", "public class Plain { }").isEmpty());
    }

    @Test
    void objStatsAndProblems() {
        MeshCheck.Mesh cube = MeshCheck.read("box.obj", """
                o Box
                mtllib pack.mtl
                v 0 0 0
                v 1 0 0
                v 1 1 0
                v 0 1 0
                vt 0 0
                vt 1 0
                vt 1 1
                vt 0 1
                vn 0 0 1
                usemtl wood
                f 1/1/1 2/2/1 3/3/1 4/4/1
                """);
        assertEquals("Box", cube.name());
        assertEquals(4, cube.vertices());
        assertEquals(2, cube.triangles());
        assertEquals(List.of("wood"), cube.materials());
        assertTrue(cube.hasUvs());
        assertTrue(cube.ok(), cube.problems().toString());
        assertEquals("1.00 x 1.00 x 0.00", cube.size());

        MeshCheck.Mesh bad = MeshCheck.read("big.obj", """
                v 0 0 0
                v 500 0 0
                v 500 0 0
                f 1 2 3
                f 1 2 9
                """);
        String all = String.join("\n", bad.problems());
        assertTrue(all.contains("centimetres"), all);
        assertTrue(all.contains("don't exist"), all);
        assertTrue(all.contains("no area"), all);
        assertTrue(all.contains("no UVs"), all);
    }

    @Test
    void negativeObjIndicesCountBack() {
        MeshCheck.Mesh m = MeshCheck.read("n.obj", "v 0 0 0\nv 1 0 0\nv 0 1 0\nvt 0 0\nf -3/1 -2/1 -1/1\n");
        assertEquals(1, m.triangles());
        assertEquals(0, m.badIndices());
        assertEquals(0, m.degenerate());
    }

    private void write(String path, String text) throws IOException {
        Path p = root.resolve(path);
        Files.createDirectories(p.getParent());
        Files.writeString(p, text);
    }

    private static String meta(String guid) {
        return "fileFormatVersion: 2\nguid: " + guid + "\nDefaultImporter:\n  userData: \n";
    }

    @Test
    void unityGuidChecks() throws IOException {
        String a = "0123456789abcdef0123456789abcdef";
        String b = "fedcba9876543210fedcba9876543210";
        String missing = "11111111111111111111111111111111";
        write("Assets/Mat.mat", "%YAML 1.1\n--- !u!21 &2100000\nMaterial:\n  m_Shader: {fileID: 46, guid: 0000000000000000f000000000000000, type: 0}\n");
        write("Assets/Mat.mat.meta", meta(a));
        write("Assets/Deco.prefab", "%YAML 1.1\n  m_Materials:\n  - {fileID: 2100000, guid: " + a + ", type: 2}\n  m_Mesh: {fileID: 1, guid: " + missing + ", type: 3}\n");
        write("Assets/Deco.prefab.meta", meta(b));
        write("Assets/Copy.prefab.meta", meta(b));
        write("Assets/Lonely.png", "x");
        write("Assets/Folder.meta", "fileFormatVersion: 2\nguid: 22222222222222222222222222222222\nfolderAsset: yes\n");
        write("Assets/Folder/x.txt.meta", meta("33333333333333333333333333333333"));
        write("Assets/Folder/x.txt", "hi");

        ArchiveDb db = ArchiveDb.open(root);
        db.scan(false);
        UnityRefs.Report r = UnityRefs.scan(db.entries(), root);
        assertEquals(List.of("Assets/Copy.prefab", "Assets/Deco.prefab"), r.duplicateGuids().get(b));
        assertEquals(List.of("Assets/Copy.prefab.meta"), r.metaWithoutAsset());
        assertTrue(r.assetsWithoutMeta().contains("Assets/Lonely.png"));
        assertEquals(List.of(missing), r.missingRefs().get("Assets/Deco.prefab"));
        assertFalse(r.missingRefs().containsKey("Assets/Mat.mat"), "built-in shader GUIDs are not missing");
        assertFalse(r.clean());
    }
}
