package org.broken.arrow.library.chunk.tracking.tasks;

import org.broken.arrow.library.chunk.tracking.utility.ChunkState;
import org.broken.arrow.library.scheduler.tasks.AsynchronouslyBurstTask;
import org.broken.arrow.library.scheduler.tasks.TickClock;
import org.broken.arrow.library.serialize.utility.converters.world.ChunkKey;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.checkerframework.checker.nullness.qual.NonNull;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Dispatches {@link ChunkState} updates asynchronously using a batched, debounced approach.
 *
 * <p>
 * This dispatcher collects submitted {@link ChunkState} instances and processes them after a short
 * delay. This allows multiple rapid updates to the same chunk (such as those generated during
 * player teleports or joins) to be coalesced into a single operation, drastically reducing system load.
 * </p>
 *
 * <p>
 * Updates are stored per {@link ChunkKey}. If multiple updates are submitted for the same chunk key
 * before the batch flushes, only the most recent state is retained and applied.
 * </p>
 *
 * <p>
 * Flush timing is controlled by two thresholds measured via {@link TickClock}:
 * </p>
 * <ul>
 *   <li><b>Quiet period:</b> Flushes once no new submissions have arrived for at least {@code quietPeriod} ticks.</li>
 *   <li><b>Maximum delay:</b> Forces a flush once {@code maxDelay} ticks have elapsed since the first
 *   unflushed submission, preventing starvation during continuous bursts.</li>
 * </ul>
 *
 *
 * <p>
 * The dispatcher runs asynchronously on a repeating task and invokes {@link ChunkState#apply()}
 * for each unique pending state when flushing. This class is fully thread-safe.
 * </p>
 */
public class ChunkChangeDispatcher extends AsynchronouslyBurstTask<ChunkKey, Consumer<ChunkKey>> {

    /**
     * Creates a new asynchronous burst task for the given plugin and starts a 1-tick {@link TickClock}.
     *
     * @param plugin the owning plugin used to schedule the asynchronous task and tick clock
     */
    public ChunkChangeDispatcher(@NonNull Plugin plugin) {
        super(plugin);
    }

}

