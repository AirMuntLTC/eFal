package com.efal.core.bridge;

import android.os.Process;

import java.nio.ByteBuffer;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded background pool for native media work. Callers never block the main
 * thread: when the queue is full, the returned future completes immediately
 * with a safe fallback value instead of running the work on the caller.
 *
 * Buffers passed in must be direct and must not be reused until the returned
 * future completes.
 */
public final class NativeTaskDispatcher {
    private static final int WORKERS =
            Math.max(2, Math.min(3, Runtime.getRuntime().availableProcessors() / 2));
    private static final int QUEUE_CAPACITY = 32;
    private static final AtomicInteger THREAD_SEQ = new AtomicInteger(1);

    private static final ThreadFactory FACTORY = runnable -> {
        Thread thread = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            runnable.run();
        }, "efal-native-worker-" + THREAD_SEQ.getAndIncrement());
        thread.setDaemon(true);
        return thread;
    };

    private static final ThreadPoolExecutor EXECUTOR = new ThreadPoolExecutor(
            WORKERS,
            WORKERS,
            30L,
            TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(QUEUE_CAPACITY),
            FACTORY,
            new ThreadPoolExecutor.AbortPolicy()
    );

    static {
        EXECUTOR.allowCoreThreadTimeOut(true);
    }

    private NativeTaskDispatcher() {}

    public static Future<Boolean> downsampleRgbaAsync(
            ByteBuffer src,
            int srcW,
            int srcH,
            ByteBuffer dst,
            int dstW,
            int dstH
    ) {
        if (!EfalNativeBridge.isCppReady() || src == null || dst == null
                || !src.isDirect() || !dst.isDirect()) {
            return CompletableFuture.completedFuture(false);
        }
        return submit(
                () -> EfalNativeBridge.nativeDownsampleRgbaDirectBuffer(src, srcW, srcH, dst, dstW, dstH),
                false
        );
    }

    public static Future<Boolean> blurHashPreviewAsync(
            ByteBuffer src,
            int srcW,
            int srcH,
            ByteBuffer dst,
            int dstW,
            int dstH
    ) {
        if (!EfalNativeBridge.isCppReady() || src == null || dst == null
                || !src.isDirect() || !dst.isDirect()) {
            return CompletableFuture.completedFuture(false);
        }
        return submit(
                () -> EfalNativeBridge.nativeComputeBlurHashPreview(src, srcW, srcH, dst, dstW, dstH),
                false
        );
    }

    /** Returns the packed header value, or -1 when unavailable. */
    public static Future<Long> parseFeedPacketAsync(ByteBuffer packet) {
        if (!EfalNativeBridge.isCppReady() || packet == null || !packet.isDirect()) {
            return CompletableFuture.completedFuture(-1L);
        }
        return submit(() -> EfalNativeBridge.nativeParseFeedPacketHeader(packet), -1L);
    }

    /** Runs a plain task on the pool. Returns false if the queue is full. */
    public static boolean execute(Runnable task) {
        try {
            EXECUTOR.execute(task);
            return true;
        } catch (RejectedExecutionException e) {
            return false;
        }
    }

    public static void shutdown() {
        ExecutorService executor = EXECUTOR;
        executor.shutdown();
    }

    private static <T> Future<T> submit(Callable<T> task, T fallback) {
        try {
            return EXECUTOR.submit(task);
        } catch (RejectedExecutionException e) {
            return CompletableFuture.completedFuture(fallback);
        }
    }
}
