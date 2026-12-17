package br.casa.cineus;

import org.json.JSONException;
import org.json.JSONObject;

/** Um filme, serie, canal ou episodio. Compacto: so o que as listas precisam. */
final class Item {
    static final int MOVIE = 1, SERIES = 2, LIVE = 3, EPISODE = 4;

    int type;
    String id = "";
    String name = "";
    String icon = "";
    String ext = "";
    String cat = "";
    long added;
    String rating = "";
    // Episodios
    String seriesId = "";
    String seriesName = "";
    int season;
    int episode;
    String plot = "";
    long durationSec;

    String key() {
        return type + ":" + id;
    }

    /** Titulo para exibir (episodio mostra serie + T/E). */
    String title() {
        if (type == EPISODE && !seriesName.isEmpty()) {
            return seriesName + " · T" + season + "E" + episode;
        }
        return name;
    }

    JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("t", type).put("i", id).put("n", name).put("c", icon).put("x", ext).put("g", cat);
            if (type == EPISODE) {
                o.put("si", seriesId).put("sn", seriesName).put("s", season).put("e", episode);
            }
        } catch (JSONException ignored) { }
        return o;
    }

    static Item fromJson(JSONObject o) {
        Item it = new Item();
        it.type = o.optInt("t");
        it.id = o.optString("i");
        it.name = o.optString("n");
        it.icon = o.optString("c");
        it.ext = o.optString("x");
        it.cat = o.optString("g");
        it.seriesId = o.optString("si");
        it.seriesName = o.optString("sn");
        it.season = o.optInt("s");
        it.episode = o.optInt("e");
        return it;
    }
}
