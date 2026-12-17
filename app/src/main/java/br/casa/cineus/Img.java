package br.casa.cineus;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Carregador de imagens minimo e economico:
 * decodifica ja no tamanho do quadro, em RGB_565 (metade da memoria),
 * cache em memoria (12 MB) e em disco (60 MB).
 */
final class Img {
    private static final int MEM_BYTES = 12 * 1024 * 1024;
    private static final long DISK_BYTES = 60L * 1024 * 1024;

    private final File dir;
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final LruCache<String, Bitmap> mem = new LruCache<String, Bitmap>(MEM_BYTES) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    Img(Context c) {
        dir = new File(c.getCacheDir(), "img");
        dir.mkdirs();
        pool.execute(this::trimDisk);
    }

    void trim() {
        mem.evictAll();
    }

    /** Carrega url em v, decodificando para ~w x h pixels. */
    void load(ImageView v, String url, int w, int h) {
        v.setTag(R.id.img_url, url);
        if (url == null || url.isEmpty() || !url.startsWith("http")) {
            v.setImageDrawable(null);
            return;
        }
        final String key = url + "@" + w;
        Bitmap b = mem.get(key);
        if (b != null) {
            v.setImageBitmap(b);
            return;
        }
        v.setImageDrawable(null);
        pool.execute(() -> {
            if (!url.equals(v.getTag(R.id.img_url))) return; // view ja foi reaproveitada
            Bitmap bm = get(url, w, h);
            if (bm == null) return;
            mem.put(key, bm);
            App.ui(() -> {
                if (url.equals(v.getTag(R.id.img_url))) v.setImageBitmap(bm);
            });
        });
    }

    private Bitmap get(String url, int w, int h) {
        File f = new File(dir, md5(url));
        try {
            if (!f.exists()) {
                File tmp = new File(dir, f.getName() + ".tmp");
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(10_000);
                c.setReadTimeout(20_000);
                c.setInstanceFollowRedirects(true);
                c.setRequestProperty("User-Agent", "CineusTV/1.2 (Android)");
                try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[16 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                } finally {
                    c.disconnect();
                }
                if (!tmp.renameTo(f)) return null;
            } else {
                f.setLastModified(System.currentTimeMillis());
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            int s = 1;
            while (o.outWidth / (s * 2) >= w && o.outHeight / (s * 2) >= h) s *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = s;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
            if (b == null) {
                f.delete();
                return null;
            }
            // Reduz mais se ainda estiver bem maior que o quadro.
            if (b.getWidth() > w * 1.5f && b.getHeight() > h * 1.5f) {
                float k = Math.max(w / (float) b.getWidth(), h / (float) b.getHeight());
                Bitmap sc = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
                if (sc != b) b.recycle();
                b = sc;
            }
            return b;
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    private void trimDisk() {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        long total = 0;
        for (File f : fs) total += f.length();
        if (total <= DISK_BYTES) return;
        Arrays.sort(fs, Comparator.comparingLong(File::lastModified));
        for (File f : fs) {
            if (total <= DISK_BYTES * 0.8) break;
            total -= f.length();
            f.delete();
        }
    }

    private static String md5(String s) {
        try {
            byte[] d = MessageDigest.getInstance("MD5").digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : d) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }
}
