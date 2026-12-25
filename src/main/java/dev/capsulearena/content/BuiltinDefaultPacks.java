package dev.capsulearena.content;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Provides the repository's built-in characters, their other forms and their projectile and helper
 * models alongside standalone base engine packs when Capsule Arena runs without full external
 * content packs. {@code builtin-groups.json} lists which packs belong to which character.
 *
 * <ul>
 *   <li>Standalone (zero user packs): materializes the bundled {@code builtin-packs} collection so
 *       only the built-in units exist out of the box.</li>
 *   <li>Custom packs without {@code content-identity.json}: materializes standalone base packs plus
 *       non-colliding built-in units ahead of the custom packs.</li>
 *   <li>External packs with {@code content-identity.json}: a character any of whose forms is
 *       already declared is left to those packs; the missing characters and any absent table
 *       skeletons are adapted into the external pack identity's namespace and content root.</li>
 * </ul>
 */
public final class BuiltinDefaultPacks {
    public static final String ENABLED_PROPERTY = "capsulearena.builtin.defaultUnits";
    public static final String REQUIRE_EXTERNAL_PROPERTY = "capsulearena.tests.requireExternalContent";
    public static final String CACHE_DIR_PROPERTY = "capsulearena.builtin.cacheDir";

    static final String INDEX_RESOURCE = "/META-INF/capsulearena/builtin-packs-index.json";
    /** Each distinct file once, named by its SHA-256. The index maps pack paths to these names. */
    static final String BLOBS_RESOURCE_PREFIX = "/META-INF/capsulearena/builtin-blobs/";
    static final String GROUPS_FILE = "builtin-groups.json";

    private static final String BUILTIN_NAMESPACE = "capsulecontent";
    private static final String BUILTIN_ROOT = "arena";
    private static final String BASE_TABLES_PACK = "00-builtin-base-tables";
    private static final String BASE_RESOURCES_PACK = "00-builtin-base-resources";
    private static final String FALLBACK_0435_STEM = "fallback_0435";
    private static final String FALLBACK_90009_STEM = "fallback_90009";
    private static final Gson PRETTY_GSON = new GsonBuilder().serializeNulls().disableHtmlEscaping().setPrettyPrinting().create();

    /** One character: every form's unit id and the packs that make up the character. */
    record UnitGroup(List<String> unitIds, List<String> packStems) {
        boolean declaredIn(Set<String> declaredUnitIds) {
            return unitIds.stream().anyMatch(declaredUnitIds::contains);
        }
    }

    public record Resolution(List<Path> extraRoots, boolean prependExtraRoots, Path identityFile) {
        static final Resolution NONE = new Resolution(List.of(), false, null);
    }

    private interface BuiltinSource {
        String digest();
        Map<String, String> files();
        byte[] read(String relativePath) throws IOException;

        default List<UnitGroup> groups() {
            try {
                return parseGroups(read(GROUPS_FILE));
            } catch (IOException error) {
                throw new IllegalStateException("unreadable built-in character list", error);
            }
        }
    }

    static List<UnitGroup> parseGroups(byte[] json) {
        JsonObject root = JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
        if (root.get("version").getAsInt() != 1) throw new IllegalStateException("unsupported built-in character list");
        List<UnitGroup> groups = new ArrayList<>();
        Set<String> units = new HashSet<>();
        Set<String> packs = new HashSet<>();
        for (JsonElement element : root.getAsJsonArray("groups")) {
            JsonObject group = element.getAsJsonObject();
            List<String> unitIds = strings(group.getAsJsonArray("units"));
            List<String> stems = strings(group.getAsJsonArray("packs"));
            if (unitIds.isEmpty() || stems.isEmpty() || !unitIds.stream().allMatch(units::add)
                    || !stems.stream().allMatch(packs::add))
                throw new IllegalStateException("built-in character list repeats or lacks an entry: " + group);
            groups.add(new UnitGroup(unitIds, stems));
        }
        return List.copyOf(groups);
    }

    private static List<String> strings(JsonArray array) {
        List<String> values = new ArrayList<>();
        array.forEach(value -> values.add(value.getAsString()));
        return List.copyOf(values);
    }

    private static volatile Resolution cached;
    private static volatile Path cacheOverrideForTests;
    private static volatile boolean suppressLegacyCheckForTests;

    private BuiltinDefaultPacks() {}

    public static synchronized void resetForTests() {
        cached = null;
        cacheOverrideForTests = null;
        suppressLegacyCheckForTests = false;
    }

    public static synchronized void setCacheDirectoryForTests(Path directory) {
        cacheOverrideForTests = directory;
        cached = null;
    }

    static synchronized void setSuppressLegacyCheckForTests(boolean suppress) {
        suppressLegacyCheckForTests = suppress;
        cached = null;
    }

    /** Return whether built-in default packs are enabled for the current JVM properties. */
    public static boolean enabledByProperties() {
        String explicit = System.getProperty(ENABLED_PROPERTY, "");
        if ("false".equalsIgnoreCase(explicit)) return false;
        boolean forced = "true".equalsIgnoreCase(explicit);
        if (!forced && Boolean.getBoolean(REQUIRE_EXTERNAL_PROPERTY)) return false;
        if (!forced && !System.getProperty(ContentPacks.PROPERTY, "").isBlank()) return false;
        return true;
    }

    /**
     * Inspect {@code userRoots} (configured external/local pack roots before adding built-in roots)
     * and materialize whatever built-in base/unit packs are needed.
     */
    public static synchronized Resolution resolve(List<Path> userRoots) {
        if (cached != null) return cached;
        Resolution resolved = computeResolution(userRoots == null ? List.of() : userRoots);
        cached = resolved;
        return resolved;
    }

    private static Resolution computeResolution(List<Path> userRoots) {
        if (!enabledByProperties()) return Resolution.NONE;
        BuiltinSource source = openSource();
        if (source == null) return Resolution.NONE;

        UserInventory inventory = scanUserRoots(userRoots);
        if (!inventory.hasAnyPacks && inventory.identityFile == null) {
            if (hasLegacyNonPackContent()) return Resolution.NONE;
            try {
                Path target = cacheRoot(source.digest()).resolve("standalone");
                materializeRawCollection(source, target, "standalone");
                return new Resolution(List.of(target), true, target.resolve(ContentIdentity.FILE));
            } catch (IOException error) {
                throw new IllegalStateException("failed to materialize built-in default unit packs", error);
            }
        }

        if (inventory.identityFile == null && !hasLegacyNonPackContent()) {
            try {
                Path target = cacheRoot(source.digest()).resolve("custom-" + shortHash(inventory.fingerprint));
                materializeCustomMerge(source, target, inventory);
                return new Resolution(List.of(target), true, target.resolve(ContentIdentity.FILE));
            } catch (IOException error) {
                throw new IllegalStateException("failed to materialize custom base packs", error);
            }
        }

        // External packs (or legacy content mod/folder) with an existing content identity.
        if (source.groups().stream().allMatch(group -> group.declaredIn(inventory.declaredUnitIds))) {
            return Resolution.NONE;
        }
        IdentityValues targetIdentity = inventory.identity != null ? inventory.identity : readLegacyIdentity();
        if (targetIdentity == null) return Resolution.NONE;

        try {
            String key = targetIdentity.namespace() + "-" + targetIdentity.root() + "-" + shortHash(inventory.fingerprint);
            Path target = cacheRoot(source.digest()).resolve("adapted-" + key);
            materializeAdaptedOverlay(source, target, inventory, targetIdentity);
            return new Resolution(List.of(target), false, null);
        } catch (IOException error) {
            throw new IllegalStateException("failed to adapt built-in unit packs to " + targetIdentity.namespace(), error);
        }
    }

    // -----------------------------------------------------------------------
    // User pack inventory
    // -----------------------------------------------------------------------

    private record IdentityValues(String namespace, String root) {}

    private static final class UserInventory {
        boolean hasAnyPacks;
        Path identityFile;
        IdentityValues identity;
        final Set<String> declaredUnitIds = new HashSet<>();
        final Set<String> existingLowerPackNames = new HashSet<>();
        final Set<String> existingPos0Tables = new HashSet<>();
        final Set<String> existingMediaModels = new HashSet<>();
        String fingerprint = "empty";
    }

    private static UserInventory scanUserRoots(List<Path> userRoots) {
        UserInventory inv = new UserInventory();
        StringBuilder fp = new StringBuilder();
        for (Path root : userRoots) {
            if (root == null || !Files.isDirectory(root)) continue;
            Path ident = root.resolve(ContentIdentity.FILE);
            if (Files.isRegularFile(ident, LinkOption.NOFOLLOW_LINKS) && inv.identityFile == null) {
                inv.identityFile = ident;
                inv.identity = parseIdentity(ident);
            }
            List<Path> children;
            try (var stream = Files.list(root)) {
                children = stream.sorted().toList();
            } catch (IOException error) {
                throw new IllegalStateException("unreadable pack root: " + root, error);
            }
            for (Path folder : children) {
                if (!Files.isDirectory(folder)) continue;
                Path manifest = folder.resolve("pack.json");
                Path mcmeta = folder.resolve("pack.mcmeta");
                boolean isPack = Files.isRegularFile(manifest, LinkOption.NOFOLLOW_LINKS);
                boolean isRes = Files.isRegularFile(mcmeta, LinkOption.NOFOLLOW_LINKS);
                if (!isPack && !isRes) continue;
                inv.hasAnyPacks = true;
                String lowerName = folder.getFileName().toString().toLowerCase(Locale.ROOT);
                inv.existingLowerPackNames.add(lowerName);
                fp.append(lowerName).append(';');
                if (!isPack) continue;
                try {
                    byte[] rawManifest = Files.readAllBytes(manifest);
                    fp.append(sha256(rawManifest)).append('|');
                    JsonObject pm = JsonParser.parseString(new String(rawManifest, StandardCharsets.UTF_8)).getAsJsonObject();
                    if (!pm.has("entries") || !pm.get("entries").isJsonArray()) continue;
                    for (JsonElement elem : pm.getAsJsonArray("entries")) {
                        JsonObject entry = elem.getAsJsonObject();
                        String kind = entry.get("kind").getAsString();
                        Path entryFile = folder.resolve(entry.get("path").getAsString());
                        if (!Files.isRegularFile(entryFile)) continue;
                        if ("unit".equals(kind)) {
                            JsonObject u = JsonParser.parseString(Files.readString(entryFile)).getAsJsonObject();
                            if (u.has("numericId") && !u.get("numericId").isJsonNull()) {
                                inv.declaredUnitIds.add(Integer.toString(u.get("numericId").getAsInt()));
                            } else if (u.has("unitId") && !u.get("unitId").isJsonNull()) {
                                inv.declaredUnitIds.add(Integer.toString(u.get("unitId").getAsInt()));
                            }
                        } else if ("table_fragment".equals(kind)) {
                            JsonObject tf = JsonParser.parseString(Files.readString(entryFile)).getAsJsonObject();
                            if (!tf.has("rows")) continue;
                            for (JsonElement re : tf.getAsJsonArray("rows")) {
                                JsonObject row = re.getAsJsonObject();
                                String table = row.get("table").getAsString();
                                if (row.get("position").getAsLong() == 0L
                                        && (!row.has("path") || row.getAsJsonArray("path").isEmpty())
                                        && (!row.has("key") || row.get("key").isJsonNull())) {
                                    inv.existingPos0Tables.add(table);
                                }
                                if ("world-catalog.json".equals(table) && row.has("path")) {
                                    JsonArray rp = row.getAsJsonArray("path");
                                    if (rp.size() == 1 && "entries".equals(rp.get(0).getAsString())
                                            && row.get("value").isJsonObject()
                                            && row.getAsJsonObject("value").has("unitId")) {
                                        inv.declaredUnitIds.add(Integer.toString(
                                                row.getAsJsonObject("value").get("unitId").getAsInt()));
                                    }
                                }
                            }
                        } else if ("media_index".equals(kind)) {
                            JsonObject mi = JsonParser.parseString(Files.readString(entryFile)).getAsJsonObject();
                            if (mi.has("data") && mi.get("data").isJsonObject()) {
                                inv.existingMediaModels.addAll(mi.getAsJsonObject("data").keySet());
                            }
                        }
                    }
                } catch (IOException error) {
                    throw new IllegalStateException("failed scanning pack " + folder, error);
                }
            }
        }
        inv.fingerprint = sha256(fp.toString().getBytes(StandardCharsets.UTF_8));
        return inv;
    }

    private static IdentityValues parseIdentity(Path file) {
        try {
            JsonObject obj = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            return new IdentityValues(obj.get("namespace").getAsString(), obj.get("root").getAsString());
        } catch (IOException error) {
            throw new IllegalStateException("unreadable content identity: " + file, error);
        }
    }

    private static boolean hasLegacyNonPackContent() {
        if (suppressLegacyCheckForTests) return false;
        if (!System.getProperty(ContentIdentity.PROPERTY, "").isBlank()) return true;
        if (OriginalContentRoot.get() != null) return true;
        if (ContentIdentity.hasInstalledMod()) return true;
        return BuiltinDefaultPacks.class.getResource("/" + ContentIdentity.FILE) != null;
    }

    private static IdentityValues readLegacyIdentity() {
        Path folder = OriginalContentRoot.get();
        if (folder != null && Files.isRegularFile(folder.resolve(ContentIdentity.FILE))) {
            return parseIdentity(folder.resolve(ContentIdentity.FILE));
        }
        try (InputStream in = BuiltinDefaultPacks.class.getResourceAsStream("/" + ContentIdentity.FILE)) {
            if (in != null) {
                JsonObject obj = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                return new IdentityValues(obj.get("namespace").getAsString(), obj.get("root").getAsString());
            }
        } catch (IOException ignored) {
        }
        String prop = System.getProperty(ContentIdentity.PROPERTY, "");
        if (!prop.isBlank() && Files.isRegularFile(Path.of(prop))) {
            return parseIdentity(Path.of(prop));
        }
        if (ContentIdentity.hasInstalledMod()) {
            return new IdentityValues(ContentIdentity.namespace(), ContentIdentity.root());
        }
        return null;
    }

    // -----------------------------------------------------------------------
    // Materializers
    // -----------------------------------------------------------------------

    private static void materializeRawCollection(BuiltinSource source, Path target, String markerValue) throws IOException {
        if (isReady(target, markerValue)) return;
        Path staging = prepareStaging(target);
        Map<String, Path> written = new HashMap<>();
        for (String rel : source.files().keySet()) {
            writeShared(source, rel, staging.resolve(rel), written);
        }
        commitStaging(staging, target, markerValue);
    }

    private static void materializeCustomMerge(BuiltinSource source, Path target, UserInventory inv) throws IOException {
        String marker = "custom:" + inv.fingerprint;
        if (isReady(target, marker)) return;
        Path staging = prepareStaging(target);
        writeBytes(staging.resolve(ContentIdentity.FILE), source.read(ContentIdentity.FILE));

        Map<String, Path> written = new HashMap<>();
        List<String> selectedFolders = new ArrayList<>();
        selectedFolders.add(BASE_RESOURCES_PACK);
        selectedFolders.add(BASE_TABLES_PACK);
        selectedFolders.add(FALLBACK_0435_STEM + "-media");
        selectedFolders.add(FALLBACK_0435_STEM + "-resources");
        selectedFolders.add(FALLBACK_90009_STEM + "-media");
        selectedFolders.add(FALLBACK_90009_STEM + "-resources");
        for (UnitGroup group : source.groups()) {
            if (group.declaredIn(inv.declaredUnitIds)) continue;
            for (String stem : group.packStems()) {
                selectedFolders.add(stem + "-media");
                selectedFolders.add(stem + "-resources");
            }
        }
        for (String folder : selectedFolders) {
            String outFolder = nonCollidingFolder(folder, inv.existingLowerPackNames);
            String prefix = folder + "/";
            for (String rel : source.files().keySet()) {
                if (!rel.startsWith(prefix)) continue;
                String inner = rel.substring(prefix.length());
                Path dest = staging.resolve(outFolder).resolve(inner);
                if (folder.equals(BASE_TABLES_PACK) && !inv.existingPos0Tables.isEmpty()) {
                    // This pack's manifest is rewritten below, so none of its files may share storage.
                    byte[] bytes = source.read(rel);
                    if (inner.equals("tables/base.ctable.json")) bytes = filterOutPos0Tables(bytes, inv.existingPos0Tables);
                    writeBytes(dest, bytes);
                } else {
                    writeShared(source, rel, dest, written);
                }
            }
            if (folder.equals(BASE_TABLES_PACK) && !inv.existingPos0Tables.isEmpty()) {
                recomputePackManifest(staging.resolve(outFolder));
            }
        }
        commitStaging(staging, target, marker);
    }

    private static void materializeAdaptedOverlay(BuiltinSource source, Path target,
                                                  UserInventory inv, IdentityValues id) throws IOException {
        String marker = "adapted:" + id.namespace() + ":" + id.root() + ":" + inv.fingerprint;
        if (isReady(target, marker)) return;
        Path staging = prepareStaging(target);

        boolean sameIdentity = BUILTIN_NAMESPACE.equals(id.namespace()) && BUILTIN_ROOT.equals(id.root());
        Set<String> neededTables = new LinkedHashSet<>();

        for (UnitGroup group : source.groups()) {
            if (group.declaredIn(inv.declaredUnitIds)) continue;
            for (String stem : group.packStems()) {
                for (String suffix : List.of("-media", "-resources")) {
                    String folder = stem + suffix;
                    String outFolder = nonCollidingFolder(folder, inv.existingLowerPackNames);
                    String prefix = folder + "/";
                    for (String rel : source.files().keySet()) {
                        if (!rel.startsWith(prefix)) continue;
                        String inner = rel.substring(prefix.length());
                        byte[] bytes = source.read(rel);
                        String outInner = sameIdentity ? inner : adaptResourcePath(inner, id);
                        if (suffix.equals("-media") && inner.endsWith(".ctable.json")) {
                            collectReferencedTables(bytes, neededTables);
                            bytes = stripPos0Rows(bytes, inv.existingPos0Tables);
                        }
                        if (!sameIdentity && isTextFile(outInner)) {
                            bytes = rewriteIdentityText(bytes, id);
                        } else if (!sameIdentity && outInner.endsWith(".canim")) {
                            bytes = rewriteClipIdentity(bytes, id);
                        }
                        writeBytes(staging.resolve(outFolder).resolve(outInner), bytes);
                    }
                    recomputePackManifest(staging.resolve(outFolder));
                }
            }
        }

        // Synthesize missing position=0 skeletons (e.g. unit_environment when user imports layer-00 alone).
        Set<String> missingTables = new LinkedHashSet<>(neededTables);
        missingTables.removeAll(inv.existingPos0Tables);
        if (!missingTables.isEmpty()) {
            byte[] baseTableBytes = source.read(BASE_TABLES_PACK + "/tables/base.ctable.json");
            JsonObject baseDoc = JsonParser.parseString(new String(baseTableBytes, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray filtered = new JsonArray();
            for (JsonElement elem : baseDoc.getAsJsonArray("rows")) {
                JsonObject row = elem.getAsJsonObject();
                if (missingTables.contains(row.get("table").getAsString())) {
                    filtered.add(elem);
                }
            }
            if (!filtered.isEmpty()) {
                JsonObject outFrag = new JsonObject();
                outFrag.addProperty("format", "combat-table-fragment");
                outFrag.addProperty("version", 1);
                outFrag.addProperty("id", "builtin:tables/missing-skeletons");
                outFrag.add("rows", filtered);
                byte[] fragBytes = (PRETTY_GSON.toJson(outFrag) + "\n").getBytes(StandardCharsets.UTF_8);
                if (!sameIdentity) fragBytes = rewriteIdentityText(fragBytes, id);

                String skelFolder = nonCollidingFolder("00-builtin-missing-skeletons", inv.existingLowerPackNames);
                Path skelDir = staging.resolve(skelFolder);
                writeBytes(skelDir.resolve("tables/base.ctable.json"), fragBytes);
                JsonObject entry = new JsonObject();
                entry.addProperty("id", "builtin:tables/missing-skeletons");
                entry.addProperty("kind", "table_fragment");
                entry.addProperty("path", "tables/base.ctable.json");
                entry.addProperty("sha256", sha256(fragBytes));
                JsonArray entries = new JsonArray();
                entries.add(entry);
                JsonObject pm = new JsonObject();
                pm.addProperty("format", "combat-pack");
                pm.addProperty("version", 1);
                pm.addProperty("id", "builtin:missing-skeletons");
                pm.addProperty("license", "LicenseRef-CapsuleArena-Builtin");
                pm.add("entries", entries);
                writeBytes(skelDir.resolve("pack.json"), (PRETTY_GSON.toJson(pm) + "\n").getBytes(StandardCharsets.UTF_8));
            }
        }

        commitStaging(staging, target, marker);
    }

    private static String nonCollidingFolder(String preferred, Set<String> usedLowerNames) {
        String candidate = preferred;
        if (usedLowerNames.contains(candidate.toLowerCase(Locale.ROOT))) {
            candidate = "builtin-" + preferred;
        }
        usedLowerNames.add(candidate.toLowerCase(Locale.ROOT));
        return candidate;
    }

    private static void collectReferencedTables(byte[] ctableBytes, Set<String> outTables) {
        JsonObject doc = JsonParser.parseString(new String(ctableBytes, StandardCharsets.UTF_8)).getAsJsonObject();
        for (JsonElement e : doc.getAsJsonArray("rows")) {
            outTables.add(e.getAsJsonObject().get("table").getAsString());
        }
    }

    private static byte[] stripPos0Rows(byte[] ctableBytes, Set<String> existingPos0) {
        JsonObject doc = JsonParser.parseString(new String(ctableBytes, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray kept = new JsonArray();
        for (JsonElement e : doc.getAsJsonArray("rows")) {
            JsonObject row = e.getAsJsonObject();
            boolean isPos0 = row.get("position").getAsLong() == 0L
                    && (!row.has("path") || row.getAsJsonArray("path").isEmpty())
                    && (!row.has("key") || row.get("key").isJsonNull());
            if (isPos0 && !existingPos0.add(row.get("table").getAsString())) {
                continue;
            }
            kept.add(e);
        }
        doc.add("rows", kept);
        return (PRETTY_GSON.toJson(doc) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] filterOutPos0Tables(byte[] baseBytes, Set<String> existingPos0) {
        JsonObject doc = JsonParser.parseString(new String(baseBytes, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray kept = new JsonArray();
        for (JsonElement e : doc.getAsJsonArray("rows")) {
            JsonObject row = e.getAsJsonObject();
            if (existingPos0.contains(row.get("table").getAsString())) continue;
            kept.add(e);
        }
        doc.add("rows", kept);
        return (PRETTY_GSON.toJson(doc) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    private static void recomputePackManifest(Path packDir) throws IOException {
        Path manifestPath = packDir.resolve("pack.json");
        if (!Files.isRegularFile(manifestPath)) return;
        JsonObject pm = JsonParser.parseString(Files.readString(manifestPath)).getAsJsonObject();
        for (JsonElement e : pm.getAsJsonArray("entries")) {
            JsonObject entry = e.getAsJsonObject();
            Path target = packDir.resolve(entry.get("path").getAsString());
            if (Files.isRegularFile(target)) {
                entry.addProperty("sha256", sha256(Files.readAllBytes(target)));
            }
        }
        Files.writeString(manifestPath, PRETTY_GSON.toJson(pm) + "\n", StandardCharsets.UTF_8);
    }

    private static String adaptResourcePath(String inner, IdentityValues id) {
        if (!inner.startsWith("assets/" + BUILTIN_NAMESPACE + "/")) return inner;
        String tail = inner.substring(("assets/" + BUILTIN_NAMESPACE + "/").length());
        if (tail.startsWith(BUILTIN_ROOT + "/")) {
            tail = id.root() + "/" + tail.substring((BUILTIN_ROOT + "/").length());
        } else if (tail.startsWith("textures/" + BUILTIN_ROOT + "/")) {
            tail = "textures/" + id.root() + "/" + tail.substring(("textures/" + BUILTIN_ROOT + "/").length());
        } else if (tail.startsWith("sounds/" + BUILTIN_ROOT + "/")) {
            tail = "sounds/" + id.root() + "/" + tail.substring(("sounds/" + BUILTIN_ROOT + "/").length());
        }
        return "assets/" + id.namespace() + "/" + tail;
    }

    private static boolean isTextFile(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".json") || lower.endsWith(".mcmeta");
    }

    private static byte[] rewriteIdentityText(byte[] bytes, IdentityValues id) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        text = text.replace(BUILTIN_NAMESPACE + ":", id.namespace() + ":")
                .replace(BUILTIN_NAMESPACE + "/", id.namespace() + "/")
                .replace("\"" + BUILTIN_ROOT + "/", "\"" + id.root() + "/")
                .replace(":" + BUILTIN_ROOT + "/", ":" + id.root() + "/")
                .replace("/" + BUILTIN_ROOT + "/", "/" + id.root() + "/")
                .replace("\"" + BUILTIN_ROOT + ".", "\"" + id.root() + ".");
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** A binary clip starts with magic, version, its own id and its rig's id. The rest carries no identity. */
    static byte[] rewriteClipIdentity(byte[] bytes, String namespace) throws IOException {
        var in = new DataInputStream(new ByteArrayInputStream(bytes));
        var out = new ByteArrayOutputStream(bytes.length + 32);
        var data = new DataOutputStream(out);
        data.writeInt(in.readInt());
        data.writeInt(in.readInt());
        for (int i = 0; i < 2; i++) {
            String id = in.readUTF();
            data.writeUTF(id.startsWith(BUILTIN_NAMESPACE + ":")
                    ? namespace + id.substring(BUILTIN_NAMESPACE.length()) : id);
        }
        in.transferTo(data);
        return out.toByteArray();
    }

    private static byte[] rewriteClipIdentity(byte[] bytes, IdentityValues id) throws IOException {
        return rewriteClipIdentity(bytes, id.namespace());
    }

    // -----------------------------------------------------------------------
    // Source loading & disk cache
    // -----------------------------------------------------------------------

    private static BuiltinSource openSource() {
        try (InputStream indexStream = BuiltinDefaultPacks.class.getResourceAsStream(INDEX_RESOURCE)) {
            if (indexStream != null) {
                JsonObject obj = JsonParser.parseString(new String(indexStream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                String digest = obj.get("digest").getAsString();
                Map<String, String> files = new LinkedHashMap<>();
                for (JsonElement e : obj.getAsJsonArray("files")) {
                    JsonObject f = e.getAsJsonObject();
                    files.put(f.get("path").getAsString(), f.get("sha256").getAsString());
                }
                return new BuiltinSource() {
                    @Override public String digest() { return digest; }
                    @Override public Map<String, String> files() { return files; }
                    @Override public byte[] read(String relativePath) throws IOException {
                        try (InputStream in = BuiltinDefaultPacks.class.getResourceAsStream(BLOBS_RESOURCE_PREFIX + files.get(relativePath))) {
                            if (in == null) throw new IOException("missing builtin resource: " + relativePath);
                            return in.readAllBytes();
                        }
                    }
                };
            }
        } catch (IOException error) {
            throw new IllegalStateException("unreadable builtin pack index", error);
        }

        Path localRoot = findLocalBuiltinDir();
        if (localRoot == null) return null;
        try {
            Map<String, String> files = new TreeMap<>();
            StringBuilder digestInput = new StringBuilder();
            try (var walk = Files.walk(localRoot)) {
                List<Path> list = walk.filter(Files::isRegularFile).sorted().toList();
                for (Path p : list) {
                    String rel = localRoot.relativize(p).toString().replace('\\', '/');
                    String hash = sha256(Files.readAllBytes(p));
                    files.put(rel, hash);
                    digestInput.append(rel).append('=').append(hash).append('\n');
                }
            }
            String digest = sha256(digestInput.toString().getBytes(StandardCharsets.UTF_8));
            return new BuiltinSource() {
                @Override public String digest() { return digest; }
                @Override public Map<String, String> files() { return files; }
                @Override public byte[] read(String relativePath) throws IOException {
                    return Files.readAllBytes(localRoot.resolve(relativePath));
                }
            };
        } catch (IOException error) {
            throw new IllegalStateException("unreadable local builtin-packs dir " + localRoot, error);
        }
    }

    private static Path findLocalBuiltinDir() {
        List<Path> candidates = new ArrayList<>();
        String rootProp = System.getProperty("capsulearena.tests.projectRoot", "");
        if (!rootProp.isBlank()) candidates.add(Path.of(rootProp).resolve("builtin/default-packs"));
        candidates.add(Path.of("builtin/default-packs"));
        candidates.add(Path.of("../builtin/default-packs"));
        candidates.add(Path.of("../../builtin/default-packs"));
        for (Path c : candidates) {
            if (Files.isRegularFile(c.resolve(ContentIdentity.FILE))) return c.toAbsolutePath().normalize();
        }
        return null;
    }

    private static Path cacheRoot(String sourceDigest) {
        if (cacheOverrideForTests != null) return cacheOverrideForTests.resolve(sourceDigest.substring(0, 16));
        String prop = System.getProperty(CACHE_DIR_PROPERTY, "");
        if (!prop.isBlank()) return Path.of(prop).resolve(sourceDigest.substring(0, 16));
        Path gameDir = tryFmlGameDir();
        if (gameDir != null) return gameDir.resolve("capsulearena/.builtin-cache").resolve(sourceDigest.substring(0, 16));
        return Path.of("capsulearena/.builtin-cache").resolve(sourceDigest.substring(0, 16));
    }

    private static Path tryFmlGameDir() {
        try {
            Class<?> fmlPaths = Class.forName("net.neoforged.fml.loading.FMLPaths");
            Object field = fmlPaths.getField("GAMEDIR").get(null);
            Method get = field.getClass().getMethod("get");
            Object result = get.invoke(field);
            return result instanceof Path p ? p : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isReady(Path target, String markerValue) throws IOException {
        Path ready = target.resolve(".ready");
        return Files.isDirectory(target) && Files.isRegularFile(ready) && markerValue.equals(Files.readString(ready).trim());
    }

    private static Path prepareStaging(Path target) throws IOException {
        Files.createDirectories(target.getParent());
        Path staging = target.getParent().resolve(target.getFileName() + ".staging-" + ProcessHandle.current().pid());
        if (Files.exists(staging)) deleteRecursively(staging);
        Files.createDirectories(staging);
        return staging;
    }

    private static void commitStaging(Path staging, Path target, String markerValue) throws IOException {
        Files.writeString(staging.resolve(".ready"), markerValue + "\n", StandardCharsets.UTF_8);
        if (Files.exists(target)) deleteRecursively(target);
        Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING);
        dropOutdatedCaches(target);
    }

    /** Earlier versions' copies and copies made for a different pack selection are never read again. */
    private static void dropOutdatedCaches(Path target) {
        Path version = target.getParent();
        dropSiblings(target, "standalone|(custom|adapted)-.+");
        dropSiblings(version, "[0-9a-f]{16}");
    }

    private static void dropSiblings(Path kept, String names) {
        try (var stream = Files.list(kept.getParent())) {
            for (Path other : stream.filter(Files::isDirectory).toList()) {
                String name = other.getFileName().toString();
                if (!other.equals(kept) && name.matches(names) && !name.contains(".staging-")) deleteRecursively(other);
            }
        } catch (IOException inUse) {
            // Another running copy still holds them. The next change tries again.
        }
    }

    private static void deleteRecursively(Path dir) throws IOException {
        try (var walk = Files.walk(dir)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }

    /** Forms of one character repeat large pictures. Store each distinct file once where the disk allows it. */
    private static void writeShared(BuiltinSource source, String rel, Path dest, Map<String, Path> written) throws IOException {
        Path first = written.putIfAbsent(source.files().get(rel), dest);
        if (first != null) {
            try {
                Files.createDirectories(dest.getParent());
                Files.createLink(dest, first);
                return;
            } catch (IOException | UnsupportedOperationException unsupported) {
                Files.deleteIfExists(dest);
            }
        }
        writeBytes(dest, source.read(rel));
    }

    private static void writeBytes(Path dest, byte[] bytes) throws IOException {
        Files.createDirectories(dest.getParent());
        Files.write(dest, bytes);
    }

    private static String shortHash(String hex) {
        return hex.length() > 16 ? hex.substring(0, 16) : hex;
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
