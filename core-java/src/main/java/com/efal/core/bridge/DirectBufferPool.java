package com.efal.core.bridge;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class DirectBufferPool {
    public static final int TIER_4MB = 4 * 1024 * 1024;
    public static final int TIER_8MB = 8 * 1024 * 1024;
    private static final int MAX_SLABS_PER_TIER = 3;

    private static final Deque<ByteBuffer> POOL_4MB = new ArrayDeque<>(MAX_SLABS_PER_TIER);
    private static final Deque<ByteBuffer> POOL_8MB = new ArrayDeque<>(MAX_SLABS_PER_TIER);
    private static final Object LOCK = new Object();

    private static final AtomicInteger HITS = new AtomicInteger(0);
    private static final AtomicInteger MISSES = new AtomicInteger(0);
    private static final AtomicLong ALLOCATED_BYTES = new AtomicLong(0L);

    private DirectBufferPool() {}

    public static ByteBuffer acquire(int minBytes) {
        if (minBytes <= TIER_4MB) {
            synchronized (LOCK) {
                ByteBuffer buf = POOL_4MB.pollFirst();
                if (buf != null) {
                    HITS.incrementAndGet();
                    buf.clear();
                    return buf;
                }
            }
            MISSES.incrementAndGet();
            ALLOCATED_BYTES.addAndGet(TIER_4MB);
            return ByteBuffer.allocateDirect(TIER_4MB).order(ByteOrder.nativeOrder());
        }

        if (minBytes <= TIER_8MB) {
            synchronized (LOCK) {
                ByteBuffer buf = POOL_8MB.pollFirst();
                if (buf != null) {
                    HITS.incrementAndGet();
                    buf.clear();
                    return buf;
                }
            }
            MISSES.incrementAndGet();
            ALLOCATED_BYTES.addAndGet(TIER_8MB);
            return ByteBuffer.allocateDirect(TIER_8MB).order(ByteOrder.nativeOrder());
        }

        MISSES.incrementAndGet();
        return ByteBuffer.allocateDirect(minBytes).order(ByteOrder.nativeOrder());
    }

    public static void release(ByteBuffer buffer) {
        if (buffer == null || !buffer.isDirect()) return;
        buffer.clear();
        int cap = buffer.capacity();
        synchronized (LOCK) {
            if (cap == TIER_4MB && POOL_4MB.size() < MAX_SLABS_PER_TIER) {
                POOL_4MB.offerFirst(buffer);
            } else if (cap == TIER_8MB && POOL_8MB.size() < MAX_SLABS_PER_TIER) {
                POOL_8MB.offerFirst(buffer);
            }
        }
    }

    public static String getTelemetryStats() {
        int hits = HITS.get();
        int total = hits + MISSES.get();
        int hitPct = (total == 0) ? 100 : (hits * 100) / total;
        long mb = ALLOCATED_BYTES.get() / (1024L * 1024L);
        return "Pool Hit: " + hitPct + "% | Direct Slab: " + mb + "MB";
    }
}
