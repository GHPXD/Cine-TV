package br.casa.cineus;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Detalhes de filme (assistir/continuar) ou serie (temporadas e episodios). */
public class DetailsActivity extends Activity {

    private Item item;
    private ImageView backdrop, poster, favBtn;
    private TextView title, meta, plot, seasonChip, epTitle;
    private LinearLayout buttons, seasonsRow;
    private RecyclerView episodes;
    private final Episodes epAd = new Episodes();
    private Xtream.SeriesInfo series;
    private int season = -1;
    private boolean phone;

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
        title.setText(Ui.splitYear(item.name)[0]);
        if (poster != null) App.I.img.load(poster, item.icon, dp(130), dp(195));
        else App.I.img.load(backdrop, item.icon, backW(), backH());
        if (item.type == Item.MOVIE) loadMovie();
        else loadSeries();
    }

    private int dp(float v) { return Ui.dp(this, v); }

    private int backW() { return phone ? dp(Ui.screenWidthDp(this) - 32) : dp(560); }

    private int backH() { return phone ? backW() * 9 / 16 : dp(480); }

    private View buildUi() {
        phone = Ui.phone(this);
        title = Ui.text(this, "", phone ? 22 : 24, Ui.WHITE, true);
        title.setMaxLines(phone ? 3 : 2);
        meta = Ui.text(this, "", 13, Ui.DIM, false);
        meta.setLineSpacing(0, 1.2f);
        plot = Ui.text(this, "Carregando…", 13.5f, Ui.DIM, false);
        plot.setMaxLines(phone ? 4 : 5);
        plot.setLineSpacing(0, 1.15f);
        buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setClipChildren(false);
        favBtn = new ImageView(this);
        favBtn.setBackgroundResource(R.drawable.botao);
        favBtn.setPadding(dp(11), dp(11), dp(11), dp(11));
        favBtn.setFocusable(true);
        favBtn.setClickable(true);
        favBtn.setOnClickListener(v -> {
            boolean now = App.I.store.toggleFav(item);
            Ui.toast(this, now ? "Adicionado aos favoritos" : "Removido dos favoritos");
            paintFav();
        });
        Ui.zoom(favBtn, 1.06f);
        paintFav();

        episodes = new RecyclerView(this);
        episodes.setLayoutManager(new LinearLayoutManager(this));
        episodes.setItemAnimator(null);
        episodes.setClipToPadding(false);
        episodes.setAdapter(epAd);

        return phone ? buildPhone() : buildTv();
    }

    /** Celular: imagem no topo, texto e botoes embaixo, episodios em lista (tudo rola junto). */
    private View buildPhone() {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(8), dp(16), dp(24));
        sv.addView(col);
        ImageView back = Ui.iconButton(this, R.drawable.ic_voltar, v -> finish());
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(40), dp(40));
        bl.setMarginStart(dp(-8));
        col.addView(back, bl);

        FrameLayout img = new FrameLayout(this);
        img.setBackgroundResource(R.drawable.destaque);
        img.setClipToOutline(true);
        backdrop = new ImageView(this);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-1, backH());
        il.topMargin = dp(4);
        col.addView(img, il);

        col.addView(title, lp(-1, 16));
        col.addView(meta, lp(-1, 8));
        col.addView(plot, lp(-1, 12));
        col.addView(buttons, lp(-1, 16));

        LinearLayout eh = new LinearLayout(this);
        eh.setGravity(Gravity.CENTER_VERTICAL);
        epTitle = Ui.text(this, "Episódios", 16, Ui.WHITE, true);
        eh.addView(epTitle, new LinearLayout.LayoutParams(0, -2, 1));
        seasonChip = Ui.chip(this, "Temporada", 0, v -> pickSeason());
        android.graphics.drawable.Drawable d = getDrawable(R.drawable.ic_abrir);
        if (d != null) {
            d.setBounds(0, 0, dp(18), dp(18));
            seasonChip.setCompoundDrawablesRelative(null, null, d, null);
            seasonChip.setCompoundDrawablePadding(dp(4));
            seasonChip.setCompoundDrawableTintList(getColorStateList(R.color.texto_chip));
        }
        eh.addView(seasonChip);
        eh.setVisibility(View.GONE);
        col.addView(eh, lp(-1, 22));
        episodes.setNestedScrollingEnabled(false);
        col.addView(episodes, lp(-1, 8));
        return sv;
    }

    /** TV: cartaz e informacoes a esquerda, imagem larga atras, temporadas em botoes. */
    private View buildTv() {
        FrameLayout root = new FrameLayout(this);
        backdrop = new ImageView(this);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdrop.setAlpha(0.5f);
        root.addView(backdrop, new FrameLayout.LayoutParams(dp(560), -1, Gravity.END));
        View fade = new View(this);
        fade.setBackgroundResource(R.drawable.detalhe_fade);
        root.addView(fade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(36), dp(26), dp(36), 0);
        col.setClipChildren(false);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setClipChildren(false);
        poster = new ImageView(this);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        poster.setBackgroundResource(R.drawable.capa);
        poster.setClipToOutline(true);
        top.addView(poster, new LinearLayout.LayoutParams(dp(130), dp(195)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setClipChildren(false);
        info.addView(title);
        info.addView(meta, lp(-2, 8));
        info.addView(plot, lp(dp(520), 10));
        info.addView(buttons, lp(-2, 16));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, -2, 1);
        il.setMarginStart(dp(24));
        top.addView(info, il);
        col.addView(top);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipChildren(false);
        seasonsRow = new LinearLayout(this);
        seasonsRow.setClipChildren(false);
        seasonsRow.setPadding(0, dp(4), 0, dp(4));
        hs.addView(seasonsRow);
        col.addView(hs, lp(-1, 16));

        episodes.setPadding(0, dp(4), 0, dp(20));
        col.addView(episodes, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        return root;
    }

    private LinearLayout.LayoutParams lp(int w, int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(w, -2);
        l.topMargin = dp(top);
        return l;
    }

    private void paintFav() {
        boolean fav = App.I.store.isFav(item);
        favBtn.setImageResource(fav ? R.drawable.ic_check : R.drawable.ic_mais);
        favBtn.setImageTintList(ColorStateList.valueOf(fav ? Ui.ACCENT : Ui.WHITE));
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
            meta.setText(Pages.join(v.year, nice(v.duration), v.genre, v.rating.isEmpty() ? "" : "★ " + v.rating));
            String img = v.backdrop.isEmpty() ? (v.cover.isEmpty() ? item.icon : v.cover) : v.backdrop;
            App.I.img.load(backdrop, img, backW(), backH());
        });
    }

    private void movieButtons() {
        buttons.removeAllViews();
        long pos = App.I.store.position(item);
        TextView play = Ui.withIcon(Ui.primary(Ui.button(this, pos > 0 ? "Continuar  " + Ui.mmss(pos) : "Assistir",
                v -> PlayerActivity.play(this, single(item), item, true))), R.drawable.ic_play);
        addMain(play);
        if (pos > 0) {
            TextView again = Ui.button(this, "Do início", v -> PlayerActivity.play(this, single(item), item, false));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(phone ? 46 : 40));
            lp.setMarginStart(dp(10));
            again.setPadding(dp(14), 0, dp(14), 0);
            buttons.addView(again, lp);
        }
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
            meta.setText(Pages.join(s.year, s.seasonOrder.size() + (s.seasonOrder.size() == 1 ? " temporada" : " temporadas"),
                    eps + " episódios", s.genre, s.rating.isEmpty() ? "" : "★ " + s.rating));
            if (!s.backdrop.isEmpty()) App.I.img.load(backdrop, s.backdrop, backW(), backH());
            seriesButtons();
            if (seasonsRow != null) {
                seasonsRow.removeAllViews();
                for (int sn : s.seasonOrder) {
                    TextView chip = Ui.button(this, "Temporada " + sn, v -> showSeason(sn, true));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                    lp.setMarginEnd(dp(8));
                    seasonsRow.addView(chip, lp);
                }
            }
            if (seasonChip != null) ((View) seasonChip.getParent()).setVisibility(s.seasonOrder.isEmpty() ? View.GONE : View.VISIBLE);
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
            TextView play = Ui.withIcon(Ui.primary(Ui.button(this, (r ? "Continuar T" : "Assistir T") + t.season + " · E" + t.episode,
                    v -> PlayerActivity.play(this, series.seasons.get(t.season), t, r))), R.drawable.ic_play);
            addMain(play);
            play.requestFocus();
        }
        addFav();
    }

    private void pickSeason() {
        if (series == null || series.seasonOrder.isEmpty()) return;
        List<String> names = new ArrayList<>();
        int sel = 0;
        for (int i = 0; i < series.seasonOrder.size(); i++) {
            names.add("Temporada " + series.seasonOrder.get(i));
            if (series.seasonOrder.get(i) == season) sel = i;
        }
        Ui.choose(this, "Temporadas", names, sel, i -> showSeason(series.seasonOrder.get(i), false));
    }

    private void showSeason(int sn, boolean focus) {
        if (series == null || sn < 0) return;
        season = sn;
        if (seasonsRow != null) {
            for (int i = 0; i < seasonsRow.getChildCount(); i++) {
                seasonsRow.getChildAt(i).setSelected(series.seasonOrder.get(i) == sn);
            }
        }
        if (seasonChip != null) seasonChip.setText("Temporada " + sn);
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

    /** Botao principal: largo no celular. */
    private void addMain(TextView b) {
        LinearLayout.LayoutParams lp = phone ? new LinearLayout.LayoutParams(0, dp(46), 1) : new LinearLayout.LayoutParams(-2, dp(40));
        if (!phone) b.setPadding(dp(20), 0, dp(20), 0);
        buttons.addView(b, lp);
    }

    private void addFav() {
        if (favBtn.getParent() != null) ((ViewGroup) favBtn.getParent()).removeView(favBtn);
        int s = dp(phone ? 46 : 40);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
        if (buttons.getChildCount() > 0) lp.setMarginStart(dp(10));
        buttons.addView(favBtn, lp);
        paintFav();
    }

    private static List<Item> single(Item it) {
        List<Item> l = new ArrayList<>();
        l.add(it);
        return l;
    }

    /** "01:40:53" -> "1h 40min"; "00:52:10" -> "52min". */
    static String nice(String d) {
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

    // ================================================================ lista de episodios

    private final class Episodes extends RecyclerView.Adapter<Episodes.H> {
        private final List<Item> items = new ArrayList<>();

        void set(List<Item> l) {
            items.clear();
            items.addAll(l);
            notifyDataSetChanged();
        }

        final class H extends RecyclerView.ViewHolder {
            final TextView num, name, info;
            H(LinearLayout row, TextView num, TextView name, TextView info) {
                super(row);
                this.num = num;
                this.name = name;
                this.info = info;
            }
        }

        @Override public H onCreateViewHolder(ViewGroup p, int t) {
            DetailsActivity c = DetailsActivity.this;
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.linha);
            row.setPadding(dp(6), dp(8), dp(10), dp(8));
            row.setFocusable(true);
            row.setClickable(true);
            TextView num = Ui.text(c, "", 13, Ui.DIM, true);
            num.setGravity(Gravity.CENTER);
            num.setBackgroundResource(R.drawable.numero);
            row.addView(num, new LinearLayout.LayoutParams(dp(phone ? 56 : 44), dp(phone ? 40 : 34)));
            LinearLayout txt = new LinearLayout(c);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setPadding(dp(14), 0, dp(8), 0);
            TextView name = Ui.one(Ui.text(c, "", 14.5f, Ui.WHITE, true));
            txt.addView(name);
            TextView info = Ui.text(c, "", 12, Ui.DIM, false);
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-2, -2);
            il.topMargin = dp(4);
            txt.addView(info, il);
            row.addView(txt, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(Ui.icon(c, R.drawable.ic_play, Ui.ACCENT), new LinearLayout.LayoutParams(dp(22), dp(22)));
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(phone ? -1 : dp(640), -2);
            lp.bottomMargin = dp(2);
            row.setLayoutParams(lp);
            return new H(row, num, name, info);
        }

        @Override public void onBindViewHolder(H h, int pos) {
            Item ep = items.get(pos);
            h.num.setText(String.format(Locale.ROOT, "%02d", ep.episode));
            h.name.setText(ep.name.isEmpty() || ep.name.equals(series.name) ? "Episódio " + ep.episode : ep.name);
            long p = App.I.store.position(ep);
            float f = App.I.store.fraction(ep);
            String info;
            if (f >= 0.92f) info = "✓ Assistido";
            else if (p > 0) info = "Parou em " + Ui.mmss(p);
            else info = ep.durationSec > 0 ? (ep.durationSec / 60) + " min" : "";
            h.info.setText(info);
            h.info.setTextColor(p > 0 && f < 0.92f ? Ui.ACCENT : Ui.DIM);
            h.info.setVisibility(info.isEmpty() ? View.GONE : View.VISIBLE);
            h.itemView.setOnClickListener(v -> PlayerActivity.play(DetailsActivity.this, items, ep, true));
        }

        @Override public int getItemCount() { return items.size(); }
    }
}
