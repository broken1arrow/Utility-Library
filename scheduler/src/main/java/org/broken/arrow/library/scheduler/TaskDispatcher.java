package org.broken.arrow.library.scheduler;

import org.broken.arrow.library.scheduler.handle.BurstDispatcher;
import org.broken.arrow.library.scheduler.handle.SyncQueueHandle;
import org.broken.arrow.library.scheduler.tasks.AsynchronouslyBurstTask;
import org.broken.arrow.library.scheduler.tasks.AsynchronouslyTimedTask;
import org.broken.arrow.library.scheduler.tasks.SynchronousQueuedTask;
import org.broken.arrow.library.scheduler.tasks.SynchronousTimedTask;
import org.broken.arrow.library.scheduler.tasks.TickClock;
import org.bukkit.plugin.Plugin;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Lightweight task coordinator that maintains at most two repeating scheduled tasks
 * (one synchronous and one asynchronous) and dispatches a single configured
 * {@link Runnable} per mode.
 *
 * <p>
 * Rather than maintaining a list of tasks, each mode holds a single active
 * {@link Runnable} that callers can replace at any time (including fanning out to
 * multiple methods inside their own lambda). Asynchronous mode also supports a
 * coalesced burst option via {@link AsynchronouslyBurstTask}.
 * </p>
 * <p>
 * Tick tracking via {@link TickClock} is intentionally monotonic and is not reset or
 * canceled during {@link #shutdown()}.
 * </p>
 */
public class TaskDispatcher {
    private final Plugin plugin;
    private final long syncPeriod;
    private final long asyncPeriod;

    private final AtomicReference<Runnable> syncAction = new AtomicReference<>();
    private final AtomicReference<Runnable> asyncAction = new AtomicReference<>();
    private final AtomicReference<Runnable> syncQueuedAction = new AtomicReference<>();
    private final AtomicReference<AsynchronouslyBurstTask<Object, Consumer<Object>>> burstTaskRef = new AtomicReference<>();

    private final SynchronousTimedTask syncTask;
    private final AsynchronouslyTimedTask asyncTask;

    /**
     * Creates a {@link TaskDispatcher} with a default 1-tick period for both sync and async runners.
     *
     * @param plugin the owning plugin
     */
    public TaskDispatcher(@Nonnull final Plugin plugin) {
        this(plugin, 1L, 1L);
    }

    /**
     * Creates a {@link TaskDispatcher} with explicit tick periods for the sync and async runners.
     *
     * @param plugin      the owning plugin
     * @param syncPeriod  period in ticks for the synchronous runner
     * @param asyncPeriod period in ticks for the asynchronous runner
     */
    public TaskDispatcher(@Nonnull final Plugin plugin, final long syncPeriod, final long asyncPeriod) {
        this.plugin = Objects.requireNonNull(plugin, "plugin cannot be null");
        final long effectiveSyncPeriod = Math.max(1L, syncPeriod);
        this.syncPeriod = 1L;
        this.asyncPeriod = Math.max(1L, asyncPeriod);
        final TickClock tickClock = new TickClock(plugin);

        this.syncTask = new SynchronousTimedTask(this.plugin) {
            @Override
            public void run() {
                tickClock.run();
                if (TickClock.getTick() % effectiveSyncPeriod != 0) return;

                final Runnable action = syncAction.get();
                if (action != null) {
                    action.run();
                }
                final Runnable actionQueued = syncQueuedAction.get();
                if (actionQueued != null) {
                    actionQueued.run();
                }
            }
        };

        this.asyncTask = new AsynchronouslyTimedTask(this.plugin) {
            @Override
            public void run() {
                final Runnable action = asyncAction.get();
                if (action != null) {
                    action.run();
                }
                final Runnable burstTask = burstTaskRef.get();
                if (burstTask != null) {
                    burstTask.run();
                }
            }
        };
    }

    /**
     * Sets the single synchronous {@link Runnable} and ensures the synchronous runner is started.
     *
     * @param action the synchronous task to run, or {@code null} to clear it
     */
    public void setSync(@Nullable final Runnable action) {
        this.syncAction.set(action);
        if (action != null && !this.syncTask.isRunning()) {
            this.syncTask.start(1L, this.syncPeriod);
        }
    }

    /**
     * Sets the single asynchronous {@link Runnable} directly and ensures the asynchronous
     * runner is started. Does not clear any active burst dispatcher.
     *
     * @param action the asynchronous task to run, or {@code null} to clear it
     */
    public void setAsync(@Nullable final Runnable action) {
        this.asyncAction.set(action);
        if (action != null && !this.asyncTask.isRunning()) {
            this.asyncTask.start(1L, this.asyncPeriod);
        }
    }

    /**
     * Creates a {@link BurstDispatcher} for the asynchronous runner using the default
     * quiet period ({@code 2} ticks) and maximum delay ({@code 10} ticks), passes it to
     * {@code onFlush}, and ensures the asynchronous runner is started.
     *
     * @param onFlush callback receiving the newly created burst task handle
     */
    public void useAsyncBurst(@Nonnull final Consumer<BurstDispatcher<Object, Consumer<Object>>> onFlush) {
        this.useAsyncBurst(2L, 10L, onFlush);
    }

    /**
     * Creates and configures a {@link BurstDispatcher} for the asynchronous runner,
     * passes it to {@code onFlush} for caller registration/use, and ensures the runner is started.
     *
     * @param quietPeriod quiet ticks without new submissions before flushing
     * @param maxDelay    maximum ticks from first pending submission before forcing a flush
     * @param onFlush     callback receiving the newly configured burst task handle
     */
    public void useAsyncBurst(final long quietPeriod, final long maxDelay, @Nonnull final Consumer<BurstDispatcher<Object, Consumer<Object>>> onFlush) {
        Objects.requireNonNull(onFlush, "onFlush cannot be null");
        final AsynchronouslyBurstTask<Object, Consumer<Object>> burstTask = new AsynchronouslyBurstTask<>(this.plugin, false);
        burstTask.setQuietPeriod(quietPeriod);
        burstTask.setMaxDelay(maxDelay);
        onFlush.accept(burstTask);

        this.burstTaskRef.set(burstTask);
        if (!this.asyncTask.isRunning()) {
            this.asyncTask.start(1L, this.asyncPeriod);
        }
    }

    /**
     * Creates a {@link SynchronousQueuedTask} driven externally by the synchronous runner,
     * passes its {@link SyncQueueHandle} to {@code action}, and ensures the runner is started.
     *
     * @param action callback receiving the synchronous queue handle
     */
    public void setSyncQueuedTask(@Nonnull final Consumer<SyncQueueHandle> action) {
        final SynchronousQueuedTask timedTask = new SynchronousQueuedTask(this.plugin, false);
        action.accept(timedTask);
        this.syncQueuedAction.set(timedTask);
        if (!this.syncTask.isRunning()) {
            this.syncTask.start(1L, this.syncPeriod);
        }
    }

    /**
     * Stops both the synchronous and asynchronous scheduled tasks and clears active actions.
     *
     * <p>
     * Any inline {@link TickClock} driven by {@code syncTask} is left untouched because it
     * has no separate scheduled task to cancel and remains monotonic across reloads.
     * </p>
     */
    public void shutdown() {
        this.syncAction.set(null);
        this.asyncAction.set(null);
        this.burstTaskRef.set(null);
        this.syncQueuedAction.set(null);
        this.syncTask.cancel();
        this.asyncTask.cancel();
    }

}
