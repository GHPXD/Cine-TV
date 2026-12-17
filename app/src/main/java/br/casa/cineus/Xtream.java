package br.casa.cineus;

import android.content.Context;
import android.util.Base64;
import android.util.JsonReader;
import android.util.JsonToken;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cliente da API Xtream Codes (player_api.php).
 * Respostas grandes vao para um arquivo de cache e sao lidas em streaming (JsonReader),
 * guardando so os campos usados. Categorias ficam em memoria; listas em um LRU pequeno.
 */
final class Xtream {

    static final class Category {
        final String id, name;
        final boolean adult;

        Category(String id, String name) {
            this.id = id;
            this.name = pretty(name);
            this.adult = ADULT.matcher(name).find();
        }
    }

    private static final Pattern SYMBOLS = Pattern.compile("[\\p{So}\\p{Cs}\\uFE0F\\u200D#*_]+");
    private static final Pattern GENERIC = Pattern.compile(
            "(?i)(filmes?|s[eé]ries?|canais|canal|tv|vod|movies?|live|ao vivo)");

    /** "✨SERIES | DORAMA" -> "Dorama"; "NOVELAS | TIKTOK" -> "Novelas · Tiktok". */
    static String pretty(String raw) {
        if (raw == null) return "";
        String s = SYMBOLS.matcher(raw).replaceAll(" ");
        List<String> parts = new ArrayList<>();
        for (String p : s.split("[|/]")) {
            p = p.trim().replaceAll("\\s+", " ");
            if (!p.isEmpty()) parts.add(p);
        }
        if (parts.size() > 1 && GENERIC.matcher(parts.get(0)).matches()) parts.remove(0);
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(p.equals(p.toUpperCase(Locale.ROOT)) ? titleCase(p) : p);
        }
        return sb.length() == 0 ? raw.trim() : sb.toString();
    }

    private static String titleCase(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.split(" ")) {
            if (sb.length() > 0) sb.append(' ');
            boolean keep = w.length() <= 3 && !w.matches("(?i)de|da|do|das|dos|e|em|com|ao");
            if (keep || w.isEmpty()) sb.append(w);
            else sb.append(w.charAt(0)).append(w.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }

    /** Chave para achar o mesmo titulo em versoes diferentes (Dublado, 4K, [L]...). */
    static String sameKey(String name) {
        String s = Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        // tira [..] e (..) mas mantem o ano: "Pecadores (2025) [Dub]" -> "pecadores2025"
        s = s.replaceAll("\\[[^\\]]*\\]", " ").replaceAll("\\((?!\\s*(19|20)\\d\\d\\s*\\))[^)]*\\)", " ");
        s = s.replaceAll("\\b(dublado|dub|legendado|leg|dual|4k|uhd|fhd|hd|sd|1080p|720p|hdr|cinema|cam|ts)\\b", " ");
        return s.replaceAll("[^a-z0-9]+", "");
    }

    /** Mesmo titulo + mesma capa = mesma obra (versoes repetidas em varias categorias). */
    static String dupKey(Item it) {
        String k = sameKey(it.name);
        if (k.isEmpty()) return it.type + ":" + it.id;
        String icon = it.icon == null ? "" : it.icon.replaceFirst("^https?://[^/]+", "");
        return it.type + ":" + k + "|" + icon;
    }

    static final class SeriesInfo {
        String name = "", cover = "", backdrop = "", plot = "", genre = "", year = "", rating = "";
        /** temporada -> episodios (em ordem). */
        final Map<Integer, List<Item>> seasons = new HashMap<>();
        final List<Integer> seasonOrder = new ArrayList<>();
    }

    static final class VodInfo {
        String plot = "", backdrop = "", genre = "", year = "", rating = "", duration = "", cover = "";
    }

    interface Cb<T> {
        void done(T result, String error);
    }

    static final Pattern ADULT = Pattern.compile("(?i)(adult|xxx|\\+18|18\\+|adulto|\\bhot\\b|porn|sexy)");
    private static final long LIST_TTL = 6 * 3600_000L, CAT_TTL = 6 * 3600_000L;

    private final Store store;
    private final File dir;
    private final Map<Integer, List<Category>> cats = new HashMap<>();
    private final Map<Integer, Set<String>> adultCats = new HashMap<>();
    private final LruCache<String, List<Item>> lists = new LruCache<>(5);

    Xtream(Context c, Store store) {
        this.store = store;
        this.dir = new File(c.getCacheDir(), "api");
        dir.mkdirs();
    }

    void trim() {
        lists.evictAll();
    }

    void clearCache() {
        lists.evictAll();
        cats.clear();
        adultCats.clear();
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) f.delete();
    }

    // ================================================================ URLs

    static String normalizeServer(String s) {
        s = s.trim();
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://" + s;
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    private String api(String action) {
        return store.server() + "/player_api.php?username=" + enc(store.user())
                + "&password=" + enc(store.pass()) + (action == null ? "" : "&action=" + action);
    }

    private String path(String kind, String id, String ext) {
        return store.server() + "/" + kind + "/" + enc(store.user()) + "/" + enc(store.pass()) + "/" + id + "." + ext;
    }

    String playUrl(Item it, boolean liveHls) {
        switch (it.type) {
            case Item.MOVIE: return path("movie", it.id, it.ext.isEmpty() ? "mp4" : it.ext);
            case Item.EPISODE: return path("series", it.id, it.ext.isEmpty() ? "mp4" : it.ext);
            default: return path("live", it.id, liveHls ? "m3u8" : "ts");
        }
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    // ================================================================ login

    /** Valida a conta. Retorna a data de vencimento formatada (ou "" se sem data). */
    String loginSync(String server, String user, String pass) throws IOException {
        String url = server + "/player_api.php?username=" + enc(user) + "&password=" + enc(pass);
        JSONObject o;
        try {
            o = new JSONObject(readString(url));
        } catch (org.json.JSONException e) {
            throw new IOException("O servidor não respondeu como um servidor Xtream.");
        }
        JSONObject ui = o.optJSONObject("user_info");
        if (ui == null || ui.optInt("auth", 0) != 1) throw new IOException("Usuário ou senha incorretos.");
        String status = ui.optString("status", "Active");
        if (!"Active".equalsIgnoreCase(status)) throw new IOException("Conta " + status + ".");
        return formatExp(ui.optString("exp_date", ""));
    }

    static String formatExp(String epoch) {
        try {
            long t = Long.parseLong(epoch.trim()) * 1000L;
            return new SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(new Date(t));
        } catch (Exception e) {
            return "";
        }
    }

    // ================================================================ categorias

    private static String catAction(int type) {
        return type == Item.MOVIE ? "get_vod_categories" : type == Item.SERIES ? "get_series_categories" : "get_live_categories";
    }

    private static String listAction(int type) {
        return type == Item.MOVIE ? "get_vod_streams" : type == Item.SERIES ? "get_series" : "get_live_streams";
    }

    synchronized List<Category> categoriesSync(int type) throws IOException {
        List<Category> c = cats.get(type);
        if (c != null) return c;
        File f = fetch(api(catAction(type)), "cat_" + type, CAT_TTL);
        List<Category> out = new ArrayList<>();
        Set<String> adult = new HashSet<>();
        try (JsonReader r = reader(f)) {
            if (r.peek() == JsonToken.BEGIN_ARRAY) {
                r.beginArray();
                while (r.hasNext()) {
                    String id = "", name = "";
                    r.beginObject();
                    while (r.hasNext()) {
                        String k = r.nextName();
                        if (k.equals("category_id")) id = str(r);
                        else if (k.equals("category_name")) name = str(r);
                        else r.skipValue();
                    }
                    r.endObject();
                    Category cat = new Category(id, name.trim());
                    out.add(cat);
                    if (cat.adult) adult.add(id);
                }
                r.endArray();
            } else {
                r.skipValue();
            }
        }
        cats.put(type, out);
        adultCats.put(type, adult);
        return out;
    }

    boolean isAdult(Item it) {
        int t = it.type == Item.EPISODE ? Item.SERIES : it.type;
        Set<String> a = adultCats.get(t);
        return a != null && a.contains(it.cat);
    }

    // ================================================================ listas

    /** Itens de uma categoria (catId null = todos). */
    List<Item> itemsSync(int type, String catId) throws IOException {
        String key = type + "/" + (catId == null ? "*" : catId);
        List<Item> l = lists.get(key);
        if (l != null) return l;
        String url = api(listAction(type)) + (catId == null ? "" : "&category_id=" + enc(catId));
        File f = fetch(url, "list_" + type + "_" + (catId == null ? "all" : safe(catId)), LIST_TTL);
        l = parseItems(f, type);
        lists.put(key, l);
        return l;
    }

    /** Adicionados recentemente (sem adulto), do catalogo completo. */
    List<Item> recentSync(int type, int n) throws IOException {
        categoriesSync(type);
        List<Item> all = new ArrayList<>(itemsSync(type, null));
        List<Item> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Collections.sort(all, (a, b) -> Long.compare(b.added, a.added));
        for (Item it : all) {
            if (!isAdult(it) && seen.add(dupKey(it))) out.add(it);
            if (out.size() >= n) break;
        }
        return out;
    }

    private static List<Item> parseItems(File f, int type) throws IOException {
        List<Item> out = new ArrayList<>();
        try (JsonReader r = reader(f)) {
            if (r.peek() != JsonToken.BEGIN_ARRAY) {
                r.skipValue();
                return out;
            }
            r.beginArray();
            while (r.hasNext()) {
                if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); continue; }
                Item it = new Item();
                it.type = type;
                r.beginObject();
                while (r.hasNext()) {
                    String k = r.nextName();
                    switch (k) {
                        case "stream_id":
                        case "series_id": it.id = str(r); break;
                        case "name": it.name = str(r).trim(); break;
                        case "stream_icon":
                        case "cover": it.icon = str(r); break;
                        case "container_extension": it.ext = str(r); break;
                        case "category_id": it.cat = str(r); break;
                        case "added":
                        case "last_modified": {
                            long v = num(str(r));
                            if (v > it.added) it.added = v;
                            break;
                        }
                        case "rating": it.rating = str(r); break;
                        default: r.skipValue();
                    }
                }
                r.endObject();
                if (!it.id.isEmpty()) out.add(it);
            }
            r.endArray();
        }
        return out;
    }

    // ================================================================ detalhes

    SeriesInfo seriesSync(String seriesId) throws Exception {
        JSONObject o = new JSONObject(readString(api("get_series_info") + "&series_id=" + enc(seriesId)));
        SeriesInfo s = new SeriesInfo();
        JSONObject info = o.optJSONObject("info");
        if (info != null) {
            s.name = info.optString("name");
            s.cover = info.optString("cover");
            s.plot = clean(info.optString("plot"));
            s.genre = clean(info.optString("genre"));
            s.year = year(info.optString("releaseDate", info.optString("release_date")));
            s.rating = clean(info.optString("rating"));
            s.backdrop = firstUrl(info.opt("backdrop_path"));
        }
        Object eps = o.opt("episodes");
        List<JSONArray> groups = new ArrayList<>();
        if (eps instanceof JSONObject) {
            for (Iterator<String> k = ((JSONObject) eps).keys(); k.hasNext(); ) {
                JSONArray a = ((JSONObject) eps).optJSONArray(k.next());
                if (a != null) groups.add(a);
            }
        } else if (eps instanceof JSONArray) {
            JSONArray a = (JSONArray) eps;
            for (int i = 0; i < a.length(); i++) if (a.optJSONArray(i) != null) groups.add(a.optJSONArray(i));
        }
        for (JSONArray g : groups) {
            for (int i = 0; i < g.length(); i++) {
                JSONObject e = g.optJSONObject(i);
                if (e == null) continue;
                Item it = new Item();
                it.type = Item.EPISODE;
                it.id = e.optString("id");
                it.ext = e.optString("container_extension", "mp4");
                it.season = e.optInt("season", 1);
                it.episode = e.optInt("episode_num", i + 1);
                String t = clean(e.optString("title"));
                // "Serie - S01E02 - Titulo" -> "Titulo"
                String shortT = t.replaceFirst("(?i)^.*?\\bS\\d{1,2}\\s*E\\d{1,4}\\b\\s*[-–:|.]?\\s*", "").trim();
                it.name = shortT.isEmpty() ? "Episódio " + it.episode : shortT;
                it.seriesId = seriesId;
                it.seriesName = s.name;
                it.cat = "";
                JSONObject ei = e.optJSONObject("info");
                if (ei != null) {
                    it.plot = clean(ei.optString("plot"));
                    it.durationSec = ei.optLong("duration_secs", 0);
                    it.icon = ei.optString("movie_image", "");
                }
                if (it.icon.isEmpty()) it.icon = s.cover;
                List<Item> list = s.seasons.get(it.season);
                if (list == null) {
                    list = new ArrayList<>();
                    s.seasons.put(it.season, list);
                }
                list.add(it);
            }
        }
        s.seasonOrder.addAll(s.seasons.keySet());
        Collections.sort(s.seasonOrder);
        for (List<Item> l : s.seasons.values()) Collections.sort(l, (a, b) -> a.episode - b.episode);
        return s;
    }

    VodInfo vodSync(String vodId) throws Exception {
        JSONObject o = new JSONObject(readString(api("get_vod_info") + "&vod_id=" + enc(vodId)));
        VodInfo v = new VodInfo();
        JSONObject info = o.optJSONObject("info");
        if (info != null) {
            v.plot = clean(info.optString("plot", info.optString("description")));
            v.genre = clean(info.optString("genre"));
            v.year = year(info.optString("releasedate", info.optString("release_date")));
            v.rating = clean(info.optString("rating"));
            v.duration = clean(info.optString("duration"));
            v.backdrop = firstUrl(info.opt("backdrop_path"));
            v.cover = info.optString("movie_image", info.optString("cover_big"));
        }
        return v;
    }

    /** [agora, a seguir] do canal (textos ja formatados) ou vazios. */
    String[] epgSync(String streamId) {
        String[] out = {"", ""};
        try {
            JSONObject o = new JSONObject(readString(api("get_short_epg") + "&stream_id=" + enc(streamId) + "&limit=2"));
            JSONArray a = o.optJSONArray("epg_listings");
            if (a == null) return out;
            for (int i = 0; i < Math.min(2, a.length()); i++) {
                JSONObject e = a.optJSONObject(i);
                if (e == null) continue;
                String title = b64(e.optString("title"));
                String start = hhmm(e.optString("start"));
                String end = hhmm(e.optString("end"));
                out[i] = (start.isEmpty() ? "" : start + (end.isEmpty() ? "" : "–" + end) + "  ") + title;
            }
        } catch (Exception ignored) { }
        return out;
    }

    // ================================================================ HTTP e cache

    private File fetch(String url, String name, long ttl) throws IOException {
        File f = new File(dir, name + ".json");
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < ttl && f.length() > 0) return f;
        File tmp = new File(dir, name + ".tmp");
        HttpURLConnection c = open(url);
        try (InputStream in = new BufferedInputStream(c.getInputStream(), 32 * 1024);
             OutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[32 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } catch (IOException e) {
            tmp.delete();
            if (f.exists()) return f; // sem rede: usa o cache antigo
            throw e;
        } finally {
            c.disconnect();
        }
        if (!tmp.renameTo(f)) {
            f.delete();
            tmp.renameTo(f);
        }
        return f;
    }

    private static String readString(String url) throws IOException {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream()) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(12_000);
        c.setReadTimeout(40_000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "CineusTV/1.2 (Android)");
        int code = c.getResponseCode();
        if (code >= 400) {
            c.disconnect();
            throw new IOException("Servidor respondeu " + code + ".");
        }
        return c;
    }

    private static JsonReader reader(File f) throws IOException {
        JsonReader r = new JsonReader(new InputStreamReader(new BufferedInputStream(new FileInputStream(f), 32 * 1024), StandardCharsets.UTF_8));
        r.setLenient(true);
        return r;
    }

    /** Le qualquer valor simples como texto (numeros e strings misturados nas APIs). */
    private static String str(JsonReader r) throws IOException {
        JsonToken t = r.peek();
        switch (t) {
            case STRING:
            case NUMBER: return r.nextString();
            case BOOLEAN: return String.valueOf(r.nextBoolean());
            case NULL: r.nextNull(); return "";
            default: r.skipValue(); return "";
        }
    }

    private static long num(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static String safe(String s) {
        return s.replaceAll("[^A-Za-z0-9_-]", "_");
    }

    private static String clean(String s) {
        return s == null || s.equals("null") ? "" : s.trim();
    }

    private static String year(String s) {
        s = clean(s);
        return s.length() >= 4 ? s.substring(0, 4) : s;
    }

    private static String firstUrl(Object o) {
        if (o instanceof JSONArray) return ((JSONArray) o).length() > 0 ? ((JSONArray) o).optString(0) : "";
        return o == null ? "" : clean(String.valueOf(o));
    }

    private static String b64(String s) {
        try {
            return new String(Base64.decode(s, Base64.DEFAULT), StandardCharsets.UTF_8).trim();
        } catch (Exception e) {
            return s;
        }
    }

    private static String hhmm(String s) {
        // "2026-12-17 21:00:00" -> "21:00"
        int i = s.indexOf(' ');
        return i > 0 && s.length() >= i + 6 ? s.substring(i + 1, i + 6) : "";
    }

    // ================================================================ assincrono

    interface Job<T> {
        T run() throws Exception;
    }

    static <T> void async(Job<T> job, Cb<T> cb) {
        App.bg(() -> {
            T res = null;
            String err = null;
            try {
                res = job.run();
            } catch (java.net.UnknownHostException e) {
                err = "Sem internet ou servidor não encontrado.";
            } catch (java.net.SocketTimeoutException e) {
                err = "O servidor demorou para responder.";
            } catch (Exception e) {
                err = e.getMessage() != null ? e.getMessage() : "Erro ao carregar.";
            }
            final T r = res;
            final String er = err;
            App.ui(() -> cb.done(r, er));
        });
    }
}
