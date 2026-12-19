package org.broken.arrow.library.scheduler.handle;

import javax.annotation.Nonnull;

/**
 * Minimal handle for enqueuing tasks into a burst task runner.
 */
public interface BurstTaskHandle<T, V extends Runnable> {

    /**
     * Submits a task for coalesced, deferred execution under the given key.
     *
     * <p>
     * If a pending task already exists for {@code key}, it is replaced by {@code task}.
     * Updates {@code lastUpdateTick} and initializes {@code firstUpdateTick} if no batch window is active.
     * </p>
     *
     * @param key  the key identifying the coalesced task slot
     * @param task the task to run when the batch flushes
     */
    void submit(@Nonnull final T key, @Nonnull final V task);

}
