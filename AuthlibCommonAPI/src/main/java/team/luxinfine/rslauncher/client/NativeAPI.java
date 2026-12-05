package team.luxinfine.rslauncher.client;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;

/**
 * Имплементация API лаунчера для клиентской части через JNI обращение к реализации лаунчера<HR>
 * Лаунчер определяет этот класс в bootstrap-загрузчике и регистрирует его нативные методы.
 * Authlib явно обращается к этому экземпляру класса через bootstrap, независимо от загрузчика игры.
 * В сигнатурах методов используйте только типы, доступные bootstrap-загрузчику.
 * @see team.luxinfine.authlib.CommonAPI
 */
public final class NativeAPI {
    private static IAndroidAPI androidAPI;
    private static volatile boolean androidAPIInitialized;

    private static native IAndroidAPI createAndroidAPI();

    //Получает доступ к Android расширениям. На десктопе метод возвращает NULL
    public static IAndroidAPI getAndroidAPI() {
        if (!androidAPIInitialized) {
            synchronized (NativeAPI.class) {
                if (!androidAPIInitialized) {
                    androidAPI = createAndroidAPI();
                    androidAPIInitialized = true;
                }
            }
        }
        return androidAPI;
    }

    //Блокирующий запрос начала подключения к майнкрафт серверу
    //serverID - сгенерированный ID входа игровым клиентом
    public static native void joinMCServer(@Nonnull String serverID) throws TimeoutException, RuntimeException;

    //Блокирующий запрос игровых профилей
    //users - список ников/uuid игроков для поиска
    //by_uuid - если true - в списке должны быть UUID (в виде строк с тире), иначе должны быть ники
    //Возвращает Map, где ключи - значения из users списка, а значения - Map параметров гейм профиля игрока
    //-----------
    //Структура профиля в виде Map:
    //id - UUID игрока строкой с тире
    //name - никнейм игрока
    //properties - список Property геймпрофиля (List<Map<String,String>>)
    //---------
    //Структура Property в виде Map:
    //name - имя проперти
    //value - значение проперти
    @Nonnull
    public static native Map<String, Map<String, Object>> lookupProfiles(@Nonnull List<String> users, boolean by_uuid) throws TimeoutException, RuntimeException;
}
