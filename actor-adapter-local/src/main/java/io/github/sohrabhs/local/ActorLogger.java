package io.github.sohrabhs.local;

/** Per-system diagnostic sink. Implementations should return promptly and be thread safe. */
@FunctionalInterface
public interface ActorLogger {
    enum Level { DEBUG, WARN, ERROR }

    ActorLogger CONSOLE = (level, path, message) ->
            (level == Level.DEBUG ? System.out : System.err).println("[" + path + "] " + message);

    void log(Level level, String path, String message);

    static void emit(ActorLogger logger, Level level, String path, String message) {
        try {
            logger.log(level, path, message);
        } catch (RuntimeException ignored) {
            // A sink failure must never change admission, supervision or delivery.
        }
    }
}
