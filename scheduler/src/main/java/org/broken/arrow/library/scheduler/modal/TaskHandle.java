package org.broken.arrow.library.scheduler.modal;

/**
 * Abstraction over a scheduled task handle across different server platforms
 * (such as Bukkit/Paper and Folia).
 */
public interface TaskHandle {

    /**
     * Attempts to cancel the underlying scheduled task.
     */
    void cancel();

    /**
     * Checks whether the task has been canceled or is no longer active.
     *
     * @return {@code true} if the task is canceled, {@code false} otherwise
     */
    boolean isCancelled();
}