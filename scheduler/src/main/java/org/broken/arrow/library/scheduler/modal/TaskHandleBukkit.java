package org.broken.arrow.library.scheduler.modal;

import org.bukkit.scheduler.BukkitTask;

import javax.annotation.Nonnull;

/**
 * {@link TaskHandle} implementation backed by Bukkit's {@link BukkitTask}.
 */
public class TaskHandleBukkit implements TaskHandle {
    private final BukkitTask task;

    /**
     * Creates a new task handle wrapping the given Bukkit {@link BukkitTask}.
     *
     * @param task the Bukkit task to wrap
     */
    public TaskHandleBukkit(@Nonnull final BukkitTask task) {
        this.task = task;
    }

    /**
     * Cancels the underlying Bukkit {@link BukkitTask}.
     */
    @Override
    public void cancel() {
        task.cancel();
    }

    /**
     * Checks whether the underlying Bukkit {@link BukkitTask} has been cancelled.
     *
     * @return {@code true} if the task is cancelled, {@code false} otherwise
     */
    @Override
    public boolean isCancelled() {
        return task.isCancelled();
    }

    /**
     * Wraps a Bukkit {@link BukkitTask} in a {@link TaskHandle}.
     *
     * @param task the Bukkit task to wrap
     * @return a {@link TaskHandle} delegating to the given task
     */
    @Nonnull
    public static TaskHandle of(@Nonnull final BukkitTask task) {
        return new TaskHandleBukkit(task);
    }
}