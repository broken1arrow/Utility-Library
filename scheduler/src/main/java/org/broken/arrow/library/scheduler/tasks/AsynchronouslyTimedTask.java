package org.broken.arrow.library.scheduler.tasks;

import org.broken.arrow.library.scheduler.modal.TaskHandle;
import org.broken.arrow.library.scheduler.modal.TimedTask;
import org.broken.arrow.library.scheduler.utility.TasksAdapter;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import javax.annotation.Nonnull;

/**
 * Base class for repeating asynchronous tasks managed through {@link TasksAdapter}.
 */
public abstract class AsynchronouslyTimedTask extends TimedTask {

    /**
     * Creates a new asynchronous timed task for the given plugin.
     *
     * @param plugin the owning plugin instance
     */
    public AsynchronouslyTimedTask(@Nonnull final Plugin plugin) {
        super(plugin);
    }

    @Override
    protected @NotNull TaskHandle scheduleTask(@NotNull Plugin plugin, long delay, long period) {
        return TasksAdapter.runTaskTimerAsynchronously(plugin, delay, period, this);
    }

}
