package com.mojang.authlib;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

//NativeAPI в boot класслоудере, а com.mojang.authlib в том же класслоудере, что и моды
//Модовые класслоудеры иногда НЕ наследуют boot, из-за чего вылетает ошибка не найденного класса
//Потому делаем прослойку через MH биндинги
final class AndroidApiFacade implements IAndroidAPI {
    private static final String BOOTSTRAP = "team.luxinfine.rslauncher.client.";
    private static final MethodHandles.Lookup PUBLIC = MethodHandles.publicLookup();
    private static final Phase[] PHASES = Phase.values();
    private static final Status[] STATUSES = Status.values();
    static final IAndroidAPI INSTANCE = create();

    private final MethodHandle touchSubscribe, sensorSubscribe, sensorAvailable;
    private final Class<?> bootSensorType, bootKeyboardType;
    private final MethodHandle microphone, showKeyboard, hideKeyboard, notification, openLink, openFolder, vibrate;
    private final MethodHandle debugEnabled, showDebug, pollEvents;
    private final MethodHandle touchPhase, touchPointer, touchX, touchY, touchWidth, touchHeight, touchTime, touchConsumed, touchConsume;
    private final MethodHandle sensorTime, sensorValues;
    private final Consumer<Object> consumeCallback = this::consume;

    private static IAndroidAPI create() {
        Class<?> nativeApi;
        try {
            nativeApi = Class.forName(BOOTSTRAP + "NativeAPI", false, null);
        } catch (ClassNotFoundException unavailable) {
            return null;
        }
        try {
            Class<?> contract = Class.forName(BOOTSTRAP + "IAndroidAPI", false, null);
            MethodHandle getter = PUBLIC.findStatic(nativeApi, "getAndroidAPI", MethodType.methodType(contract))
                    .asType(MethodType.methodType(Object.class));
            Object delegate = (Object) getter.invokeExact();
            return delegate == null ? null : new AndroidApiFacade(contract, delegate);
        } catch (Throwable ex) {
            throw propagate(ex);
        }
    }

    private AndroidApiFacade(Class<?> contract, Object delegate) throws ReflectiveOperationException {
        Class<?> touch = nested("TouchEvent");
        Class<?> sensor = nested("SensorEvent");
        bootSensorType = nested("SensorType");
        bootKeyboardType = nested("KeyboardType");

        touchSubscribe = bind(contract, delegate, "addTouchListener", Runnable.class, String.class, Consumer.class);
        sensorSubscribe = bind(contract, delegate, "addSensorListener", Runnable.class, String.class, Consumer.class);
        sensorAvailable = bindEnum(contract, delegate, "isSensorAvailable", boolean.class, bootSensorType);
        microphone = bind(contract, delegate, "requestMicrophone", CompletableFuture.class);
        showKeyboard = bindEnum(contract, delegate, "showKeyboard", CompletableFuture.class, bootKeyboardType);
        hideKeyboard = bind(contract, delegate, "hideKeyboard", CompletableFuture.class);
        notification = bind(contract, delegate, "postNotification", CompletableFuture.class, String.class, String.class);
        openLink = bind(contract, delegate, "openLink", CompletableFuture.class, String.class);
        openFolder = bind(contract, delegate, "openGameFolder", CompletableFuture.class, String.class);
        vibrate = bind(contract, delegate, "vibrate", CompletableFuture.class, int.class);
        debugEnabled = bind(contract, delegate, "isDebugConsoleEnabled", boolean.class);
        showDebug = bind(contract, delegate, "showDebugConsole", void.class);
        pollEvents = bind(contract, delegate, "pollEvents", void.class);

        touchPhase = field(touch, "phase", Object.class);
        touchPointer = field(touch, "pointerId", int.class);
        touchX = field(touch, "x", float.class);
        touchY = field(touch, "y", float.class);
        touchWidth = field(touch, "width", int.class);
        touchHeight = field(touch, "height", int.class);
        touchTime = field(touch, "timeMillis", long.class);
        touchConsumed = PUBLIC.findVirtual(touch, "isConsumed", MethodType.methodType(boolean.class))
                .asType(MethodType.methodType(boolean.class, Object.class));
        touchConsume = PUBLIC.findVirtual(touch, "consume", MethodType.methodType(void.class))
                .asType(MethodType.methodType(void.class, Object.class));
        sensorTime = field(sensor, "timestampNanos", long.class);
        sensorValues = PUBLIC.findVirtual(sensor, "values", MethodType.methodType(float[].class))
                .asType(MethodType.methodType(float[].class, Object.class));
    }

    private static Class<?> nested(String name) throws ClassNotFoundException {
        return Class.forName(BOOTSTRAP + "IAndroidAPI$" + name, false, null);
    }

    private static MethodHandle field(Class<?> owner, String name, Class<?> type) throws ReflectiveOperationException {
        return PUBLIC.unreflectGetter(owner.getField(name)).asType(MethodType.methodType(type, Object.class));
    }

    private static MethodHandle bind(Class<?> owner, Object receiver, String name, Class<?> result, Class<?>... args)
            throws ReflectiveOperationException {
        return PUBLIC.findVirtual(owner, name, MethodType.methodType(result, args)).bindTo(receiver);
    }

    private static MethodHandle bindEnum(Class<?> owner, Object receiver, String name, Class<?> result, Class<?> arg)
            throws ReflectiveOperationException {
        return bind(owner, receiver, name, result, arg).asType(MethodType.methodType(result, Object.class));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object enumValue(Class<?> type, Enum<?> value) {
        return Enum.valueOf((Class) type, Objects.requireNonNull(value, "value").name());
    }

    private TouchEvent touchEvent(Object event) {
        try {
            Enum<?> phase = (Enum<?>) (Object) touchPhase.invokeExact(event);
            return new TouchEvent(PHASES[phase.ordinal()], (int) touchPointer.invokeExact(event),
                    (float) touchX.invokeExact(event), (float) touchY.invokeExact(event),
                    (int) touchWidth.invokeExact(event), (int) touchHeight.invokeExact(event),
                    (long) touchTime.invokeExact(event), (boolean) touchConsumed.invokeExact(event), event, consumeCallback);
        } catch (Throwable ex) {
            throw propagate(ex);
        }
    }

    private void consume(Object event) {
        try {
            touchConsume.invokeExact(event);
        } catch (Throwable ex) {
            throw propagate(ex);
        }
    }

    private SensorEvent sensorEvent(SensorType type, Object event) {
        try {
            return new SensorEvent(type, (long) sensorTime.invokeExact(event), (float[]) sensorValues.invokeExact(event));
        } catch (Throwable ex) {
            throw propagate(ex);
        }
    }

    @Override
    public Subscription addTouchListener(EventPriority priority, TouchListener listener) {
        Objects.requireNonNull(listener, "listener");
        return subscribe(touchSubscribe, priority,
                event -> listener.onTouch(touchEvent(event)));
    }

    @Override
    public boolean isSensorAvailable(SensorType sensor) {
        Objects.requireNonNull(sensor, "sensor");
        try {
            return (boolean) sensorAvailable.invokeExact(enumValue(bootSensorType, sensor));
        } catch (Throwable ex) {
            throw propagate(ex);
        }
    }

    @Override
    public Subscription addSensorListener(SensorType sensor, SensorListener listener) {
        Objects.requireNonNull(listener, "listener");
        return subscribe(sensorSubscribe, sensor,
                event -> listener.onSensor(sensorEvent(sensor, event)));
    }

    private static Subscription subscribe(MethodHandle target, Enum<?> value, Consumer<Object> listener) {
        Objects.requireNonNull(value, "value");
        try {
            Runnable unsubscribe = (Runnable) target.invokeExact(value.name(), listener);
            return unsubscribe::run;
        } catch (Throwable ex) {
            throw propagate(ex);
        }
    }

    @Override
    public CompletableFuture<Status> requestMicrophone() {
        return request(microphone);
    }

    @Override
    public CompletableFuture<Status> showKeyboard(KeyboardType type) {
        Objects.requireNonNull(type, "type");
        try {
            return adapt((CompletableFuture<?>) showKeyboard.invokeExact(enumValue(bootKeyboardType, type)));
        } catch (Throwable ex) {
            throw propagate(ex);
        }
    }

    @Override
    public CompletableFuture<Status> hideKeyboard() {
        return request(hideKeyboard);
    }

    @Override
    public CompletableFuture<Status> postNotification(String title, String body) {
        try {
            return adapt((CompletableFuture<?>) notification.invokeExact(title, body));
        } catch (Throwable ex) {
            throw propagate(ex);
        }
    }

    @Override
    public CompletableFuture<Status> openLink(String url) {
        return request(openLink, url);
    }

    @Override
    public CompletableFuture<Status> openGameFolder(String relativePath) {
        return request(openFolder, relativePath);
    }

    @Override
    public CompletableFuture<Status> vibrate(int durationMillis) {
        try {
            return adapt((CompletableFuture<?>) vibrate.invokeExact(durationMillis));
        } catch (Throwable ex) {
            throw propagate(ex);
        }
    }

    @Override
    public boolean isDebugConsoleEnabled() {
        try {
            return (boolean) debugEnabled.invokeExact();
        } catch (Throwable ex) {
            throw propagate(ex);
        }
    }

    @Override
    public void showDebugConsole() {
        run(showDebug);
    }

    @Override
    public void dispatchPendingEvents() {
        run(pollEvents);
    }

    private static CompletableFuture<Status> request(MethodHandle target) {
        try {
            return adapt((CompletableFuture<?>) target.invokeExact());
        } catch (Throwable ex) {
            throw propagate(ex);
        }
    }

    private static CompletableFuture<Status> request(MethodHandle target, String value) {
        try {
            return adapt((CompletableFuture<?>) target.invokeExact(value));
        } catch (Throwable ex) {
            throw propagate(ex);
        }
    }

    private static CompletableFuture<Status> adapt(CompletableFuture<?> request) {
        return request.thenApply(value -> STATUSES[((Enum<?>) value).ordinal()]);
    }

    private static void run(MethodHandle target) {
        try {
            target.invokeExact();
        } catch (Throwable ex) {
            throw propagate(ex);
        }
    }

    private static RuntimeException propagate(Throwable ex) {
        if (ex instanceof RuntimeException) return (RuntimeException) ex;
        if (ex instanceof Error) throw (Error) ex;
        return new IllegalStateException("Launcher Android API bridge", ex);
    }
}
