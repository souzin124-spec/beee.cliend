package me.beee.sky;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import me.beee.module.ConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

/**
 * Finds sky packs in beee/skies and loads their layers. A pack is a .zip, a folder or a .png.
 * OptiFine/MCPatcher overworld layers are read; a lone image is treated as one 3x2 cube sheet.
 * Call everything from the client thread.
 */
public final class SkyPackManager {
    public static final String DEFAULT_NAME = "fa1l_Sky_Anime_Meteor_Dream.zip";
    private static final String DEFAULT_PAGE =
            "https://www.mediafire.com/file/xh71ximva9ip7ed/fa1l_Sky_Anime_Meteor_Dream.zip/file";
    private static final long MAX_DOWNLOAD = 150L * 1024 * 1024;
    private static final int MAX_LAYERS = 8;

    private static final List<SkyLayer> layers = new ArrayList<>();
    private static List<String> cache;
    private static String loaded;
    private static volatile boolean downloading;

    private SkyPackManager() {
    }

    public static Path folder() {
        Path p = ConfigManager.dir().resolve("skies");
        try {
            Files.createDirectories(p);
        } catch (IOException e) {
            System.err.println("[beee] cannot create " + p + ": " + e);
        }
        return p;
    }

    public static void openFolder() {
        Util.getOperatingSystem().open(folder().toFile());
    }

    public static boolean hasDefault() {
        return Files.isRegularFile(folder().resolve(DEFAULT_NAME));
    }

    public static List<String> list() {
        if (cache == null) {
            try (Stream<Path> s = Files.list(folder())) {
                cache = s.filter(p -> Files.isDirectory(p)
                                || lower(p).endsWith(".zip") || lower(p).endsWith(".png"))
                        .map(p -> p.getFileName().toString()).sorted().toList();
            } catch (IOException e) {
                cache = List.of();
            }
        }
        return cache;
    }

    public static void reload() {
        unload();
        cache = null;
    }

    public static void unload() {
        MinecraftClient mc = MinecraftClient.getInstance();
        for (SkyLayer l : layers) mc.getTextureManager().destroyTexture(l.texture());
        layers.clear();
        loaded = null;
    }

    public static List<SkyLayer> layers(String name) {
        if (!name.equals(loaded)) {
            unload();
            loaded = name; // set first so a broken pack is not retried every frame
            if (!list().contains(name)) return layers;
            try {
                load(folder().resolve(name));
                if (layers.isEmpty()) message("No sky images found in " + name);
            } catch (Exception e) {
                message("Could not load " + name + ": " + e.getMessage());
            }
        }
        return layers;
    }

    private static void load(Path pack) throws IOException {
        if (lower(pack).endsWith(".png")) {
            addLayer(pack, new Properties());
        } else if (Files.isDirectory(pack)) {
            loadTree(pack);
        } else {
            try (FileSystem zip = FileSystems.newFileSystem(pack)) {
                loadTree(zip.getPath("/"));
            }
        }
    }

    private static void loadTree(Path root) throws IOException {
        List<Path> files;
        try (Stream<Path> s = Files.walk(root)) {
            files = s.filter(Files::isRegularFile).toList();
        }
        List<Path> props = files.stream()
                .filter(p -> slashed(p).matches(".*/sky/world0/sky\\d+\\.properties"))
                .sorted(Comparator.comparingInt((Path p) -> Integer.parseInt(p.getFileName().toString().replaceAll("\\D", ""))))
                .toList();
        for (Path p : props) {
            if (layers.size() >= MAX_LAYERS) break;
            Properties pr = new Properties();
            try (InputStream in = Files.newInputStream(p)) {
                pr.load(in);
            }
            Path image = resolve(root, p, pr.getProperty("source"));
            if (image != null && Files.isRegularFile(image)) addLayer(image, pr);
        }
        if (layers.isEmpty()) {
            // No usable properties: take the largest image, preferring ones in a sky folder.
            Path best = files.stream().filter(p -> lower(p).endsWith(".png") && !lower(p).endsWith("pack.png"))
                    .max(Comparator.comparing((Path p) -> slashed(p).contains("/sky/"))
                            .thenComparingLong(SkyPackManager::size))
                    .orElse(null);
            if (best != null) addLayer(best, new Properties());
        }
    }

    private static long size(Path p) {
        try {
            return Files.size(p);
        } catch (IOException e) {
            return 0;
        }
    }

    private static Path resolve(Path root, Path props, String source) {
        String name = props.getFileName().toString().replace(".properties", ".png");
        if (source == null || source.isBlank()) return props.resolveSibling(name);
        source = source.trim();
        if (source.startsWith("./")) return props.resolveSibling(source.substring(2));
        if (!source.contains("/")) return props.resolveSibling(source);
        // "assets/ns/path", "ns:path" or a path relative to assets/minecraft
        String full = source.startsWith("assets/") ? source
                : source.contains(":") ? "assets/" + source.replace(':', '/') : "assets/minecraft/" + source;
        Path base = props;
        while (base != null && !Files.isDirectory(base.resolve("assets"))) base = base.getParent();
        Path result = (base == null ? root : base).resolve(full).normalize();
        return result.startsWith(root) ? result : null; // never read outside the pack
    }

    private static void addLayer(Path image, Properties pr) throws IOException {
        NativeImage img;
        try (InputStream in = Files.newInputStream(image)) {
            img = NativeImage.read(in);
        }
        // Additive packs: turn brightness into alpha so black becomes see-through.
        String blend = pr.getProperty("blend", pr.isEmpty() ? "replace" : "add").trim();
        if (blend.equals("add") || blend.equals("screen")) {
            for (int y = 0; y < img.getHeight(); y++) {
                for (int x = 0; x < img.getWidth(); x++) {
                    int c = img.getColorArgb(x, y);
                    int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                    int m = Math.max(r, Math.max(g, b));
                    int a = m * (c >>> 24) / 255;
                    if (m > 0) {
                        r = r * 255 / m;
                        g = g * 255 / m;
                        b = b * 255 / m;
                    }
                    img.setColorArgb(x, y, (a << 24) | (r << 16) | (g << 8) | b);
                }
            }
        }
        Identifier id = Identifier.of("beee", "sky/layer" + layers.size());
        MinecraftClient.getInstance().getTextureManager()
                .registerTexture(id, new NativeImageBackedTexture(() -> "beee sky", img));
        layers.add(SkyLayer.parse(id, pr));
    }

    public static void downloadDefault() {
        if (downloading) return;
        downloading = true;
        Path dir = folder();
        message("Downloading default sky pack...");
        Thread t = new Thread(() -> {
            Path tmp = dir.resolve(DEFAULT_NAME + ".part");
            String result;
            try {
                HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                        .connectTimeout(Duration.ofSeconds(15)).build();
                String page = http.send(request(DEFAULT_PAGE), HttpResponse.BodyHandlers.ofString()).body();
                HttpResponse<InputStream> res = http.send(request(directLink(page)),
                        HttpResponse.BodyHandlers.ofInputStream());
                if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode());
                try (InputStream in = res.body(); var out = Files.newOutputStream(tmp)) {
                    byte[] buf = new byte[65536];
                    long total = 0;
                    for (int n; (n = in.read(buf)) > 0; ) {
                        if ((total += n) > MAX_DOWNLOAD) throw new IOException("file too large");
                        out.write(buf, 0, n);
                    }
                }
                try (FileSystem check = FileSystems.newFileSystem(tmp, (ClassLoader) null)) {
                    check.getRootDirectories();
                }
                Files.move(tmp, dir.resolve(DEFAULT_NAME), StandardCopyOption.REPLACE_EXISTING);
                result = "Default sky pack downloaded";
            } catch (Exception e) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {
                }
                result = "Download failed. Put " + DEFAULT_NAME + " into beee/skies yourself. (" + e.getMessage() + ")";
            }
            String msg = result;
            MinecraftClient.getInstance().execute(() -> {
                reload();
                message(msg);
                downloading = false;
            });
        }, "beee-sky-download");
        t.setDaemon(true);
        t.start();
    }

    private static HttpRequest request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "Mozilla/5.0")
                .timeout(Duration.ofSeconds(60)).build();
    }

    /** MediaFire hands out a page, so the real link has to be read from it. */
    private static String directLink(String page) throws IOException {
        Matcher m = Pattern.compile("href=\"(https://download\\d*\\.mediafire\\.com/[^\"]+)\"").matcher(page);
        if (m.find()) return m.group(1);
        m = Pattern.compile("data-scrambled-url=\"([^\"]+)\"").matcher(page);
        if (m.find()) {
            String url = new String(Base64.getDecoder().decode(m.group(1)), StandardCharsets.UTF_8);
            if (url.matches("https://download\\d*\\.mediafire\\.com/.+")) return url;
        }
        throw new IOException("no download link on page");
    }

    private static void message(String s) {
        System.out.println("[beee] " + s);
        var player = MinecraftClient.getInstance().player;
        if (player != null) player.sendMessage(Text.literal("[beee] " + s), false);
    }

    private static String lower(Path p) {
        return slashed(p).toLowerCase(Locale.ROOT);
    }

    private static String slashed(Path p) {
        return p.toString().replace('\\', '/');
    }
}
