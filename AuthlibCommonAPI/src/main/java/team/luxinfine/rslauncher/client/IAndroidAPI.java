package team.luxinfine.rslauncher.client;

import java.util.concurrent.CompletableFuture;

/**
 * Android API для клиентских модов. Объекты Android SDK не передаются в JVM игры.
 * Лаунчер определяет этот интерфейс и его типы в bootstrap-загрузчике.
 */
public interface IAndroidAPI {
    enum Status {
        GRANTED, DENIED, UNAVAILABLE, POSTED, FAILED, OPENED, VIBRATED
    }

    enum Phase {
        DOWN, MOVE, UP, CANCEL
    }

    enum EventPriority {
        EARLIEST, EARLY, NORMAL, LATE, LATEST
    }

    enum SensorType {
        ACCELEROMETER(1),
        GYROSCOPE(4),
        GRAVITY(9),
        LINEAR_ACCELERATION(10),
        ROTATION_VECTOR(11),
        GAME_ROTATION_VECTOR(15);

        final int nativeId;

        SensorType(int nativeId) {
            this.nativeId = nativeId;
        }
    }

    interface Subscription extends AutoCloseable {
        @Override
        void close();
    }

    @FunctionalInterface
    interface TouchListener {
        void onTouch(TouchEvent event);
    }

    @FunctionalInterface
    interface SensorListener {
        void onSensor(SensorEvent event);
    }

    final class TouchEvent {
        public final Phase phase;
        public final int pointerId;
        /** Координаты в пикселях относительно верхнего левого угла игровой поверхности. */
        public final float x, y;
        public final int width, height;
        /** Время по монотонным часам Android, не календарное время. */
        public final long timeMillis;
        private boolean consumed;

        TouchEvent(Phase phase, int pointerId, float x, float y, int width, int height, long timeMillis) {
            this.phase = phase;
            this.pointerId = pointerId;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.timeMillis = timeMillis;
        }

        /**
         * Забирает это касание до UP или CANCEL. Срабатывает только на DOWN, до эмуляции мыши.
         * Остальные события жеста получает тот же слушатель, если он ещё подписан.
         */
        public void consume() {
            if (phase == Phase.DOWN) consumed = true;
        }

        public boolean isConsumed() {
            return consumed;
        }

        void markConsumed() {
            consumed = true;
        }
    }

    final class SensorEvent {
        public final SensorType type;
        public final long timestampNanos;
        private final float[] values;

        SensorEvent(SensorType type, long timestampNanos, float[] values) {
            this.type = type;
            this.timestampNanos = timestampNanos;
            this.values = values;
        }

        public int valueCount() {
            return values.length;
        }

        public float value(int index) {
            return values[index];
        }

        public float[] values() {
            return values.clone();
        }
    }

    /**
     * Подписывает на тачи с заданным приоритетом. При равном приоритете
     * слушатели вызываются в порядке подписки.
     */
    Subscription addTouchListener(EventPriority priority, TouchListener listener);

    /** Подписывает на тачи с приоритетом NORMAL. */
    default Subscription addTouchListener(TouchListener listener) {
        return addTouchListener(EventPriority.NORMAL, listener);
    }

    /** Проверяет, есть ли датчик этого типа на устройстве. */
    boolean isSensorAvailable(SensorType sensor);

    /**
     * Подписывает на показания датчика. События приходят, пока игра на переднем плане.
     *
     * @throws UnsupportedOperationException если датчик недоступен на устройстве
     */
    Subscription addSensorListener(SensorType sensor, SensorListener listener);

    /** Запрашивает через системный диалог разрешение на запись звука.
     *  До этого запроса попытки записи будут выдавать ошибку
     */
    CompletableFuture<Status> requestMicrophone();

    /** Публикует локальное уведомление. */
    CompletableFuture<Status> postNotification(String title, String body);

    /** Открывает HTTP(S)-ссылку через Android. Вызывать по действию игрока. */
    CompletableFuture<Status> openLink(String url);

    /**
     * Открывает существующую папку внутри текущего профиля, например resourcepacks.
     * Путь относительный, разделитель — /, выход из профиля запрещён.
     */
    CompletableFuture<Status> openGameFolder(String relativePath);

    /**
     * Запускает одну короткую вибрацию на устройстве, если оно её поддерживает.
     *
     * @throws IllegalArgumentException если длительность вне диапазона 1–1000 мс
     */
    CompletableFuture<Status> vibrate(int durationMillis);
}
