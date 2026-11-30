package team.luxinfine.authlib;

import team.luxinfine.mcsplitter.api.Environment;
import team.luxinfine.mcsplitter.api.TargetSide;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;

//Некоторые загрузчики классов не позволяют делегироваться на BootClassLoader, из-за чего невозможно
//достучаться до NativeAPI. Такая проблема всплыла с Foundation в CleanRoom 1.12.2
//Потому захватываем ссылки на методы именно из класса, загруженного в BootClassLoader
@Environment(TargetSide.CLIENT)
final class ClientNativeAPI {
    private static final String CLASS_NAME = "team.luxinfine.rslauncher.client.NativeAPI";
    private static final MethodHandle JOIN_MC_SERVER;
    private static final MethodHandle LOOKUP_PROFILES;

    static {
        try {
            // null выбирает bootstrap напрямую, даже если загрузчик игры не делегирует поиск.
            Class<?> nativeApi = Class.forName(CLASS_NAME, false, null);
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            JOIN_MC_SERVER = lookup.findStatic(nativeApi, "joinMCServer",
                    MethodType.methodType(void.class, String.class));
            LOOKUP_PROFILES = lookup.findStatic(nativeApi, "lookupProfiles",
                    MethodType.methodType(Map.class, List.class, boolean.class));
        } catch (ReflectiveOperationException e) {
            throw new LinkageError("Cannot resolve launcher JNI methods in bootstrap class " + CLASS_NAME, e);
        }
    }

    static void joinMCServer(String serverID) throws Exception {
        try {
            JOIN_MC_SERVER.invokeExact(serverID);
        } catch (Exception | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, Map<String, Object>> lookupProfiles(List<String> users, boolean byUuid) throws TimeoutException {
        try {
            return (Map<String, Map<String, Object>>) LOOKUP_PROFILES.invokeExact(users, byUuid);
        } catch (TimeoutException | RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }
}
