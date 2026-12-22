package com.efal.core.bridge;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Zero-copy-friendly, atomic local cache store backed by Rust FNV-1a keys
 * and NativeTaskDispatcher background IO workers.
 */
public final class LocalOfflineCacheStore {
    private static final ConcurrentHashMap<String, String> MEM_CACHE = new ConcurrentHashMap<>(64);

    private LocalOfflineCacheStore() {}

    public static String readCacheFirst(File cacheDir, String namespace, String rawKey) {
        if (cacheDir == null || rawKey == null) return null;
        String hex = EfalCommentBridge.fastCacheKeyHex(namespace + ":" + rawKey);
        String memHit = MEM_CACHE.get(hex);
        if (memHit != null) return memHit;

        File file = new File(cacheDir, hex + ".json");
        if (!file.exists() || file.length() <= 0L || file.length() > 2L * 1024L * 1024L) {
            return null;
        }
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] buf = new byte[(int) file.length()];
            int read = 0;
            while (read < buf.length) {
                int r = fis.read(buf, read, buf.length - read);
                if (r < 0) break;
                read += r;
            }
            if (read > 0) {
                String value = new String(buf, 0, read, StandardCharsets.UTF_8);
                MEM_CACHE.put(hex, value);
                return value;
            }
        } catch (Exception ignored) {}
        return null;
    }

    public static void writeCacheAsync(File cacheDir, String namespace, String rawKey, String jsonPayload) {
        if (cacheDir == null || rawKey == null || jsonPayload == null) return;
        String hex = EfalCommentBridge.fastCacheKeyHex(namespace + ":" + rawKey);
        MEM_CACHE.put(hex, jsonPayload);

        NativeTaskDispatcher.execute(() -> {
            try {
                if (!cacheDir.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    cacheDir.mkdirs();
                }
                File target = new File(cacheDir, hex + ".json");
                File tmp = new File(cacheDir, hex + "." + System.nanoTime() + ".tmp");
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    fos.write(jsonPayload.getBytes(StandardCharsets.UTF_8));
                    fos.flush();
                }
                if (target.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.renameTo(target);
            } catch (Exception ignored) {}
        });
    }
}
