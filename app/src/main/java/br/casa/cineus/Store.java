package br.casa.cineus;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/** Conta, preferencias, favoritos e progresso. Tudo local ao aparelho. */
final class Store {
    private final SharedPreferences sp;
    private JSONObject favs, prog;

    Store(Context c) {
        sp = c.getSharedPreferences("cineus", Context.MODE_PRIVATE);
    }

    // ---------------------------------------------------------------- conta
    boolean hasAccount() { return !server().isEmpty() && !user().isEmpty(); }
    String server() { return sp.getString("server", ""); }
    String user() { return sp.getString("user", ""); }
    String pass() { return sp.getString("pass", ""); }
    String expires() { return sp.getString("exp", ""); }

    void setAccount(String server, String user, String pass, String exp) {
        sp.edit().putString("server", server).putString("user", user)
                .putString("pass", pass).putString("exp", exp).apply();
    }

    void setExpires(String exp) { sp.edit().putString("exp", exp).apply(); }

    void clearAccount() {
        sp.edit().remove("server").remove("user").remove("pass").remove("exp").apply();
    }

    // ---------------------------------------------------------------- preferencias
    static final String PIN_PADRAO = "0000";
    /** PIN do conteudo protegido: 0000 ate a pessoa trocar em Config (vazio = sempre oculto). */
    String pin() { return sp.getString("pin", PIN_PADRAO); }
    void setPin(String p) { sp.edit().putString("pin", p).apply(); }
    boolean liveHls() { return sp.getBoolean("liveHls", true); }
    void setLiveHls(boolean v) { sp.edit().putBoolean("liveHls", v).apply(); }
    /** Toca o proximo episodio sozinho ao terminar. */
    boolean autoNext() { return sp.getBoolean("autoNext", true); }
    void setAutoNext(boolean v) { sp.edit().putBoolean("autoNext", v).apply(); }

    /** Ultimo canal assistido (card "Ultimo canal" do Ao vivo). */
    Item lastLive() {
        String s = sp.getString("lastLive", "");
        if (s.isEmpty()) return null;
        try {
            return Item.fromJson(new JSONObject(s));
        } catch (JSONException e) {
            return null;
        }
    }

    void setLastLive(Item it) { sp.edit().putString("lastLive", it.toJson().toString()).apply(); }

    // ---------------------------------------------------------------- favoritos
    private JSONObject favs() {
        if (favs == null) favs = parse(sp.getString("favs", "{}"));
        return favs;
    }

    boolean isFav(Item it) { return favs().has(it.key()); }

    /** Retorna true se ficou favorito. */
    boolean toggleFav(Item it) {
        JSONObject f = favs();
        boolean now;
        if (f.has(it.key())) {
            f.remove(it.key());
            now = false;
        } else {
            try {
                f.put(it.key(), it.toJson().put("ts", System.currentTimeMillis()));
            } catch (JSONException ignored) { }
            now = true;
        }
        sp.edit().putString("favs", f.toString()).apply();
        return now;
    }

    /** Favoritos do tipo pedido (0 = todos), mais recentes primeiro. */
    List<Item> favList(int type) {
        List<JSONObject> raw = new ArrayList<>();
        JSONObject f = favs();
        for (Iterator<String> k = f.keys(); k.hasNext(); ) {
            JSONObject o = f.optJSONObject(k.next());
            if (o != null && (type == 0 || o.optInt("t") == type)) raw.add(o);
        }
        Collections.sort(raw, (a, b) -> Long.compare(b.optLong("ts"), a.optLong("ts")));
        List<Item> out = new ArrayList<>();
        for (JSONObject o : raw) out.add(Item.fromJson(o));
        return out;
    }

    // ---------------------------------------------------------------- progresso
    private JSONObject prog() {
        if (prog == null) prog = parse(sp.getString("prog", "{}"));
        return prog;
    }

    void saveProgress(Item it, long posMs, long durMs) {
        if (durMs <= 0 || it.type == Item.LIVE) return;
        JSONObject p = prog();
        try {
            p.put(it.key(), it.toJson().put("p", posMs).put("d", durMs).put("ts", System.currentTimeMillis()));
            // Limita o historico a 60 itens.
            if (p.length() > 60) {
                String oldest = null;
                long min = Long.MAX_VALUE;
                for (Iterator<String> k = p.keys(); k.hasNext(); ) {
                    String key = k.next();
                    long ts = p.optJSONObject(key) != null ? p.optJSONObject(key).optLong("ts") : 0;
                    if (ts < min) { min = ts; oldest = key; }
                }
                if (oldest != null) p.remove(oldest);
            }
        } catch (JSONException ignored) { }
        sp.edit().putString("prog", p.toString()).apply();
    }

    /** Posicao salva em ms (0 se nao tem ou se ja terminou). */
    long position(Item it) {
        JSONObject o = prog().optJSONObject(it.key());
        if (o == null) return 0;
        long p = o.optLong("p"), d = o.optLong("d");
        return finished(p, d) ? 0 : p;
    }

    /** 0..1 assistido. */
    float fraction(Item it) {
        JSONObject o = prog().optJSONObject(it.key());
        if (o == null || o.optLong("d") <= 0) return 0;
        return Math.min(1f, o.optLong("p") / (float) o.optLong("d"));
    }

    long duration(Item it) {
        JSONObject o = prog().optJSONObject(it.key());
        return o == null ? 0 : o.optLong("d");
    }

    private static boolean finished(long p, long d) {
        return d > 0 && p >= d * 0.92;
    }

    /** Continuar assistindo: nao terminados, mais recentes primeiro, 1 por serie. */
    List<Item> continueList() {
        List<JSONObject> raw = new ArrayList<>();
        JSONObject p = prog();
        for (Iterator<String> k = p.keys(); k.hasNext(); ) {
            JSONObject o = p.optJSONObject(k.next());
            if (o != null && !finished(o.optLong("p"), o.optLong("d")) && o.optLong("p") > 30_000) raw.add(o);
        }
        Collections.sort(raw, (a, b) -> Long.compare(b.optLong("ts"), a.optLong("ts")));
        List<Item> out = new ArrayList<>();
        List<String> series = new ArrayList<>();
        for (JSONObject o : raw) {
            Item it = Item.fromJson(o);
            if (it.type == Item.EPISODE) {
                if (series.contains(it.seriesId)) continue;
                series.add(it.seriesId);
            }
            out.add(it);
            if (out.size() >= 20) break;
        }
        return out;
    }

    /** Ultimo episodio visto de uma serie (para "Continuar"). */
    Item lastEpisode(String seriesId) {
        JSONObject best = null;
        JSONObject p = prog();
        for (Iterator<String> k = p.keys(); k.hasNext(); ) {
            JSONObject o = p.optJSONObject(k.next());
            if (o != null && o.optInt("t") == Item.EPISODE && seriesId.equals(o.optString("si"))
                    && (best == null || o.optLong("ts") > best.optLong("ts"))) best = o;
        }
        return best == null ? null : Item.fromJson(best);
    }

    private static JSONObject parse(String s) {
        try {
            return new JSONObject(s);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }
}
