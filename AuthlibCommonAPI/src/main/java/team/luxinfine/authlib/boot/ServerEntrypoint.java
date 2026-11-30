package team.luxinfine.authlib.boot;

import team.luxinfine.mcsplitter.api.Environment;
import team.luxinfine.mcsplitter.api.TargetSide;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.instrument.Instrumentation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.logging.*;
import java.util.jar.JarOutputStream;

@Environment(TargetSide.SERVER)
public final class ServerEntrypoint {
    private static final Logger LOGGER = Logger.getLogger("AuthLib");

    private static final String PROP_LOG_LEVEL = "LFLauncher.LogLevel";

    //Точка входа для -javaagent
    //Пример запуска сервера: java -javaagent:authlib-xxx-server.jar -jar servercore.jar
    public static void premain(String agentArgs, Instrumentation instrumentation) {
        configureLogging();
        try {
            File agentFile = new File(ServerEntrypoint.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            boolean hasUrlHooks;
            try (JarFile agentJar = new JarFile(agentFile)) {
                injectAuthlibImplToBootClasspath(instrumentation, agentJar);
                AuthlibTransformer transformer = new AuthlibTransformer(agentJar);
                if (transformer.hasPatches()) {
                    instrumentation.addTransformer(transformer);
                }
                hasUrlHooks = agentJar.getJarEntry("team/luxinfine/authlib/redirect/JavaURLHooks.class") != null;
            }

            //Чтобы API загрузилось через boot загрузчик, используем рефлексию
            Class<?> commonApi = Class.forName("team.luxinfine.authlib.CommonAPI", true, null);
            commonApi.getMethod("init").invoke(null);
            if (hasUrlHooks) {
                Class.forName("team.luxinfine.authlib.redirect.JavaURLHooks", true, null).getMethod("init").invoke(null);
            }

            LOGGER.info("Authlib Java agent success loaded from " + agentFile);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw new IllegalStateException("Authlib bootstrap initialization failed", cause);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to initialize the Authlib Java agent", e);
        }
    }

    //Настройка дефолтного логгера JUL и уровня логгирования в в log4j
    //Может быть изменена в рантайме конфигурациями log4j.xml
    private static void configureLogging() {
        String configuredLevel = System.getProperty(PROP_LOG_LEVEL, "INFO").trim().toUpperCase();

        Logger root = Logger.getLogger("");
        for (Handler existing : root.getHandlers()) {
            root.removeHandler(existing);
            existing.close();
        }

        ConsoleHandler handler = new ConsoleHandler();
        handler.setLevel(Level.ALL);
        handler.setFormatter(new java.util.logging.Formatter() {
            private final ThreadLocal<SimpleDateFormat> dateFormat = ThreadLocal.withInitial(
                    () -> new SimpleDateFormat("dd.MM.yyyy|HH:mm:ss"));

            @Override
            public String format(LogRecord record) {
                StringBuilder output = new StringBuilder()
                        .append('[').append(dateFormat.get().format(new Date(record.getMillis()))).append("] [")
                        .append(record.getLevel().getName()).append("] ").append(formatMessage(record)).append(System.lineSeparator());
                if (record.getThrown() != null) {
                    StringWriter trace = new StringWriter();
                    record.getThrown().printStackTrace(new PrintWriter(trace));
                    output.append(trace);
                }
                return output.toString();
            }
        });
        root.addHandler(handler);

        switch (configuredLevel) {
            case "TRACE":
                root.setLevel(Level.FINEST);
                System.setProperty("org.apache.logging.log4j.level", "TRACE");
                System.setProperty("log4j2.level", "TRACE");
                break;
            case "DEBUG":
                root.setLevel(Level.FINE);
                System.setProperty("org.apache.logging.log4j.level", "DEBUG");
                System.setProperty("log4j2.level", "DEBUG");
                break;
            case "INFO":
                root.setLevel(Level.INFO);
                System.setProperty("org.apache.logging.log4j.level", "INFO");
                System.setProperty("log4j2.level", "INFO");
                break;
            case "WARN":
                root.setLevel(Level.WARNING);
                System.setProperty("org.apache.logging.log4j.level", "WARN");
                System.setProperty("log4j2.level", "WARN");
                break;
            case "ERROR":
                root.setLevel(Level.SEVERE);
                System.setProperty("org.apache.logging.log4j.level", "ERROR");
                System.setProperty("log4j2.level", "ERROR");
                break;
        }
    }

    //Создаем мини-jar, в котором будут ТОЛЬКО НАШИ классы для authlib
    //Bootstrap обеспечивает одну копию support-классов для загрузчиков, которые к нему делегируют.
    //Полностью подключить туда authlib нельзя, com.mojang.* классы должны оказаться в правильном загрузчике ядра для избежания
    //проблем с подгрузкой классов-зависимостей самой authlib (gson / апач и т.п.)
    private static void injectAuthlibImplToBootClasspath(Instrumentation instrumentation, JarFile agentJar) throws Exception {
        Path tempJar = Files.createTempFile("authlib-bootstrap-", ".jar");
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(tempJar.toFile().toPath()))) {
            Enumeration<JarEntry> entries = agentJar.entries();
            byte[] buffer = new byte[8192];
            while (entries.hasMoreElements()) {
                JarEntry source = entries.nextElement();
                String name = source.getName();

                //Грузим только классы, кроме патченных mojang
                if (!name.endsWith(".class"))
                    continue;
                if (!name.startsWith("team/luxinfine/authlib/") && !name.startsWith("team/luxinfine/rslauncher/"))
                    continue;

                //НИ В КОЕМ СЛУЧАЕ не дублируем сам энтрипоинт, иначе будет краш с зацикливаем агентом
                if (name.startsWith("team/luxinfine/authlib/boot/"))
                    continue;

                output.putNextEntry(new JarEntry(name));
                try (InputStream input = agentJar.getInputStream(source)) {
                    int count;
                    while ((count = input.read(buffer)) != -1)
                        output.write(buffer, 0, count);
                }
                output.closeEntry();
            }
        }

        try (JarFile bootstrapJar = new JarFile(tempJar.toFile())) {
            instrumentation.appendToBootstrapClassLoaderSearch(bootstrapJar);
        }
        tempJar.toFile().deleteOnExit();
    }

}
