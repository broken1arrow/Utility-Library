package org.broken.arrow.library.scheduler;

import org.broken.arrow.library.scheduler.modal.TaskHandle;
import org.broken.arrow.library.scheduler.modal.TimedTask;
import org.broken.arrow.library.scheduler.utility.TasksAdapter;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import javax.annotation.Nonnull;

/**
 * Base class for repeating synchronous tasks managed through {@link TasksAdapter}.
 */
public abstract class SynchronousTimedTask extends TimedTask {

    /**
     * Creates a new synchronous timed task for the given plugin.
     *
     * @param plugin the owning plugin instance
     */
    public SynchronousTimedTask(@Nonnull final Plugin plugin) {
        super(plugin);
    }

    @Override
    protected @NotNull TaskHandle scheduleTask(@NotNull Plugin plugin, long delay, long period) {
        return TasksAdapter.runTaskTimerAsynchronously(plugin, delay, period, this);
    }

}
