package org.broken.arrow.library.scheduler.modal;

import org.broken.arrow.library.scheduler.utility.TasksAdapter;
import org.bukkit.plugin.Plugin;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * Shared base for repeating tasks scheduled through {@link TasksAdapter}.
 */
public abstract class TimedTask implements Runnable {
    private final Plugin plugin;
    private TaskHandle taskHandle;
    protected long period = 1L;

    protected TimedTask(@Nonnull final Plugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin cannot be null");
    }

    /**
     * Schedules the underlying repeating task for the selected execution mode.
     *
     * @param plugin the owning plugin instance
     * @param delay  the ticks to wait before the first run
     * @param period the ticks to wait between runs
     * @return a {@link TaskHandle} representing the scheduled task
     */
    @Nonnull
    protected abstract TaskHandle scheduleTask(@Nonnull Plugin plugin, long delay, long period);

    /**
     * Starts the repeating task after a one-second (20-tick) initial delay.
     *
     * @param period the ticks to wait between runs
     */
    public void start(final long period) {
        this.start(20L, period);
    }

    /**
     * Starts the repeating task with the given delay and period in ticks.
     *
     * @param delay  the ticks to wait before the first run
     * @param period the ticks to wait between runs
     */
    public synchronized void start(final long delay, final long period) {
        if (isRunning()) {
            return;
        }
        this.period = Math.max(1L, period);
        this.taskHandle = scheduleTask(this.plugin, delay, this.period);
    }

    /**
     * Cancels the active task, allowing a later {@link #start(long, long)} call.
     */
    public synchronized void cancel() {
        if (this.taskHandle == null) {
            return;
        }
        this.taskHandle.cancel();
        this.taskHandle = null;
    }

    /**
     * Checks whether the task currently has an active, non-cancelled handle.
     *
     * @return {@code true} if the task is running, {@code false} otherwise
     */
    public boolean isRunning() {
        return this.taskHandle != null && !this.taskHandle.isCancelled();
    }
}