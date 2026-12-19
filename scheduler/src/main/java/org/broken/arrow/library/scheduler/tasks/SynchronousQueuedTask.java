package org.broken.arrow.library.scheduler.tasks;

import org.broken.arrow.library.logging.Logging;
import org.broken.arrow.library.scheduler.TaskDispatcher;
import org.broken.arrow.library.scheduler.handle.SyncQueueHandle;
import org.bukkit.plugin.Plugin;

import javax.annotation.Nonnull;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * A synchronous repeating task that drains queued {@link Runnable} tasks on demand
 * and automatically stops after an idle period to avoid scheduler overhead.
 *
 * <p>
 * Tasks added via {@link #addTask(Runnable)} are enqueued thread-safely and executed
 * in FIFO order during {@link #run()}. If no underlying repeating task is active,
 * scheduling is started automatically and stops after {@value #IDLE_TICKS_BEFORE_STOP}
 * consecutive idle ticks with an empty queue.
 * </p>
 */
public class SynchronousQueuedTask extends SynchronousTimedTask implements SyncQueueHandle {
    private static final long IDLE_TICKS_BEFORE_STOP = 200L;
    private static final Logging LOG = new Logging(SynchronousQueuedTask.class);
    private final Object stateLock = new Object();
    private final Queue<Runnable> queue = new ConcurrentLinkedQueue<>();
    private final boolean autoSchedule;
    private long idleTicks = 0L;
    private boolean restartPending = false;

    /**
     * Creates a self-managed synchronous queued task that starts and stops its own timer.
     *
     * @param plugin the owning plugin
     */
    public SynchronousQueuedTask(@Nonnull final Plugin plugin) {
        this(plugin, true);
    }

    /**
     * Creates a synchronous queued task with configurable self-scheduling.
     *
     * @param plugin       the owning plugin
     * @param autoSchedule {@code true} to start/stop the underlying timer automatically,
     *                     {@code false} when driven externally (for example by {@link TaskDispatcher})
     */
    public SynchronousQueuedTask(@Nonnull final Plugin plugin, final boolean autoSchedule) {
        super(plugin);
        this.autoSchedule = autoSchedule;
    }

    /**
     * Enqueues a task to run on a subsequent synchronous tick and starts the
     * underlying repeating task if it is not already running or pending restart.
     *
     * @param runnable the task to queue for execution
     */
    @Override
    public void addTask(@Nonnull final Runnable runnable) {
        synchronized (this.stateLock) {
            this.queue.add(runnable);
            this.idleTicks = 0L;

            if (!isRunning() && !this.restartPending && this.autoSchedule) {
                this.restartPending = true;
                this.start(1L, Math.max(1L, this.period));
            }
        }
    }

    /**
     * Cancels the underlying synchronous task once the queue is empty and resets
     * idle and restart tracking state.
     *
     * <p>
     * If queued tasks are still waiting to be processed, cancellation is skipped so
     * pending work is not abandoned.
     * </p>
     */
    @Override
    public void cancel() {
        synchronized (this.stateLock) {
            if (!this.queue.isEmpty()) {
                return;
            }
            this.restartPending = false;
            this.idleTicks = 0L;
            super.cancel();
        }
    }

    /**
     * Drains and executes all currently queued tasks, catching and logging any
     * {@link Throwable} thrown by an individual task so remaining tasks still run.
     *
     * <p>
     * After draining, updates idle state and stops the repeating task once the queue
     * remains empty for {@value #IDLE_TICKS_BEFORE_STOP} ticks.
     * </p>
     */
    @Override
    public final void run() {
        Runnable task;
        while ((task = this.queue.poll()) != null) {
            try {
                task.run();
            } catch (Throwable throwable) {
                LOG.log(throwable, () -> "Could not run this task as it failed, is now discarded from the list.");
            }
        }

        synchronized (this.stateLock) {
            this.restartPending = false;

            if (!this.queue.isEmpty()) {
                this.idleTicks = 0L;
                return;
            }

            if (!this.autoSchedule) {
                this.idleTicks = 0L;
                return;
            }

            this.idleTicks++;
            if (this.idleTicks >= IDLE_TICKS_BEFORE_STOP) {
                this.idleTicks = 0L;
                super.cancel();
            }
        }
    }
}
