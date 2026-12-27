package org.broken.arrow.library.scheduler.handle;

import javax.annotation.Nonnull;
import java.util.function.Consumer;

/**
 * Minimal handle for enqueuing tasks into a burst task runner.
 */
public interface BurstDispatcher<T, V extends Consumer<T>> {


    /**
     * Submits a task for debounced, batch-coalesced execution under the given key.
     *
     * <p>
     * If a pending task already exists for {@code key}, it is replaced by {@code task}
     * before the batch flushes.
     * </p>
     *
     * @param key  the key identifying the coalesced task slot
     * @param task the task to run when the batch flushes
     */
    void submit(@Nonnull final T key, @Nonnull final V task);

}
