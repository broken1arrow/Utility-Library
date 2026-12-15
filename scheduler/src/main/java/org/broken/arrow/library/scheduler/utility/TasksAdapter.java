package org.broken.arrow.library.scheduler.utility;

import org.broken.arrow.library.logging.Logging;
import org.broken.arrow.library.scheduler.modal.TaskHandle;
import org.broken.arrow.library.scheduler.modal.TaskHandleBukkit;
import org.broken.arrow.library.scheduler.modal.TaskHandleFolia;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;


import javax.annotation.Nonnull;
import java.util.concurrent.TimeUnit;

/**
 * Platform-agnostic task scheduling adapter supporting Folia regionized/asynchronous
 * schedulers as well as standard Bukkit/Paper {@code BukkitScheduler}.
 *
 * <p>
 * Detects Folia at class-initialization time and clamps timing arguments safely
 * so invalid tick values do not throw runtime exceptions. When no compatible
 * scheduler is available, scheduling methods return {@link #UNAVAILABLE_HANDLE}
 * instead of {@code null}.
 * </p>
 */
public class TasksAdapter {
    private final static Logging LOG = new Logging(TasksAdapter.class);
    static final TaskHandle UNAVAILABLE_HANDLE = new UnavailableTaskHandle();
    private static final boolean foliaSupport;
    private static boolean schedulerAvailable;

    static {
        boolean folia = detectFolia();
        foliaSupport = folia;

        if (folia) {
            try {
                Class.forName("io.papermc.paper.threadedregions.scheduler.ScheduledTask");
                schedulerAvailable = true;
            } catch (ClassNotFoundException exception) {
                schedulerAvailable = false;
                LOG.log(exception, () ->
                        "Folia was detected, but ScheduledTask was not found, task scheduling is disabled.");
            }
        } else {
            try {
                Class.forName("org.bukkit.scheduler.BukkitScheduler");
                schedulerAvailable = true;
            } catch (ClassNotFoundException exception) {
                schedulerAvailable = false;
                LOG.log(exception, () ->
                        "Neither Folia ScheduledTask nor BukkitScheduler was found, task scheduling is disabled.");
            }
        }
    }

    /**
     * Schedules a repeating synchronous/global task in ticks.
     *
     * <p>
     * Period is clamped to at least {@code 1L} tick. On Folia, initial delay is clamped
     * to at least {@code 1L} tick via {@code GlobalRegionScheduler}; on Bukkit/Paper,
     * initial delay is clamped to at least {@code 0L} ticks via {@code BukkitScheduler}.
     * </p>
     *
     * @param plugin   the owning plugin
     * @param delay    the initial delay in server ticks before the first execution
     * @param period   the interval in server ticks between repeated executions
     * @param runnable the task to execute repeatedly
     * @return a {@link TaskHandle} for the scheduled task, or {@link #UNAVAILABLE_HANDLE}
     *         if scheduling is unavailable
     */
    public static TaskHandle runTaskTimer(@Nonnull final Plugin plugin, final long delay, final long period, @Nonnull final Runnable runnable) {
        if (!canSchedule(plugin)) return UNAVAILABLE_HANDLE;

        final long safePeriod = Math.max(1L, period);
        final long safeDelay = Math.max(1L, delay);
        if (foliaSupport) {
            return TaskHandleFolia.of(Bukkit.getGlobalRegionScheduler().runAtFixedRate(
                    plugin,
                    task -> runnable.run(),
                    safeDelay,
                    safePeriod));
        }
        final long safeBukkitDelay = Math.max(0L, delay);

        return TaskHandleBukkit.of(Bukkit.getScheduler().runTaskTimer(plugin, runnable, safeBukkitDelay, safePeriod));
    }

    /**
     * Schedules a repeating asynchronous task using ticks converted to milliseconds
     * on Folia's {@code AsyncScheduler}, or ticks directly on {@code BukkitScheduler}.
     *
     * @param plugin   the owning plugin
     * @param delay    the initial delay in server ticks before the first execution
     * @param period   the interval in server ticks between repeated executions
     * @param runnable the task to execute repeatedly off the main/region thread
     * @return a {@link TaskHandle} for the scheduled task, or {@link #UNAVAILABLE_HANDLE}
     *         if scheduling is unavailable
     */
    public static TaskHandle runTaskTimerAsynchronously(@Nonnull final Plugin plugin, final long delay, final long period, @Nonnull final Runnable runnable) {
        if (!canSchedule(plugin)) return UNAVAILABLE_HANDLE;

        final long safePeriod = Math.max(1L, period);
        final long safeDelay = Math.max(0L, delay);

        if (foliaSupport) {
            return TaskHandleFolia.of(Bukkit.getAsyncScheduler().runAtFixedRate(
                    plugin,
                    task -> runnable.run(),
                    safeDelay * 50L,
                    safePeriod * 50L,
                    TimeUnit.MILLISECONDS));
        }

        return TaskHandleBukkit.of(Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, runnable, safeDelay, safePeriod));
    }

    /**
     * Checks whether a compatible scheduler was detected during initialization and logs
     * a refusal message if task scheduling cannot proceed.
     *
     * @param plugin the plugin requesting task scheduling
     * @return {@code true} if tasks can be scheduled, {@code false} otherwise
     */
    private static boolean canSchedule(@Nonnull final Plugin plugin) {
        if (!schedulerAvailable) {
            LOG.log(() -> "Refusing to start task for " + plugin.getName()
                    + ", no compatible scheduler implementation is available.");
            return false;
        }
        return true;
    }

    /**
     * Detects whether the server is running Folia using Paper's {@code ServerBuildInfo}
     * brand check when available, falling back to a {@code RegionizedServer} class check.
     *
     * @return {@code true} if running on Folia, {@code false} otherwise
     */
    private static boolean detectFolia() {
        try {
            Class<?> buildInfoClass = Class.forName("io.papermc.paper.ServerBuildInfo");
            Class<?> keyClass = Class.forName("net.kyori.adventure.key.Key");
            Object buildInfo = buildInfoClass.getMethod("buildInfo").invoke(null);
            Object foliaKey = keyClass.getMethod("key", String.class, String.class)
                    .invoke(null, "papermc", "folia");
            return (boolean) buildInfoClass
                    .getMethod("isBrandCompatible", keyClass)
                    .invoke(buildInfo, foliaKey);
        } catch (ReflectiveOperationException ignored) {
        }

        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    /**
     * No-op {@link TaskHandle} returned when no compatible scheduler is available,
     * preventing {@code null} dereferences in callers and reporting tasks as canceled.
     */
    private static class UnavailableTaskHandle implements TaskHandle {

        /**
         * Logs that cancellation is not possible because no compatible scheduler is available.
         */
        @Override
        public void cancel() {
            LOG.log(() -> "Cannot cancel task because no compatible scheduler implementation is available.");
        }

        /**
         * Always returns {@code true} because no task was scheduled.
         *
         * @return {@code true}
         */
        @Override
        public boolean isCancelled() {
            return true;
        }
    }

}
