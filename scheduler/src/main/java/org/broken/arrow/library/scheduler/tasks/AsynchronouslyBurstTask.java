package org.broken.arrow.library.scheduler.tasks;

import org.broken.arrow.library.logging.Logging;
import org.broken.arrow.library.scheduler.TaskDispatcher;
import org.broken.arrow.library.scheduler.handle.BurstDispatcher;
import org.bukkit.plugin.Plugin;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Coalesces and dispatches {@link Consumer} tasks asynchronously using a debounced,
 * burst-aware batching strategy keyed by {@code T}.
 *
 * <p>
 * Submissions are stored per key {@code T}. If multiple tasks are submitted for the same key
 * before a flush occurs, only the latest {@link Consumer} for that key is retained.
 * </p>
 *
 * <p>
 * Flush timing is controlled by two thresholds measured via {@link TickClock}:
 * </p>
 * <ul>
 *   <li><b>Quiet period:</b> Flushes once no new submissions have arrived for at least {@code quietPeriod} ticks.</li>
 *   <li><b>Maximum delay:</b> Forces a flush once {@code maxDelay} ticks have elapsed since the first
 *   unflushed submission, preventing starvation during continuous bursts.</li>
 * </ul>
 *
 * <p>
 * When a flush condition is met, pending tasks are drained and each value's {@link Consumer#accept(Object)}
 * method is executed on the asynchronous task thread.
 * </p>
 *
 * @param <T> the key type used to coalesce duplicate pending tasks
 * @param <V> the {@link Consumer} task type executed on flush and gives back the key.
 */
public class AsynchronouslyBurstTask<T, V extends Consumer<T>> extends AsynchronouslyTimedTask implements BurstDispatcher<T, V> {
    private final static Logging LOG = new Logging(AsynchronouslyBurstTask.class);
    private final Map<T, V> pending = new ConcurrentHashMap<>();
    private final AtomicLong lastUpdateTick = new AtomicLong(0);
    private final AtomicLong firstUpdateTick = new AtomicLong(-1);

    private volatile long quietPeriod = 2L;
    private volatile long maxDelay = 10L;

    /**
     * Creates a new asynchronous burst task for the given plugin and starts a 1-tick {@link TickClock}.
     *
     * @param plugin the owning plugin used to schedule the asynchronous task and tick clock
     */
    public AsynchronouslyBurstTask(@Nonnull final Plugin plugin) {
        this(plugin, true);
    }

    /**
     * Creates a new asynchronous burst task for the given plugin with optional
     * automatic 1-tick {@link TickClock} startup.
     *
     * @param plugin    the owning plugin used to schedule the asynchronous task and tick clock
     * @param startTick {@code true} to start a 1-tick {@link TickClock} automatically,
     *                  {@code false} when driven externally (for example by
     *                  {@link TaskDispatcher})
     */
    public AsynchronouslyBurstTask(@Nonnull final Plugin plugin, final boolean startTick) {
        super(plugin);
        if (startTick) {
            new TickClock(plugin).start(0L, 1L);
        }
    }

    /**
     * Submits a task for coalesced, deferred execution under the given key.
     *
     * <p>
     * If a pending task already exists for {@code key}, it is replaced by {@code task}.
     * Updates {@link #lastUpdateTick} and initializes {@link #firstUpdateTick} if no batch window is active.
     * </p>
     *
     * @param key  the key identifying the coalesced task slot
     * @param task the task to run when the batch flushes
     */
    @Override
    public void submit(@Nonnull final T key, @Nonnull final V task) {
        final long now = TickClock.getTick();
        pending.put(key, task);
        firstUpdateTick.compareAndSet(-1, now);
        lastUpdateTick.set(now);
    }

    /**
     * Sets the number of quiet ticks without new submissions required before flushing.
     *
     * @param quietPeriod the quiet threshold in ticks
     */
    public void setQuietPeriod(long quietPeriod) {
        this.quietPeriod = quietPeriod;
    }

    /**
     * Sets the maximum number of ticks allowed after the first pending submission before forcing a flush.
     *
     * @param maxDelay the maximum batch delay in ticks
     */
    public void setMaxDelay(long maxDelay) {
        this.maxDelay = maxDelay;
    }

    /**
     * Evaluates quiet-period and maximum-delay conditions and flushes pending tasks when met.
     *
     * <p>
     * Snapshots and clears pending entries before running each task's {@link Runnable#run()} method.
     * </p>
     */
    @Override
    public void run() {
        if (pending.isEmpty()) return;
        final long now = TickClock.getTick();
        final boolean quiet = (now - lastUpdateTick.get()) >= quietPeriod;

        long firstTick = firstUpdateTick.get();
        final boolean forced = firstTick != -1 && (now - firstTick) >= maxDelay;

        if (!quiet && !forced) {
            return;
        }

        final Map<T, V> current = new HashMap<>(pending);
        pending.clear();
        firstUpdateTick.set(-1);

        for (Map.Entry<T, V> entry : current.entrySet()) {
            final T entryKey = entry.getKey();
            try {
                entry.getValue().accept(entryKey);
            } catch (final Throwable throwable) {
                LOG.log(throwable, () -> "Failed to execute burst task for key: " + entryKey);
            }
        }
    }

}
