package br.casa.cineus;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Detalhes de filme (assistir/continuar) ou serie (temporadas e episodios). */
public class DetailsActivity extends Activity {

    private Item item;
    private ImageView backdrop, poster;
    private TextView title, meta, plot;
    private LinearLayout buttons, seasonsRow;
    private RecyclerView episodes;
    private final Episodes epAd = new Episodes();
    private Xtream.SeriesInfo series;
    private int season = -1;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            item = Item.fromJson(new JSONObject(getIntent().getStringExtra("item")));
        } catch (Exception e) {
            finish();
            return;
        }
        Ui.orient(this, false);
        setContentView(buildUi());
        title.setText(item.name);
        App.I.img.load(poster, item.icon, dp(150), dp(225));
        if (item.type == Item.MOVIE) loadMovie();
        else loadSeries();
    }

    private int dp(float v) { return Ui.dp(this, v); }

    private int backW() { return phone ? dp(Ui.screenWidthDp(this)) : dp(560); }

    private boolean phone;

    private View buildUi() {
        phone = Ui.phone(this);
        FrameLayout root = new FrameLayout(this);
        // celular: fundo escuro uniforme (a imagem do topo se dissolve nele, sem emenda)
        if (phone) root.setBackgroundColor(0xFF0B0816);
        backdrop = new ImageView(this);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdrop.setAlpha(phone ? 0.35f : 0.45f);
        // celular: imagem no topo, atras do cartaz e do titulo
        root.addView(backdrop, phone ? new FrameLayout.LayoutParams(-1, dp(300), Gravity.TOP)
                : new FrameLayout.LayoutParams(dp(560), -1, Gravity.END));
        View fade = new View(this);
        fade.setBackgroundResource(phone ? R.drawable.detalhe_fade_celular : R.drawable.detalhe_fade);
        root.addView(fade, phone ? new FrameLayout.LayoutParams(-1, dp(300), Gravity.TOP) : new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(phone ? 16 : 36), dp(phone ? 20 : 26), dp(phone ? 16 : 36), 0);
        col.setClipChildren(false);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(phone ? Gravity.BOTTOM : Gravity.TOP);
        top.setClipChildren(false);
        poster = new ImageView(this);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        poster.setBackgroundResource(R.drawable.capa);
        poster.setClipToOutline(true);
        top.addView(poster, new LinearLayout.LayoutParams(dp(phone ? 110 : 130), dp(phone ? 165 : 195)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setClipChildren(false);
        title = Ui.text(this, "", phone ? 21 : 24, Ui.WHITE, true);
        title.setMaxLines(phone ? 3 : 2);
        info.addView(title);
        meta = Ui.text(this, "", phone ? 12.5f : 13, Ui.ACCENT, false);
        meta.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, -2);
        ml.topMargin = dp(8);
        info.addView(meta, ml);
        plot = Ui.text(this, "Carregando…", 13.5f, Ui.DIM, false);
        plot.setMaxLines(phone ? 4 : 5);
        plot.setLineSpacing(0, 1.15f);
        buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setClipChildren(false);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, -2, 1);
        il.setMarginStart(dp(phone ? 16 : 24));
        top.addView(info, il);
        col.addView(top);
        if (phone) {
            // celular: sinopse e botoes ocupam a largura toda, abaixo do cartaz
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2);
            pl.topMargin = dp(14);
            col.addView(plot, pl);
            HorizontalScrollView bs = new HorizontalScrollView(this);
            bs.setHorizontalScrollBarEnabled(false);
            bs.addView(buttons);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
            bl.topMargin = dp(14);
            col.addView(bs, bl);
        } else {
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(520), -2);
            pl.topMargin = dp(10);
            info.addView(plot, pl);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
            bl.topMargin = dp(16);
            info.addView(buttons, bl);
        }

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipChildren(false);
        seasonsRow = new LinearLayout(this);
        seasonsRow.setClipChildren(false);
        seasonsRow.setPadding(0, dp(4), 0, dp(4));
        hs.addView(seasonsRow);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = dp(16);
        col.addView(hs, hl);

        episodes = new RecyclerView(this);
        episodes.setLayoutManager(new LinearLayoutManager(this));
        episodes.setItemAnimator(null);
        episodes.setClipToPadding(false);
        episodes.setPadding(0, dp(4), 0, dp(20));
        episodes.setAdapter(epAd);
        col.addView(episodes, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        return root;
    }

    // ================================================================ filme

    private void loadMovie() {
        movieButtons();
        Xtream.async(() -> App.I.xt.vodSync(item.id), (v, e) -> {
            if (v == null) {
                plot.setText("");
                return;
            }
            plot.setText(v.plot.isEmpty() ? "Sem sinopse." : v.plot);
            meta.setText(join(v.year, nice(v.duration), v.genre, v.rating.isEmpty() ? "" : "★ " + v.rating));
            App.I.img.load(backdrop, v.backdrop.isEmpty() ? (v.cover.isEmpty() ? item.icon : v.cover) : v.backdrop, backW(), dp(480));
        });
    }

    private void movieButtons() {
        buttons.removeAllViews();
        long pos = App.I.store.position(item);
        TextView play = Ui.primary(Ui.button(this, pos > 0 ? "▶  Continuar  " + Ui.mmss(pos) : "▶  Assistir",
                v -> PlayerActivity.play(this, single(item), item, true)));
        addBtn(play);
        if (pos > 0) addBtn(Ui.button(this, "↺  Do início", v -> PlayerActivity.play(this, single(item), item, false)));
        addFav();
        play.requestFocus();
    }

    // ================================================================ serie

    private void loadSeries() {
        buttons.removeAllViews();
        addFav();
        Xtream.async(() -> App.I.xt.seriesSync(item.id), (s, e) -> {
            if (s == null) {
                plot.setText(e);
                return;
            }
            series = s;
            plot.setText(s.plot.isEmpty() ? "Sem sinopse." : s.plot);
            int eps = 0;
            for (List<Item> l : s.seasons.values()) eps += l.size();
            meta.setText(join(s.year, s.seasonOrder.size() + (s.seasonOrder.size() == 1 ? " temporada" : " temporadas"),
                    eps + " episódios", s.genre, s.rating.isEmpty() ? "" : "★ " + s.rating));
            App.I.img.load(backdrop, s.backdrop.isEmpty() ? item.icon : s.backdrop, backW(), dp(480));
            seriesButtons();
            seasonsRow.removeAllViews();
            for (int sn : s.seasonOrder) {
                TextView chip = Ui.button(this, "Temporada " + sn, v -> showSeason(sn, true));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.setMarginEnd(dp(8));
                seasonsRow.addView(chip, lp);
            }
            Item last = App.I.store.lastEpisode(item.id);
            showSeason(last != null && s.seasons.containsKey(last.season) ? last.season
                    : (s.seasonOrder.isEmpty() ? -1 : s.seasonOrder.get(0)), false);
        });
    }

    private void seriesButtons() {
        buttons.removeAllViews();
        Item last = App.I.store.lastEpisode(item.id);
        Item target = null;
        boolean resume = false;
        if (last != null) {
            List<Item> l = series.seasons.get(last.season);
            if (l != null) {
                for (int i = 0; i < l.size(); i++) {
                    if (l.get(i).id.equals(last.id)) {
                        if (App.I.store.position(l.get(i)) > 0) {
                            target = l.get(i);
                            resume = true;
                        } else if (i + 1 < l.size()) {
                            target = l.get(i + 1);
                        }
                    }
                }
            }
        }
        if (target == null && !series.seasonOrder.isEmpty()) {
            List<Item> first = series.seasons.get(series.seasonOrder.get(0));
            if (first != null && !first.isEmpty()) target = first.get(0);
        }
        if (target != null) {
            final Item t = target;
            final boolean r = resume;
            TextView play = Ui.primary(Ui.button(this, (r ? "▶  Continuar " : "▶  Assistir ") + "T" + t.season + "E" + t.episode,
                    v -> PlayerActivity.play(this, series.seasons.get(t.season), t, r)));
            addBtn(play);
            play.requestFocus();
        }
        addFav();
    }

    private void showSeason(int sn, boolean focus) {
        if (series == null || sn < 0) return;
        season = sn;
        for (int i = 0; i < seasonsRow.getChildCount(); i++) {
            seasonsRow.getChildAt(i).setSelected(series.seasonOrder.get(i) == sn);
        }
        List<Item> l = series.seasons.get(sn);
        epAd.set(l == null ? new ArrayList<>() : l);
        if (focus) episodes.post(() -> {
            View f = episodes.getLayoutManager().findViewByPosition(0);
            if (f != null) f.requestFocus();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Atualiza "Continuar" e as barrinhas de progresso ao voltar do player.
        if (item.type == Item.MOVIE && buttons.getChildCount() > 0) movieButtons();
        if (series != null) {
            seriesButtons();
            epAd.notifyDataSetChanged();
        }
    }

    // ================================================================ util

    private void addBtn(TextView b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginEnd(dp(10));
        buttons.addView(b, lp);
    }

    private void addFav() {
        boolean fav = App.I.store.isFav(item);
        addBtn(Ui.button(this, fav ? "★  Favorito" : "☆  Favoritar", v -> {
            boolean now = App.I.store.toggleFav(item);
            ((TextView) v).setText(now ? "★  Favorito" : "☆  Favoritar");
        }));
    }

    private static List<Item> single(Item it) {
        List<Item> l = new ArrayList<>();
        l.add(it);
        return l;
    }

    /** "01:40:53" -> "1h 40min"; "00:52:10" -> "52min". */
    private static String nice(String d) {
        if (d == null) return "";
        String[] p = d.trim().split(":");
        if (p.length < 2) return d;
        try {
            int h = p.length == 3 ? Integer.parseInt(p[0]) : 0;
            int m = Integer.parseInt(p[p.length == 3 ? 1 : 0]);
            if (h == 0 && m == 0) return "";
            return h > 0 ? h + "h " + m + "min" : m + "min";
        } catch (NumberFormatException e) {
            return d;
        }
    }

    private static String join(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.isEmpty()) continue;
            if (sb.length() > 0) sb.append("   ·   ");
            sb.append(p);
        }
        return sb.toString();
    }

    // ================================================================ lista de episodios

    private final class Episodes extends RecyclerView.Adapter<Episodes.H> {
        private final List<Item> items = new ArrayList<>();

        void set(List<Item> l) {
            items.clear();
            items.addAll(l);
            notifyDataSetChanged();
        }

        final class H extends RecyclerView.ViewHolder {
            final TextView name, info;
            H(LinearLayout row) {
                super(row);
                name = (TextView) row.getChildAt(0);
                info = (TextView) row.getChildAt(1);
            }
        }

        @Override public H onCreateViewHolder(ViewGroup p, int t) {
            LinearLayout row = new LinearLayout(DetailsActivity.this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.item_lista);
            row.setPadding(dp(14), dp(10), dp(14), dp(10));
            row.setFocusable(true);
            row.setClickable(true);
            row.addView(Ui.one(Ui.text(DetailsActivity.this, "", 14, Ui.WHITE, false)), new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(Ui.text(DetailsActivity.this, "", 12, Ui.DIM, false));
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(phone ? -1 : dp(640), -2);
            lp.bottomMargin = dp(2);
            row.setLayoutParams(lp);
            return new H(row);
        }

        @Override public void onBindViewHolder(H h, int pos) {
            Item ep = items.get(pos);
            String n = ep.name.isEmpty() || ep.name.equals(series.name) ? "Episódio " + ep.episode : ep.episode + ".  " + ep.name;
            h.name.setText(n);
            long p = App.I.store.position(ep);
            float f = App.I.store.fraction(ep);
            String info;
            if (f >= 0.92f) info = "✓ assistido";
            else if (p > 0) info = "▶ " + Ui.mmss(p);
            else info = ep.durationSec > 0 ? (ep.durationSec / 60) + " min" : "";
            h.info.setText(info);
            h.itemView.setOnClickListener(v -> PlayerActivity.play(DetailsActivity.this, items, ep, true));
        }

        @Override public int getItemCount() { return items.size(); }
    }
}
