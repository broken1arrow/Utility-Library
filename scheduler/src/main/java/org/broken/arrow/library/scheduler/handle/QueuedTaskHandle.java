package org.broken.arrow.library.scheduler.handle;

import javax.annotation.Nonnull;

/**
 * Minimal handle for enqueuing tasks into a queued task runner.
 */
public interface QueuedTaskHandle {

    /**
     * Enqueues a task to run on a subsequent synchronous tick and starts the
     * underlying repeating task if it is not already running or pending restart.
     *
     * @param runnable the task to queue for execution
     */
    void addTask(@Nonnull final Runnable runnable);
}