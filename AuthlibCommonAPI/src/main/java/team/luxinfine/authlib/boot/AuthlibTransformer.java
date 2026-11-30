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
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.util.HashMap;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

@Environment(TargetSide.SERVER)
final class AuthlibTransformer implements ClassFileTransformer {
    private final Map<String, byte[]> patches = new HashMap<>();
    private final Path agentPath;

    AuthlibTransformer(JarFile agent) throws IOException {
        agentPath = Paths.get(agent.getName()).toAbsolutePath().normalize();
        String patchedClasses = agent.getManifest().getMainAttributes().getValue("Authlib-Patched-Classes");
        if (patchedClasses == null || patchedClasses.isEmpty()) return;
        for (String path : patchedClasses.split(" ")) {
            patches.put(path.substring(0, path.length() - ".class".length()), readClass(agent, path));
        }
    }

    boolean hasPatches() {
        return !patches.isEmpty();
    }

    @Override
    public byte[] transform(ClassLoader loader, String name, Class<?> redefining, ProtectionDomain domain, byte[] bytes) {
        byte[] patch = patches.get(name);
        //Если класс мы НЕ патчили или байткод файла загружен из нашего Authlib.jar - грузим ориг байткод
        //В остальных случаях подменяем на наш код патча
        return patch == null || agentPath.equals(codeSourcePath(domain)) ? null : patch.clone();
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

}
