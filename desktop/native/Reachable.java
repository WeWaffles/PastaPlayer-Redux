import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.stream.*;

/**
 * Lists what native libraries look up by name, for GraalVM to keep: it only keeps what it sees being used, and it
 * can't see into those. Java's own window and font code, FFmpeg, SQLite, JNA and Skia all do this.
 *
 *   java Reachable.java <folder for the list> <class path>
 */
public class Reachable {
    /** Of Java itself: everything there. */
    static final String[] JAVA = {"java/awt/", "sun/awt/", "sun/java2d/", "sun/font/", "sun/swing/", "javax/swing/plaf/", "com/sun/java/swing/plaf/", "javax/sound/sampled/", "com/sun/media/sound/"};
    /** Of the libraries, those with a native half. */
    static final String[] LIBRARIES = {"org/sqlite/", "com/sun/jna/", "org/bytedeco/javacpp/", "org/bytedeco/ffmpeg/", "org/jetbrains/skiko/", "org/jetbrains/skia/", "com/rigatoni534/pastaplayer/ui/WindowsFrame"};
    /** Tools of theirs that need things which aren't there. */
    static final String[] NOT = {"org/bytedeco/javacpp/tools/", "org/bytedeco/javacpp/indexer/", "org/sqlite/nativeimage/", "java/awt/desktop/", "sun/awt/www/"};

    public static void main(String[] args) throws Exception {
        var names = new TreeSet<String>();
        var jrt = FileSystems.getFileSystem(URI.create("jrt:/"));
        try (Stream<Path> all = Files.walk(jrt.getPath("/modules/java.desktop"))) {
            all.map(p -> p.toString().substring("/modules/java.desktop".length())).map(p -> p.startsWith("/") ? p.substring(1) : p).forEach(p -> add(names, p, JAVA));
        }
        for (String jar : args[1].split(File.pathSeparator)) {
            if (!jar.endsWith(".jar")) continue;
            try (var j = new JarFile(jar)) { j.stream().forEach(e -> add(names, e.getName(), LIBRARIES)); }
        }
        // What the native libraries ask of the basics.
        for (String c : List.of("java.lang.Runnable", "java.lang.Thread", "java.lang.Throwable", "java.lang.Object", "java.lang.String", "java.lang.Class", "java.lang.ClassLoader", "java.lang.System",
            "java.util.Map", "java.util.HashMap", "java.util.List", "java.util.ArrayList", "java.util.Locale", "java.lang.reflect.Method", "java.lang.reflect.Constructor", "java.nio.Buffer", "java.nio.ByteBuffer", "java.nio.ByteOrder",
            "java.beans.PropertyChangeEvent", "java.sql.SQLException", "kotlin.Pair",
            "boolean[]", "byte[]", "char[]", "short[]", "int[]", "long[]", "float[]", "double[]", "byte[][]", "java.lang.Object[]", "java.lang.String[]", "java.lang.Class[]",
            "sun.awt.FontDescriptor[]", "org.jetbrains.skia.FontFeature[]")) names.add(c);
        var out = new StringBuilder("{\"reflection\":[\n");
        out.append(names.stream().map(Reachable::entry).collect(Collectors.joining(",\n")));
        out.append("\n],\"resources\":[\n");
        out.append(Stream.of("drawable/**", "fonts/**", "carbonara/**", "org/sqlite/**", "sqlite-jdbc.properties", "com/sun/jna/**/*jnidispatch*", "org/bytedeco/**/*.dll", "org/bytedeco/**/*.so*", "org/bytedeco/**/*.properties", "META-INF/maven/org.bytedeco/**", "META-INF/services/**", "META-INF/versions/**/sqlite-jdbc.properties")
            .map(g -> "{\"glob\":\"" + g + "\"}").collect(Collectors.joining(",\n")));
        // The folder picker's icons, where there's no Windows to bring its own.
        out.append(Stream.of("metal", "basic").map(l -> ",\n{\"module\":\"java.desktop\",\"glob\":\"javax/swing/plaf/" + l + "/icons/**\"}").collect(Collectors.joining()));
        out.append("\n]}\n");
        Files.createDirectories(Path.of(args[0]));
        Files.writeString(Path.of(args[0], "reachability-metadata.json"), out, StandardCharsets.UTF_8);
        System.out.println(names.size() + " classes");
    }

    static void add(Set<String> to, String path, String[] from) {
        if (!path.endsWith(".class") || path.endsWith("-info.class")) return;
        if (Arrays.stream(from).anyMatch(path::startsWith) && Arrays.stream(NOT).noneMatch(path::startsWith)) to.add(path.substring(0, path.length() - 6).replace('/', '.'));
    }

    static String entry(String c) {
        // FFmpeg's functions are native methods themselves. Only its callbacks are called from there.
        boolean many = c.startsWith("org.bytedeco.ffmpeg.global.") || c.startsWith("org.bytedeco.ffmpeg.") && !Character.isLowerCase(c.charAt(c.lastIndexOf('.') + 1)) && !c.contains("_");
        return "{\"type\":\"" + c + "\",\"jniAccessible\":true,\"allDeclaredFields\":true,\"allDeclaredConstructors\":true" + (many ? "" : ",\"allDeclaredMethods\":true") + "}";
    }
}
