package io.github.edxx11.rbi.archive;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A quick look through VRChat UdonSharp scripts (C#) for the mistakes that fail silently in VRChat. It reads the
 * text with patterns, so treat it as a checklist, not a compiler: the UdonSharp compiler and a Build &amp; Test
 * are the real proof.
 *
 * <p>Checks for each {@code UdonSharpBehaviour}:
 * <ul>
 *   <li>public parameterless methods without a leading {@code _}: any player can run them on everyone's client with
 *       {@code SendCustomNetworkEvent} (prefix local-only methods with {@code _})</li>
 *   <li>{@code [UdonSynced]} fields with Manual sync but no {@code RequestSerialization()} (changes never leave
 *       the local player)</li>
 *   <li>{@code [UdonSynced]} fields with sync mode None</li>
 *   <li>features the Udon runtime doesn't have: {@code List<T>}, {@code Dictionary}, {@code try}/{@code catch},
 *       {@code async}, LINQ, lambdas, non-const static fields</li>
 *   <li>{@code Debug.Log} inside {@code Update}</li>
 * </ul>
 * Editor tools (files guarded by {@code #if UNITY_EDITOR}) are listed with their menu items instead.
 */
public final class UdonScan {

    private static final Pattern CLASS = Pattern.compile("class\\s+(\\w+)\\s*:\\s*UdonSharpBehaviour");
    private static final Pattern SYNC_MODE = Pattern.compile("BehaviourSyncMode\\.(\\w+)");
    private static final Pattern PUBLIC_METHOD = Pattern.compile(
            "(?m)^\\s*((?:\\[[^\\]]*\\]\\s*)*)public\\s+(?!override\\b|static\\b|class\\b)([\\w<>\\[\\],.]+)\\s+(\\w+)\\s*\\(\\s*\\)");
    private static final Pattern SYNCED = Pattern.compile("\\[\\s*UdonSynced");
    private static final Pattern MENU_ITEM = Pattern.compile("\\[MenuItem\\(\\s*(\"[^\"]+\"|\\w+)");
    private static final Pattern CONST_STRING = Pattern.compile("const\\s+string\\s+(\\w+)\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern STATIC_FIELD = Pattern.compile("(?m)^\\s*(?:public|private|protected|internal)?\\s*static\\s+(?!void\\b|class\\b)(?:readonly\\s+)?[\\w<>\\[\\],.]+\\s+\\w+\\s*(=|;)");
    /** A lambda passed as an argument: "(x =>", ", x =>" or "((a, b) =>". Expression-bodied members aren't matched. */
    private static final Pattern LAMBDA = Pattern.compile("[(,]\\s*(\\w+|\\([^()]*\\))\\s*=>");
    /** Inspector property names set by editor tools: FindProperty("x"), SetObjProp(so, "x", ...), SetFieldOrProp(c, "x", ...)... */
    private static final Pattern PROPERTY_SET = Pattern.compile(
            "(?:FindProperty\\(\\s*|GetField\\(\\s*|(?:SetObjProp|SetObjRef|SetInt|SetFieldOrProp|AssignObjectField|AssignObjectArrayField)\\(\\s*\\w+\\s*,\\s*)\"(\\w+)\"");
    /** Script classes an editor tool looks up or attaches: FindType("X"), Attach...(go, "X"), "X t:MonoScript", GetComponent<X>... */
    private static final Pattern QUOTED_NAME = Pattern.compile(
            "(?:(?:FindType\\w*|GetType|Attach\\w*|Ensure\\w*|AddComponentByName)\\([^;\"]*\"(?:[\\w.]*\\.)?(\\w+)\""
            + "|\"(\\w+) t:MonoScript\"|(?:GetComponents?|FindObjectsOfType|AddUdonSharpComponent|AddComponent)<(\\w+)>|\\b([A-Z]\\w+)\\.\\w+\\()");
    private static final Pattern FIELD = Pattern.compile(
            "(?m)^\\s*(?:\\[[^\\]]*\\]\\s*)*(?:public|\\[SerializeField\\]\\s*private|private)\\s+(?!static\\b|const\\b|override\\b|readonly\\b)[\\w<>\\[\\],.]+\\s+(\\w+)\\s*(?:=[^;(]*)?;");
    /** Properties of Unity / VRChat / UdonSharp components that editor tools legitimately set. */
    private static final java.util.Set<String> UNITY_PROPERTIES = java.util.Set.of("programSource", "sourceCsScript", "sourceScript",
            "_udonSharpBackingUdonBehaviour", "m_ReflectLayers", "m_DisablePixelLights", "NetworkIDCollection", "networkIDs",
            "ReferenceCamera", "referenceCamera");
    private static final Pattern UPDATE_BODY = Pattern.compile("void\\s+(Update|LateUpdate|FixedUpdate|PostLateUpdate)\\s*\\(\\s*\\)\\s*\\{");

    private UdonScan() {
    }

    /** What the scan found in one file. */
    public record Script(String path, String className, String kind, String syncMode, int syncedFields,
                         List<String> networkExposed, List<String> warnings, List<String> menuItems,
                         List<String> fields, List<String> networkEvents, List<String> propertiesSet, List<String> classesUsed) {
        public Script {
            networkExposed = List.copyOf(networkExposed);
            warnings = new ArrayList<>(warnings);
            menuItems = List.copyOf(menuItems);
            fields = List.copyOf(fields);
            networkEvents = List.copyOf(networkEvents);
            propertiesSet = List.copyOf(propertiesSet);
            classesUsed = List.copyOf(classesUsed);
        }

        Script withWarning(String w) {
            List<String> ws = new ArrayList<>(warnings);
            ws.add(w);
            return new Script(path, className, kind, syncMode, syncedFields, networkExposed, ws, menuItems, fields, networkEvents, propertiesSet, classesUsed);
        }

        public boolean ok() {
            return warnings.isEmpty() && networkExposed.isEmpty();
        }
    }

    public static List<Script> scan(Collection<ArchiveEntry> entries, Path root) {
        return crossCheck(scanFiles(entries, root));
    }

    /**
     * Editor tools set inspector fields by name; a name the target script doesn't have is silently ignored by Unity.
     * For each tool, names it sets that no UdonSharp script it mentions declares are reported.
     */
    public static List<Script> crossCheck(List<Script> scripts) {
        java.util.Map<String, Script> behaviours = new java.util.HashMap<>();
        for (Script s : scripts) if (s.kind().equals("UdonSharp")) behaviours.put(s.className(), s);
        List<Script> out = new ArrayList<>();
        for (Script s : scripts) {
            if (!s.kind().equals("editor tool") || s.propertiesSet().isEmpty() && s.classesUsed().isEmpty()) {
                out.add(s);
                continue;
            }
            List<Script> targets = s.classesUsed().stream().filter(behaviours::containsKey).map(behaviours::get).toList();
            List<String> missingClasses = s.classesUsed().stream()
                    .filter(c -> !behaviours.containsKey(c) && !c.equals(s.className()) && samePrefix(c, s.className())
                            && scripts.stream().noneMatch(x -> x.className().equals(c)))
                    .toList();
            Script r = s;
            if (!targets.isEmpty()) {
                java.util.Set<String> known = new java.util.HashSet<>();
                targets.forEach(t -> known.addAll(t.fields()));
                List<String> unknown = s.propertiesSet().stream().filter(p -> !known.contains(p)).toList();
                if (!unknown.isEmpty()) {
                    r = r.withWarning("sets " + String.join(", ", unknown) + ", but " + String.join("/", targets.stream().map(Script::className).toList())
                            + (targets.size() == 1 ? " has" : " have") + " no field by that name: Unity skips it without an error"
                            + (missingClasses.isEmpty() ? "" : " (unless it belongs to " + String.join(", ", missingClasses) + ")"));
                }
            }
            if (!missingClasses.isEmpty()) {
                r = r.withWarning("needs " + String.join(", ", missingClasses) + ", which isn't among the scanned scripts");
            }
            out.add(r);
        }
        return out;
    }

    /** "CozyMirrorController" and "CozyMirrorNookBuilder" share the project prefix "Cozy"; SDK types don't. */
    static boolean samePrefix(String a, String b) {
        Matcher ma = PREFIX.matcher(a), mb = PREFIX.matcher(b);
        return ma.find() && mb.find() && ma.group().equals(mb.group()) && !ma.group().equals(a);
    }

    private static final Pattern PREFIX = Pattern.compile("^[A-Z][a-z0-9]+");

    static List<Script> scanFiles(Collection<ArchiveEntry> entries, Path root) {
        List<Script> out = new ArrayList<>();
        for (ArchiveEntry e : entries) {
            if (!e.path().endsWith(".cs")) continue;
            try {
                analyse(e.path(), Files.readString(root.resolve(e.path()), StandardCharsets.UTF_8)).ifPresent(out::add);
            } catch (IOException | java.io.UncheckedIOException ex) {
                // unreadable or not UTF-8: skip it
            }
        }
        return out;
    }

    /** Looks at one C# file; empty for files that are neither UdonSharp behaviours nor editor tools. */
    public static java.util.Optional<Script> analyse(String path, String source) {
        String code = stripComments(source);
        Matcher cls = CLASS.matcher(code);
        boolean editor = code.contains("#if UNITY_EDITOR") && code.contains("UnityEditor");
        if (!cls.find()) {
            if (!editor) return java.util.Optional.empty();
            List<String> menus = new ArrayList<>();
            Matcher m = MENU_ITEM.matcher(code);
            while (m.find()) {
                String arg = m.group(1);
                if (arg.startsWith("\"")) {
                    menus.add(arg.substring(1, arg.length() - 1));
                } else {
                    Matcher k = CONST_STRING.matcher(code);
                    while (k.find()) if (k.group(1).equals(arg)) menus.add(k.group(2));
                }
            }
            List<String> warnings = new ArrayList<>();
            if (code.contains("Undo.AddComponent<UdonBehaviour>") || code.contains("AddComponent(target, udonBehaviourType)")
                    || code.contains("Undo.AddComponent(target, udonBehaviourType)")) {
                warnings.add("adds UdonBehaviour by hand: UdonSharpEditor's AddUdonSharpComponent<T>() wires programSource for you");
            }
            if (code.contains("\"UdonSharpEditor.UdonSharpCompilerV1\"")) {
                warnings.add("looks up UdonSharpEditor.UdonSharpCompilerV1, which doesn't exist (the compiler is UdonSharp.Compiler.UdonSharpCompilerV1), so that compile step never runs");
            }
            if (code.matches("(?s).*catch\\s*\\{\\s*}.*")) {
                warnings.add("an empty catch { } hides errors");
            }
            Matcher n = Pattern.compile("class\\s+(\\w+)").matcher(code);
            List<String> props = new ArrayList<>();
            Matcher pr = PROPERTY_SET.matcher(code);
            while (pr.find()) if (!UNITY_PROPERTIES.contains(pr.group(1)) && !props.contains(pr.group(1))) props.add(pr.group(1));
            List<String> classes = new ArrayList<>();
            Matcher cl = QUOTED_NAME.matcher(code);
            while (cl.find()) {
                String c = cl.group(1) != null ? cl.group(1) : cl.group(2) != null ? cl.group(2) : cl.group(3) != null ? cl.group(3) : cl.group(4);
                if (!c.contains("_") && !classes.contains(c)) classes.add(c);
            }
            return java.util.Optional.of(new Script(path, n.find() ? n.group(1) : "?", "editor tool", "", 0, List.of(), warnings, menus,
                    List.of(), List.of(), props, classes));
        }

        String name = cls.group(1);
        Matcher sm = SYNC_MODE.matcher(code);
        String sync = sm.find() ? sm.group(1) : "default (Manual)";
        int synced = count(SYNCED, code);

        List<String> exposed = new ArrayList<>();
        List<String> networkEvents = new ArrayList<>();
        Matcher pm = PUBLIC_METHOD.matcher(code);
        while (pm.find()) {
            String attrs = pm.group(1);
            String method = pm.group(3);
            if (method.startsWith("_") || attrs.contains("NetworkCallable")) continue;
            if (code.contains("nameof(" + method + ")") && code.contains("SendCustomNetworkEvent")
                    || code.matches("(?s).*SendCustomNetworkEvent\\([^;]*\"" + method + "\".*")) {
                networkEvents.add(method);
                continue;
            }
            int brace = code.indexOf('{', pm.end());
            if (brace >= 0 && block(code, brace).contains("InNetworkCall")) continue; // guarded against network calls
            exposed.add(method);
        }

        List<String> warnings = new ArrayList<>();
        if (synced > 0 && sync.equals("None")) {
            warnings.add(synced + " [UdonSynced] field(s) but sync mode None: they never sync");
        }
        if (synced > 0 && !sync.equals("Continuous") && !sync.equals("None") && !code.contains("RequestSerialization")) {
            warnings.add(synced + " [UdonSynced] field(s) with Manual sync but no RequestSerialization(): changes never leave this player");
        }
        if (synced > 0 && !code.contains("SetOwner") && !code.contains("IsOwner")) {
            warnings.add("[UdonSynced] fields are written without SetOwner/IsOwner: writes by non-owners are silently undone");
        }
        if (synced > 0 && code.matches("(?s).*IsMaster\\s*\\)\\s*\\{[^}]*RequestSerialization.*")) {
            warnings.add("synced state is written when IsMaster, but the master isn't always the owner (after someone else takes ownership "
                    + "the master's writes are silently undone): check Networking.IsOwner(gameObject) instead");
        }
        String runtime = code.replaceAll("(?s)#if UNITY_EDITOR.*?#endif", "");
        if (runtime.matches("(?s).*\\b(List|Dictionary|HashSet|Queue|Stack)<.*")) warnings.add("generic collections (List<T>, Dictionary...) don't exist in Udon: use arrays or DataList");
        if (runtime.matches("(?s).*\\btry\\s*\\{.*")) warnings.add("try/catch doesn't exist in Udon");
        if (runtime.matches("(?s).*\\basync\\s.*") || runtime.contains("await ")) warnings.add("async/await doesn't exist in Udon: use SendCustomEventDelayedSeconds");
        if (runtime.contains("StartCoroutine") || runtime.contains("yield return")) warnings.add("coroutines don't exist in Udon: use SendCustomEventDelayedSeconds");
        if (runtime.matches("(?s).*\\.(Where|Select|Any|First|OrderBy)\\s*\\(.*")) warnings.add("LINQ doesn't exist in Udon: use for loops");
        if (LAMBDA.matcher(runtime).find()) warnings.add("lambda (x => ...) found: Udon has no lambdas; use a named method");
        Matcher st = STATIC_FIELD.matcher(runtime);
        if (st.find() && !st.group().contains("const")) warnings.add("non-const static field: UdonSharp can't compile static fields");
        if (runtime.contains("onClick.AddListener")) warnings.add("Button.onClick.AddListener isn't available: wire OnClick to SendCustomEvent in the Inspector");
        Matcher up = UPDATE_BODY.matcher(runtime);
        while (up.find()) {
            String body = block(runtime, up.end() - 1);
            if (body.contains("Debug.Log")) warnings.add("Debug.Log inside " + up.group(1) + "(): VRChat drops the excess and it costs frame time");
        }
        List<String> fields = new ArrayList<>();
        Matcher fm = FIELD.matcher(code);
        while (fm.find()) fields.add(fm.group(1));
        return java.util.Optional.of(new Script(path, name, "UdonSharp", sync, synced, exposed, warnings, List.of(), fields, networkEvents, List.of(), List.of()));
    }

    private static int count(Pattern p, String s) {
        int n = 0;
        Matcher m = p.matcher(s);
        while (m.find()) n++;
        return n;
    }

    /** The text of a { } block starting at the opening brace. */
    static String block(String s, int open) {
        int depth = 0;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return s.substring(open, i + 1);
        }
        return s.substring(open);
    }

    /** Removes line and block comments, keeping string literals. */
    static String stripComments(String s) {
        StringBuilder out = new StringBuilder(s.length());
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '/' && i + 1 < s.length() && s.charAt(i + 1) == '/') {
                while (i < s.length() && s.charAt(i) != '\n') i++;
            } else if (c == '/' && i + 1 < s.length() && s.charAt(i + 1) == '*') {
                int end = s.indexOf("*/", i + 2);
                i = end < 0 ? s.length() : end + 2;
            } else if (c == '"') {
                int start = i;
                i++;
                while (i < s.length() && s.charAt(i) != '"' && s.charAt(i) != '\n') {
                    if (s.charAt(i) == '\\') i++;
                    i++;
                }
                i++;
                out.append(s, start, Math.min(i, s.length()));
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }
}
