package tableturn;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Runs periodic persistence flushes on a daemon background thread.
 */
final class AutoSaveService implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(AutoSaveService.class.getName());
    private static final long INITIAL_DELAY_SECONDS = 30;
    private static final long INTERVAL_SECONDS = 30;

    private final Runnable saveOperation;
    private final long initialDelaySeconds;
    private final long intervalSeconds;
    private ScheduledExecutorService executor;

    /**
     * Creates an autosave service.
     *
     * @param saveOperation synchronized persistence operation
     */
    AutoSaveService(Runnable saveOperation) {
        this(saveOperation, INITIAL_DELAY_SECONDS, INTERVAL_SECONDS);
    }

    AutoSaveService(Runnable saveOperation, long initialDelaySeconds, long intervalSeconds) {
        this.saveOperation = saveOperation;
        this.initialDelaySeconds = initialDelaySeconds;
        this.intervalSeconds = intervalSeconds;
    }

    /**
     * Starts periodic autosave once.
     */
    synchronized void start() {
        if (executor != null && !executor.isShutdown()) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "tableturn-autosave");
            thread.setDaemon(true);
            return thread;
        });
        executor.scheduleWithFixedDelay(this::flush, initialDelaySeconds,
                intervalSeconds, TimeUnit.SECONDS);
    }

    /**
     * Stops periodic autosave and waits briefly for an in-flight flush.
     */
    @Override
    public synchronized void close() {
        if (executor == null) {
            return;
        }
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
        executor = null;
    }

    private void flush() {
        try {
            saveOperation.run();
        } catch (RuntimeException exception) {
            LOGGER.log(Level.SEVERE, "Background autosave failed", exception);
        }
    }
}
