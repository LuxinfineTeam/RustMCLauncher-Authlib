package team.luxinfine.authlib.boot;

import team.luxinfine.mcsplitter.api.Environment;
import team.luxinfine.mcsplitter.api.TargetSide;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.instrument.ClassFileTransformer;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.ProtectionDomain;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.logging.Logger;

@Environment(TargetSide.SERVER)
final class AuthlibTransformer implements ClassFileTransformer {
    private static final Logger LOGGER = Logger.getLogger("AuthLib");
    private static final String PREFIX = "com/mojang/authlib/";
    private static final String INDEX = "META-INF/rustlauncher/authlib-patches.properties";
    private final Map<String, Patch> patches = new HashMap<>();
    private final Path agentPath;

    AuthlibTransformer(JarFile agent) throws IOException {
        agentPath = Paths.get(agent.getName()).toAbsolutePath().normalize();
        Properties index = new Properties();
        JarEntry indexEntry = agent.getJarEntry(INDEX);
        if (indexEntry == null) throw new IOException("Missing Authlib patch index in " + agent.getName());
        try (InputStream input = agent.getInputStream(indexEntry)) {
            index.load(input);
        }
        for (String name : index.stringPropertyNames()) {
            patches.put(name, new Patch(index.getProperty(name), readClass(agent, name + ".class")));
        }
    }

    boolean hasPatches() {
        return !patches.isEmpty();
    }

    @Override
    public byte[] transform(ClassLoader loader, String name, Class<?> redefining, ProtectionDomain domain, byte[] bytes) {
        //Если класс не из authlib либо мы его НЕ патчили - грузим оригинальные байты
        if (name == null || !name.startsWith(PREFIX)) return null;
        Patch patch = patches.get(name);
        if (patch == null || Arrays.equals(bytes, patch.bytes)) return null;

        //Если класс загрузился строго из НАШЕГО authlib-jar - то спокойно разрешаем оригинальные байты
        Path sourcePath = codeSourcePath(domain);
        if (agentPath.equals(sourcePath)) return null;

        //Здесь уже начинается загрузка патченного нами класса authlib
        //Если хеш байтов совпадает с оригинальным майнкрафт классом - значит всё безопасно, подменяем класс на наш патч
        if (patch.originalHash.equals(sha256(bytes))) return patch.bytes.clone();

        // Упаковщик или ремаппер могут записать Authlib заново. Сравнение с
        // файлом показывает, менялся ли этот байткод после чтения из JAR.
        byte[] source = readCodeSource(sourcePath, name + ".class");
        if (Arrays.equals(source, patch.bytes)) return null;
        if (Arrays.equals(bytes, source)) return patch.bytes.clone();

        //Этот случай произойдет, если класс, который мы запатчили, был кем-то изменён в рантайме и загружен не из нашего Jar
        //В этом случае невозможно гарантировать, что всё пройдет корректно - вызываем краш
        LOGGER.severe("Rejecting Authlib class " + name + ": bytecode differs from the original and its code source (" + sourcePath + ")");
        // JVM игнорирует исключение из transform и может принять пустой массив
        // за отсутствие подстановки. Один невалидный байт вызывает ClassFormatError.
        return new byte[]{0};
    }

    private static Path codeSourcePath(ProtectionDomain domain) {
        CodeSource source = domain == null ? null : domain.getCodeSource();
        URL location = source == null ? null : source.getLocation();
        if (location == null) return null;

        try {
            if ("jar".equals(location.getProtocol())) {
                URLConnection connection = location.openConnection();
                if (!(connection instanceof JarURLConnection)) return null;
                location = ((JarURLConnection) connection).getJarFileURL();
            }
            if (!"file".equals(location.getProtocol())) return null;
            return Paths.get(location.toURI()).toAbsolutePath().normalize();
        } catch (IOException | URISyntaxException | IllegalArgumentException e) {
            return null;
        }
    }

    private static byte[] readCodeSource(Path path, String entry) {
        if (path == null) return null;
        try {
            if (Files.isDirectory(path)) return Files.readAllBytes(path.resolve(entry));
            try (JarFile jar = new JarFile(path.toFile())) {
                return readClass(jar, entry);
            }
        } catch (IOException e) {
            return null;
        }
    }

    private static byte[] readClass(JarFile jar, String path) throws IOException {
        JarEntry entry = jar.getJarEntry(path);
        if (entry == null) throw new IOException("Missing class " + path + " in " + jar.getName());
        try (InputStream input = jar.getInputStream(entry)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hash = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                hash.append(Character.forDigit((value & 0xf0) >>> 4, 16));
                hash.append(Character.forDigit(value & 0x0f, 16));
            }
            return hash.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private static final class Patch {
        private final String originalHash;
        private final byte[] bytes;

        private Patch(String originalHash, byte[] bytes) {
            this.originalHash = originalHash;
            this.bytes = bytes;
        }
    }
}
