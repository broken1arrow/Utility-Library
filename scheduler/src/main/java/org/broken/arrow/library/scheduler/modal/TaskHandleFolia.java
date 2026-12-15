package org.broken.arrow.library.scheduler.modal;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;

import javax.annotation.Nonnull;

/**
 * {@link TaskHandle} implementation backed by Folia's {@link ScheduledTask}.
 */
public class TaskHandleFolia implements TaskHandle {
    private final ScheduledTask task;

    /**
     * Creates a new task handle wrapping the given Folia {@link ScheduledTask}.
     *
     * @param task the Folia scheduled task to wrap
     */
    public TaskHandleFolia(@Nonnull final ScheduledTask task) {
        this.task = task;
    }

    /**
     * Cancels the underlying Folia {@link ScheduledTask}.
     */
    @Override
    public void cancel() {
        task.cancel();
    }

    /**
     * Checks whether the underlying Folia {@link ScheduledTask} is canceled.
     *
     * @return {@code true} if the task is canceled, {@code false} otherwise
     */
    @Override
    public boolean isCancelled() {
        return task.isCancelled();
    }

    /**
     * Wraps a Folia {@link ScheduledTask} in a {@link TaskHandle}.
     *
     * @param task the Folia scheduled task to wrap
     * @return a {@link TaskHandle} delegating to the given task
     */
    @Nonnull
    public static TaskHandle of(@Nonnull final ScheduledTask task) {
        return new TaskHandleFolia(task);
    }
}