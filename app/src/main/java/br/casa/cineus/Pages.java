package br.casa.cineus;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** As paginas da tela principal. */
final class Pages {
    private Pages() { }

    private static final Locale BR = new Locale("pt", "BR");

    static Page create(MainActivity a, int i) {
        Page p;
        switch (i) {
            case MainActivity.INICIO: p = new Home(a); break;
            case MainActivity.FILMES: p = new Catalog(a, Item.MOVIE); break;
            case MainActivity.SERIES: p = new Catalog(a, Item.SERIES); break;
            case MainActivity.AO_VIVO: p = new Live(a); break;
            case MainActivity.BIBLIOTECA: p = new Library(a); break;
            case MainActivity.BUSCAR: p = new Search(a); break;
            default: p = new Config(a); break;
        }
        // monta a tela so depois do construtor (os campos da pagina ja estao prontos)
        p.root = p.build();
        return p;
    }

    /** "2.865 filmes". */
    static String count(int n, String one, String many) {
        return String.format(BR, "%,d", n) + " " + (n == 1 ? one : many);
    }

    static String join(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" · ");
            sb.append(p);
        }
        return sb.toString();
    }

    /** Linha extra das capas de "Continuar": "T2 · E4" ou "59 min restantes". */
    static String progressLine(Item it) {
        if (it.type == Item.EPISODE) return "T" + it.season + " · E" + it.episode;
        long d = App.I.store.duration(it), p = App.I.store.position(it);
        return d > 0 && p > 0 ? Ui.left(d - p) : "";
    }

    abstract static class Page {
        final MainActivity a;
        /** Celular (toque, em pe) em vez de TV (controle remoto, deitado). */
        final boolean phone;
        View root;

        Page(MainActivity a) {
            this.a = a;
            this.phone = Ui.phone(a);
        }

        /** Margem lateral das paginas. */
        int side() { return dp(phone ? 16 : 28); }

        /** Capa (largura, altura em dp) para caber 'cols' colunas na largura do celular. */
        int[] card(int cols, int usedDp) {
            int w = (Ui.screenWidthDp(a) - usedDp) / cols - 14;
            return new int[]{w, Math.round(w * 1.5f)};
        }

        abstract View build();
        void show() { }
        void hide() { }
        void resume() { }
        boolean back() { return false; }
        /** Ao voltar para o app: se o conteudo protegido foi trancado de novo, recarrega. */
        boolean relock() { return false; }
        /** Depois de liberar por PIN, abre a primeira categoria liberada. */
        boolean jumpToAdult;

        static int firstAdult(List<Xtream.Category> l) {
            for (int i = 0; i < l.size(); i++) if (l.get(i) != null && l.get(i).adult) return i;
            return -1;
        }
        /** "Baixo" vindo do menu: true se a pagina colocou o foco. */
        boolean enter() { return false; }
        /** Setas dentro da pagina: true se a pagina tratou. */
        boolean key(View focused, int dir) { return false; }

        int dp(float v) { return Ui.dp(a, v); }

        TextView pageTitle(String s) {
            TextView t = Ui.text(a, s, 24, Ui.WHITE, true);
            t.setPadding(0, dp(6), 0, dp(12));
            return t;
        }

        /** Foca a categoria aberta da lista lateral (rolando ate ela se preciso). */
        boolean focusSelected(RecyclerView list, Adapters.Texts ad) {
            if (ad.getItemCount() == 0) return false;
            focusAt(list, Math.max(0, Math.min(ad.selected, ad.getItemCount() - 1)), 0);
            return true;
        }

        /** Foca a linha p so depois que a lista terminou de se atualizar
         *  (focar uma linha velha faz o foco "fugir" quando ela e removida). */
        void focusAt(RecyclerView list, int p, int tries) {
            boolean busy = list.hasPendingAdapterUpdates() || list.isLayoutRequested();
            View v = busy ? null : list.getLayoutManager().findViewByPosition(p);
            if (v != null) {
                v.requestFocus();
                return;
            }
            if (tries == 0) list.scrollToPosition(p);
            if (tries < 10) list.postDelayed(() -> focusAt(list, p, tries + 1), 16);
        }

        /** Lista lateral + conteudo: esquerda sai do conteudo para a categoria aberta;
         *  direita na lista lateral nao "foge" quando o conteudo esta vazio. */
        boolean sideKey(View f, int dir, RecyclerView side, Adapters.Texts sideAd, RecyclerView body) {
            if (dir == View.FOCUS_UP && body.findContainingItemView(f) != null) {
                View n = f.focusSearch(dir);
                if (n == null || body.findContainingItemView(n) == null) {
                    a.focusTab();
                    return true;
                }
            }
            if (dir == View.FOCUS_LEFT && body.findContainingItemView(f) != null) {
                View n = f.focusSearch(dir);
                if (n == null || body.findContainingItemView(n) == null) return focusSelected(side, sideAd);
            }
            if (dir == View.FOCUS_RIGHT && side.findContainingItemView(f) != null) {
                RecyclerView.Adapter<?> b = body.getAdapter();
                if (b == null || b.getItemCount() == 0) return true;
                View first = body.getChildCount() > 0 ? body.getChildAt(0) : null;
                if (first != null) {
                    first.requestFocus();
                    return true;
                }
            }
            return false;
        }

        RecyclerView list(boolean horizontal) {
            RecyclerView r = new RecyclerView(a);
            r.setLayoutManager(new LinearLayoutManager(a, horizontal ? RecyclerView.HORIZONTAL : RecyclerView.VERTICAL, false));
            r.setItemAnimator(null);
            r.setClipToPadding(false);
            // listas em pe recortam no proprio espaco: ao rolar, nada passa por cima do titulo
            r.setClipChildren(horizontal);
            r.setOverScrollMode(View.OVER_SCROLL_NEVER);
            r.setHasFixedSize(true);
            return r;
        }

        RecyclerView grid(int span) {
            RecyclerView r = new RecyclerView(a);
            r.setLayoutManager(new GridLayoutManager(a, span));
            r.setItemAnimator(null);
            // recorta no proprio espaco (as capas nao sobem por cima do titulo);
            // a margem interna deixa espaco para a capa crescer no foco da TV
            r.setClipToPadding(false);
            r.setClipChildren(true);
            r.setOverScrollMode(View.OVER_SCROLL_NEVER);
            r.setHasFixedSize(true);
            r.setPadding(dp(phone ? 0 : 6), dp(6), dp(phone ? 0 : 6), dp(20));
            return r;
        }

        /** Lista lateral de categorias da TV ("Categorias" + itens). */
        LinearLayout sideColumn(String title, RecyclerView list) {
            LinearLayout c = new LinearLayout(a);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setClipChildren(false);
            TextView t = Ui.text(a, title, 14, Ui.WHITE, true);
            t.setPadding(dp(4), dp(4), 0, dp(10));
            c.addView(t);
            list.setPadding(0, 0, dp(6), dp(20));
            c.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
            return c;
        }

        /** Celular: chip "Categorias ▾". */
        TextView catChip(View.OnClickListener l) {
            TextView t = Ui.chip(a, "Categorias", 0, l);
            android.graphics.drawable.Drawable d = a.getDrawable(R.drawable.ic_abrir);
            if (d != null) {
                int s = dp(18);
                d.setBounds(0, 0, s, s);
                t.setCompoundDrawablesRelative(null, null, d, null);
                t.setCompoundDrawablePadding(dp(4));
                t.setCompoundDrawableTintList(a.getColorStateList(R.color.texto_chip));
            }
            return t;
        }

        /** Fileira de capas com titulo (e seta "ver todos" no celular). */
        final class Row {
            final LinearLayout box;
            final Adapters.Posters ad;

            Row(LinearLayout parent, String title, Runnable more, int w, int h, boolean fit, Adapters.OnItem click) {
                box = new LinearLayout(a);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setClipChildren(false);
                LinearLayout head = new LinearLayout(a);
                head.setGravity(Gravity.CENTER_VERTICAL);
                TextView t = Ui.text(a, title, phone ? 16 : 15, Ui.WHITE, true);
                head.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
                if (more != null && phone) {
                    ImageView m = Ui.iconButton(a, R.drawable.ic_seta, v -> more.run());
                    m.setImageTintList(ColorStateList.valueOf(Ui.ACCENT));
                    m.setPadding(dp(6), dp(6), dp(6), dp(6));
                    head.addView(m, new LinearLayout.LayoutParams(dp(32), dp(32)));
                    t.setOnClickListener(v -> more.run());
                }
                box.addView(head);
                RecyclerView r = list(true);
                r.setPadding(0, dp(6), dp(24), dp(4));
                ad = new Adapters.Posters(a, w, h, fit, click);
                r.setAdapter(ad);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = dp(2);
                box.addView(r, lp);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
                blp.topMargin = dp(16);
                parent.addView(box, blp);
                box.setVisibility(View.GONE);
            }

            void set(List<Item> l) {
                ad.set(l);
                box.setVisibility(l == null || l.isEmpty() ? View.GONE : View.VISIBLE);
            }
        }
    }

    /** Categorias de um tipo: [0] = Favoritos, depois as do servidor e o cadeado no fim (se houver adulto). */
    static final class Cats {
        final List<Xtream.Category> shown = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        boolean hasAdult, loaded, showingAdult;

        void fill(List<Xtream.Category> l) {
            loaded = true;
            showingAdult = App.adultUnlocked;
            shown.clear();
            labels.clear();
            hasAdult = false;
            labels.add("Favoritos");
            shown.add(null);
            for (Xtream.Category c : l) {
                if (c.adult && !App.adultUnlocked) {
                    hasAdult = true;
                    continue;
                }
                labels.add(c.name);
                shown.add(c);
            }
            if (hasAdult) {
                labels.add("🔒  Conteúdo protegido");
                shown.add(null);
            }
        }

        boolean isLock(int pos) { return hasAdult && pos == shown.size() - 1; }
        boolean stale() { return !loaded || App.adultUnlocked != showingAdult; }
    }

    // ================================================================ Inicio

    static final class Home extends Page {
        private LinearLayout col;
        private TextView heroLabel, heroTitle, heroMeta, heroPlot, heroBtn;
        private ImageView heroImg, favBtn;
        private Item heroItem, favItem;
        private boolean heroCont;
        private String heroKey = "", heroBack = "", heroInfo = "", heroText = "";
        private Row cont, movies, series;
        private boolean loadedRecent;
        private int heroW, heroH;

        Home(MainActivity a) { super(a); }

        @Override View build() {
            ScrollView sv = new ScrollView(a);
            sv.setVerticalScrollBarEnabled(false);
            sv.setClipChildren(false);
            sv.setSmoothScrollingEnabled(true);
            col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setClipChildren(false);
            col.setPadding(side(), dp(phone ? 4 : 14), side(), dp(28));
            sv.addView(col);

            heroLabel = Ui.text(a, "EM DESTAQUE", 11, Ui.ACCENT, true);
            heroLabel.setLetterSpacing(0.06f);
            heroTitle = Ui.text(a, "", phone ? 24 : 26, Ui.WHITE, true);
            heroTitle.setMaxLines(2);
            heroTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            heroMeta = Ui.one(Ui.text(a, "", 13, Ui.DIM, false));
            heroPlot = Ui.text(a, "", 12.5f, Ui.DIM, false);
            heroPlot.setMaxLines(phone ? 2 : 3);
            heroPlot.setEllipsize(android.text.TextUtils.TruncateAt.END);
            heroPlot.setLineSpacing(0, 1.15f);
            heroBtn = Ui.withIcon(Ui.primary(Ui.button(a, "Assistir", v -> heroAction())), R.drawable.ic_play);
            favBtn = new ImageView(a);
            favBtn.setImageResource(R.drawable.ic_mais);
            favBtn.setImageTintList(ColorStateList.valueOf(Ui.WHITE));
            favBtn.setBackgroundResource(R.drawable.botao);
            favBtn.setPadding(dp(11), dp(11), dp(11), dp(11));
            favBtn.setFocusable(true);
            favBtn.setClickable(true);
            favBtn.setOnClickListener(v -> toggleFav());
            Ui.zoom(favBtn, 1.06f);
            heroImg = new ImageView(a);
            heroImg.setScaleType(ImageView.ScaleType.CENTER_CROP);

            LinearLayout btns = new LinearLayout(a);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            btns.setClipChildren(false);
            int bh = dp(phone ? 46 : 40);

            if (phone) {
                // celular: imagem grande em cima e o texto embaixo
                heroW = dp(Ui.screenWidthDp(a) - 32);
                heroH = heroW * 9 / 16;
                FrameLayout img = new FrameLayout(a);
                img.setBackgroundResource(R.drawable.destaque);
                img.setClipToOutline(true);
                img.addView(heroImg, new FrameLayout.LayoutParams(-1, -1));
                col.addView(img, new LinearLayout.LayoutParams(-1, heroH));
                col.addView(heroLabel, margins(-2, 14));
                col.addView(heroTitle, margins(-1, 6));
                col.addView(heroMeta, margins(-1, 6));
                btns.addView(heroBtn, new LinearLayout.LayoutParams(0, bh, 1));
                LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(bh, bh);
                fl.setMarginStart(dp(10));
                btns.addView(favBtn, fl);
                col.addView(btns, margins(-1, 14));
            } else {
                // TV: texto a esquerda, imagem a direita
                LinearLayout hero = new LinearLayout(a);
                hero.setOrientation(LinearLayout.HORIZONTAL);
                hero.setClipChildren(false);
                LinearLayout txt = new LinearLayout(a);
                txt.setOrientation(LinearLayout.VERTICAL);
                txt.setGravity(Gravity.CENTER_VERTICAL);
                txt.setClipChildren(false);
                txt.setPadding(0, 0, dp(18), 0);
                txt.addView(heroLabel);
                txt.addView(heroTitle, margins(-1, 8));
                txt.addView(heroMeta, margins(-1, 6));
                txt.addView(heroPlot, margins(-1, 8));
                heroBtn.setPadding(dp(20), 0, dp(20), 0);
                btns.addView(heroBtn, new LinearLayout.LayoutParams(-2, bh));
                LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(bh, bh);
                fl.setMarginStart(dp(10));
                btns.addView(favBtn, fl);
                txt.addView(btns, margins(-1, 16));
                hero.addView(txt, new LinearLayout.LayoutParams(dp(290), -1));
                heroW = dp(Math.max(300, Ui.screenWidthDp(a) * 16 / 9 - 56 - 290));
                heroH = dp(220);
                FrameLayout img = new FrameLayout(a);
                img.setBackgroundResource(R.drawable.destaque);
                img.setClipToOutline(true);
                img.addView(heroImg, new FrameLayout.LayoutParams(-1, -1));
                View fade = new View(a);
                fade.setBackgroundResource(R.drawable.destaque_fade);
                img.addView(fade, new FrameLayout.LayoutParams(dp(90), -1, Gravity.START));
                hero.addView(img, new LinearLayout.LayoutParams(0, -1, 1));
                col.addView(hero, new LinearLayout.LayoutParams(-1, heroH));
            }

            int[] p = phone ? new int[]{104, 156} : new int[]{100, 150};
            cont = new Row(col, "Continuar assistindo", () -> a.showPage(MainActivity.BIBLIOTECA),
                    phone ? p[0] : 168, phone ? p[1] : 95, false, (it, i) -> PlayerActivity.resume(a, it));
            cont.ad.sub(Pages::progressLine).onChanged(this::resume);
            movies = new Row(col, "Novos filmes", () -> a.showPage(MainActivity.FILMES), p[0], p[1], false, (it, i) -> Ui.open(a, it, null));
            series = new Row(col, "Novas séries", () -> a.showPage(MainActivity.SERIES), p[0], p[1], false, (it, i) -> Ui.open(a, it, null));
            return sv;
        }

        private LinearLayout.LayoutParams margins(int w, int top) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, -2);
            lp.topMargin = dp(top);
            return lp;
        }

        private void heroAction() {
            if (heroItem == null) {
                a.goTo(MainActivity.FILMES);
            } else if (heroCont) {
                PlayerActivity.resume(a, heroItem);
            } else if (heroItem.type == Item.MOVIE) {
                List<Item> l = new ArrayList<>();
                l.add(heroItem);
                PlayerActivity.play(a, l, heroItem, true);
            } else {
                Ui.open(a, heroItem, null);
            }
        }

        private void toggleFav() {
            if (favItem == null) return;
            boolean now = App.I.store.toggleFav(favItem);
            Ui.toast(a, now ? "Adicionado aos favoritos" : "Removido dos favoritos");
            paintFav();
        }

        private void paintFav() {
            boolean fav = favItem != null && App.I.store.isFav(favItem);
            favBtn.setImageResource(fav ? R.drawable.ic_check : R.drawable.ic_mais);
            favBtn.setImageTintList(ColorStateList.valueOf(fav ? Ui.ACCENT : Ui.WHITE));
            favBtn.setVisibility(favItem == null ? View.INVISIBLE : View.VISIBLE);
        }

        @Override boolean enter() {
            heroBtn.requestFocus();
            return true;
        }

        @Override void show() {
            resume();
            if (!loadedRecent) loadRecent();
        }

        @Override void resume() {
            List<Item> c = App.I.store.continueList();
            cont.set(c);
            if (!c.isEmpty()) fill(c.get(0), true);
            else if (!movies.ad.items.isEmpty()) fill(movies.ad.items.get(0), false);
            else empty();
            movies.ad.notifyDataSetChanged();
            series.ad.notifyDataSetChanged();
        }

        private void empty() {
            heroItem = null;
            favItem = null;
            heroLabel.setText("BEM-VINDO");
            heroTitle.setText("Comece a assistir");
            heroMeta.setText("Filmes, séries e canais ao vivo em um só lugar.");
            heroBtn.setText("Explorar filmes");
            paintFav();
        }

        /** Preenche o destaque; busca imagem larga, ano, genero e sinopse uma vez por titulo. */
        private void fill(Item it, boolean continuing) {
            heroItem = it;
            heroCont = continuing;
            heroLabel.setText(continuing ? "CONTINUE DE ONDE PAROU" : "EM DESTAQUE");
            heroTitle.setText(it.type == Item.EPISODE && !it.seriesName.isEmpty() ? it.seriesName : Ui.splitYear(it.name)[0]);
            heroBtn.setText(continuing ? "Continuar" : "Assistir");
            if (it.type != Item.EPISODE) favItem = it;
            String key = it.key();
            if (!key.equals(heroKey)) {
                heroKey = key;
                heroBack = "";
                heroInfo = "";
                heroText = "";
                if (it.type == Item.EPISODE) favItem = null;
                App.I.img.load(heroImg, it.icon, heroW, heroH);
                loadDetails(it);
            } else if (!heroBack.isEmpty()) {
                App.I.img.load(heroImg, heroBack, heroW, heroH);
            }
            applyMeta();
            paintFav();
        }

        private void applyMeta() {
            Item it = heroItem;
            if (it == null) return;
            String ep = it.type == Item.EPISODE ? "T" + it.season + " · E" + it.episode : "";
            long d = App.I.store.duration(it), p = App.I.store.position(it);
            String left = heroCont && d > 0 && p > 0 ? Ui.left(d - p) : "";
            heroMeta.setText(join(heroInfo, ep, left));
            heroPlot.setText(heroText);
            heroPlot.setVisibility(heroText.isEmpty() ? View.GONE : View.VISIBLE);
        }

        private void loadDetails(Item it) {
            final String key = it.key();
            if (it.type == Item.MOVIE) {
                Xtream.async(() -> App.I.xt.vodSync(it.id), (v, e) -> {
                    if (v == null || !key.equals(heroKey)) return;
                    heroBack = v.backdrop;
                    heroInfo = join(v.year, v.genre);
                    heroText = v.plot;
                    if (!heroBack.isEmpty()) App.I.img.load(heroImg, heroBack, heroW, heroH);
                    applyMeta();
                });
            } else if (it.type == Item.EPISODE && !it.seriesId.isEmpty()) {
                Xtream.async(() -> App.I.xt.seriesSync(it.seriesId), (s, e) -> {
                    if (s == null || !key.equals(heroKey)) return;
                    heroBack = s.backdrop;
                    heroInfo = join(s.year, s.genre);
                    heroText = s.plot;
                    Item sr = new Item();
                    sr.type = Item.SERIES;
                    sr.id = it.seriesId;
                    sr.name = it.seriesName;
                    sr.icon = s.cover;
                    favItem = sr;
                    if (!heroBack.isEmpty()) App.I.img.load(heroImg, heroBack, heroW, heroH);
                    applyMeta();
                    paintFav();
                });
            }
        }

        private void loadRecent() {
            loadedRecent = true;
            Xtream.async(() -> App.I.xt.recentSync(Item.MOVIE, 24), (l, e) -> {
                if (l != null) {
                    movies.set(l);
                    if (heroItem == null && !l.isEmpty()) fill(l.get(0), false);
                } else {
                    loadedRecent = false;
                }
            });
            Xtream.async(() -> App.I.xt.recentSync(Item.SERIES, 24), (l, e) -> {
                if (l != null) series.set(l);
            });
        }
    }

    // ================================================================ Filmes / Series

    /**
     * Celular: uma fileira por categoria (rola para o lado com todos os titulos); tocar no nome abre a grade.
     * TV: categorias na lateral e grade ao lado.
     */
    static final class Catalog extends Page {
        private final int type;
        private final Cats cats = new Cats();
        private Adapters.Texts catAd;
        private Adapters.Posters gridAd;
        private RecyclerView catList, grid;
        private TextView header, status, catChip, favChip;
        private int loadingPos = -1, sel = -1, sort;
        private Runnable pending;
        private List<Item> raw = new ArrayList<>();
        // celular: fileiras
        private RecyclerView rows;
        private Rows rowsAd;
        private View gridBox;
        private final List<Integer> rowPos = new ArrayList<>();
        private final java.util.Map<String, List<Item>> lists = new java.util.HashMap<>();
        private final RecyclerView.RecycledViewPool pool = new RecyclerView.RecycledViewPool();

        Catalog(MainActivity a, int type) {
            super(a);
            this.type = type;
        }

        private String one() { return type == Item.MOVIE ? "filme" : "série"; }
        private String many() { return type == Item.MOVIE ? "filmes" : "séries"; }

        @Override View build() {
            LinearLayout content = new LinearLayout(a);
            content.setOrientation(LinearLayout.VERTICAL);
            header = Ui.one(Ui.text(a, "", phone ? 17 : 18, Ui.WHITE, true));
            status = Ui.text(a, "Carregando categorias…", 12.5f, Ui.DIM, false);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
            slp.topMargin = dp(5);
            int[] c = phone ? card(3, 32) : new int[]{100, 150};
            grid = grid(phone ? 3 : 5);
            gridAd = new Adapters.Posters(a, c[0], c[1], false, (it, p) -> Ui.open(a, it, null));
            gridAd.onChanged(() -> { if (sel == 0) loadCat(0); });
            grid.setAdapter(gridAd);
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, -1);
            glp.topMargin = dp(4);

            if (!phone) {
                content.addView(header);
                content.addView(status, slp);
                content.addView(grid, glp);
                LinearLayout row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(side(), dp(14), dp(20), 0);
                catAd = new Adapters.Texts(a, this::clickCat, this::focusCat);
                catList = list(false);
                catList.setAdapter(catAd);
                row.addView(sideColumn("Categorias", catList), new LinearLayout.LayoutParams(dp(180), -1));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, -1, 1);
                rlp.setMarginStart(dp(16));
                row.addView(content, rlp);
                return row;
            }

            // celular: titulo, chips e, embaixo, as fileiras (ou a grade de uma categoria)
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(side(), dp(4), side(), 0);
            col.addView(pageTitle(type == Item.MOVIE ? "Filmes" : "Séries"));
            LinearLayout chips = new LinearLayout(a);
            chips.setGravity(Gravity.CENTER_VERTICAL);
            catChip = catChip(v -> pickCat());
            chips.addView(catChip);
            favChip = Ui.chip(a, "Favoritos", R.drawable.ic_biblioteca, v -> {
                if (cats.loaded) openGrid(0);
            });
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-2, -2);
            fl.setMarginStart(dp(8));
            chips.addView(favChip, fl);
            chips.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1));
            chips.addView(Ui.iconButton(a, R.drawable.ic_ordenar, v -> cycleSort()), new LinearLayout.LayoutParams(dp(40), dp(40)));
            col.addView(chips);
            View line = new View(a);
            line.setBackgroundColor(Ui.LINE);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, 1);
            ll.setMargins(0, dp(12), 0, 0);
            col.addView(line, ll);

            FrameLayout body = new FrameLayout(a);
            rows = list(false);
            rows.setPadding(0, dp(4), 0, dp(20));
            rows.setItemViewCacheSize(4);
            rowsAd = new Rows();
            rows.setAdapter(rowsAd);
            body.addView(rows, new FrameLayout.LayoutParams(-1, -1));
            TextView empty = status;
            empty.setPadding(0, dp(14), 0, 0);

            // grade de uma categoria (abre por cima das fileiras)
            LinearLayout gb = new LinearLayout(a);
            gb.setOrientation(LinearLayout.VERTICAL);
            gb.setBackgroundColor(Ui.BG);
            LinearLayout gh = new LinearLayout(a);
            gh.setGravity(Gravity.CENTER_VERTICAL);
            gh.setPadding(0, dp(8), 0, 0);
            ImageView back = Ui.iconButton(a, R.drawable.ic_voltar, v -> closeGrid());
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(36), dp(36));
            bl.setMarginStart(dp(-8));
            gh.addView(back, bl);
            LinearLayout ht = new LinearLayout(a);
            ht.setOrientation(LinearLayout.VERTICAL);
            ht.setPadding(dp(6), 0, 0, 0);
            ht.addView(header);
            TextView gs = Ui.text(a, "", 12.5f, Ui.DIM, false);
            ht.addView(gs, slp);
            gh.addView(ht, new LinearLayout.LayoutParams(0, -2, 1));
            gb.addView(gh);
            gb.addView(grid, glp);
            gb.setVisibility(View.GONE);
            body.addView(gb, new FrameLayout.LayoutParams(-1, -1));
            gridBox = gb;
            gridStatus = gs;
            col.addView(empty);
            col.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
            return col;
        }

        private TextView gridStatus;

        /** Texto de estado: na TV fica sobre a grade; no celular, o da grade aberta. */
        private void setStatus(String s) {
            if (phone) gridStatus.setText(s);
            else status.setText(s);
        }

        @Override void show() {
            if (cats.stale()) loadCats();
        }

        private void loadCats() {
            Xtream.async(() -> App.I.xt.categoriesSync(type), (l, e) -> {
                if (l == null) {
                    status.setText(e + (phone ? "  (toque em Categorias para tentar de novo)" : "  (aperte OK numa categoria para tentar de novo)"));
                    status.setVisibility(View.VISIBLE);
                    return;
                }
                cats.fill(l);
                int adult = jumpToAdult ? firstAdult(cats.shown) : -1;
                jumpToAdult = false;
                if (phone) {
                    status.setVisibility(View.GONE);
                    lists.clear();
                    buildRows();
                    catChip.setActivated(true);
                    if (adult >= 0) openGrid(adult);
                    return;
                }
                catAd.set(cats.labels);
                boolean favEmpty = App.I.store.favList(type).isEmpty();
                int first = favEmpty && cats.shown.size() > 1 ? 1 : 0;
                loadCat(adult >= 0 ? adult : first);
                if (adult >= 0) focusSelected(catList, catAd);
            });
        }

        /** Celular: Favoritos (se houver) e cada categoria do servidor viram uma fileira. */
        private void buildRows() {
            rowPos.clear();
            for (int i = 0; i < cats.shown.size(); i++) {
                if (cats.isLock(i)) continue;
                if (i == 0 && App.I.store.favList(type).isEmpty()) continue;
                rowPos.add(i);
            }
            rowsAd.notifyDataSetChanged();
        }

        private void openGrid(int pos) {
            gridBox.setVisibility(View.VISIBLE);
            favChip.setActivated(pos == 0);
            catChip.setActivated(pos != 0);
            loadCat(pos);
        }

        private void closeGrid() {
            gridBox.setVisibility(View.GONE);
            favChip.setActivated(false);
            catChip.setActivated(true);
            sel = -1;
            buildRows();
        }

        /** Celular: lista de categorias num dialogo. */
        private void pickCat() {
            if (!cats.loaded) {
                loadCats();
                return;
            }
            Ui.choose(a, "Categorias", cats.labels, sel, this::clickCat);
        }

        private void focusCat(int pos) {
            if (pending != null) catList.removeCallbacks(pending);
            if (cats.isLock(pos)) return;
            pending = () -> loadCat(pos);
            catList.postDelayed(pending, 350);
        }

        private void clickCat(int pos) {
            if (!cats.loaded) {
                loadCats();
                return;
            }
            if (cats.isLock(pos)) {
                Ui.unlockAdult(a, () -> {
                    // o item do cadeado some: segura o foco no menu e depois vai para a 1a categoria liberada
                    a.focusTab();
                    jumpToAdult = true;
                    loadCats();
                });
                return;
            }
            if (phone) {
                openGrid(pos);
                return;
            }
            if (pending != null) catList.removeCallbacks(pending);
            if (sel != pos) loadCat(pos);
            grid.post(() -> {
                View first = grid.getLayoutManager().findViewByPosition(0);
                if (first != null) first.requestFocus();
            });
        }

        private void loadCat(int pos) {
            if (pos < 0 || pos >= cats.shown.size()) return;
            sel = pos;
            if (catAd != null) catAd.select(pos);
            loadingPos = pos;
            Xtream.Category c = cats.shown.get(pos);
            header.setText(c == null ? "Favoritos" : c.name);
            if (c == null) {
                List<Item> f = App.I.store.favList(type);
                raw = f;
                gridAd.set(f);
                setStatus(f.isEmpty() ? (phone ? "Toque no + de um título (ou segure a capa) para favoritar."
                        : "Segure OK numa capa para favoritar.") : count(f.size(), one(), many()));
                return;
            }
            List<Item> cached = lists.get(c.id);
            if (cached != null) {
                showGrid(cached);
                return;
            }
            setStatus("Carregando…");
            gridAd.set(null);
            Xtream.async(() -> App.I.xt.itemsSync(type, c.id), (l, e) -> {
                if (loadingPos != pos) return;
                if (l == null) {
                    setStatus(e);
                    return;
                }
                if (phone) lists.put(c.id, l);
                showGrid(l);
            });
        }

        private void showGrid(List<Item> l) {
            raw = l;
            gridAd.set(sorted(l));
            setStatus(l.isEmpty() ? "Nada nesta categoria." : count(l.size(), one(), many()));
            grid.scrollToPosition(0);
        }

        /** Ordem: do servidor, mais recentes ou A-Z. */
        private List<Item> sorted(List<Item> l) {
            if (sort == 0) return l;
            List<Item> s = new ArrayList<>(l);
            if (sort == 1) Collections.sort(s, (x, y) -> Long.compare(y.added, x.added));
            else Collections.sort(s, (x, y) -> Search.norm(x.name).compareTo(Search.norm(y.name)));
            return s;
        }

        private void cycleSort() {
            sort = (sort + 1) % 3;
            Ui.toast(a, sort == 0 ? "Ordem do servidor" : sort == 1 ? "Mais recentes primeiro" : "Ordem alfabética (A–Z)");
            gridAd.set(sorted(raw));
            grid.scrollToPosition(0);
            if (rowsAd != null) rowsAd.notifyDataSetChanged();
        }

        @Override void resume() {
            gridAd.notifyDataSetChanged();
            if (rowsAd != null && cats.loaded && gridBox.getVisibility() != View.VISIBLE) buildRows();
        }

        @Override boolean enter() { return catList != null && focusSelected(catList, catAd); }

        @Override boolean key(View f, int dir) { return catList != null && sideKey(f, dir, catList, catAd, grid); }

        @Override boolean relock() {
            if (!(cats.loaded && cats.showingAdult && !App.adultUnlocked)) return false;
            gridAd.set(null);
            if (gridBox != null) gridBox.setVisibility(View.GONE);
            loadCats();
            return true;
        }

        @Override boolean back() {
            if (gridBox != null && gridBox.getVisibility() == View.VISIBLE) {
                closeGrid();
                return true;
            }
            View f = a.getCurrentFocus();
            if (catList != null && f != null && grid.findContainingItemView(f) != null) {
                View s = catList.getLayoutManager().findViewByPosition(Math.max(0, catAd.selected));
                if (s != null) {
                    s.requestFocus();
                    return true;
                }
            }
            return false;
        }

        /** Celular: as fileiras (nome da categoria + capas rolando de lado). Cada uma carrega quando aparece. */
        private final class Rows extends RecyclerView.Adapter<Rows.H> {
            final class H extends RecyclerView.ViewHolder {
                final TextView title, info;
                final RecyclerView list;
                final Adapters.Posters ad;
                String key = "";

                H(LinearLayout box, TextView title, TextView info, RecyclerView list, Adapters.Posters ad) {
                    super(box);
                    this.title = title;
                    this.info = info;
                    this.list = list;
                    this.ad = ad;
                }
            }

            @Override public H onCreateViewHolder(android.view.ViewGroup p, int t) {
                LinearLayout box = new LinearLayout(a);
                box.setOrientation(LinearLayout.VERTICAL);
                LinearLayout head = new LinearLayout(a);
                head.setGravity(Gravity.CENTER_VERTICAL);
                head.setClickable(true);
                head.setBackgroundResource(R.drawable.linha);
                head.setPadding(0, dp(6), 0, dp(6));
                LinearLayout tx = new LinearLayout(a);
                tx.setOrientation(LinearLayout.VERTICAL);
                TextView title = Ui.one(Ui.text(a, "", 16, Ui.WHITE, true));
                tx.addView(title);
                TextView info = Ui.text(a, "", 12, Ui.DIM, false);
                LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-2, -2);
                il.topMargin = dp(3);
                tx.addView(info, il);
                head.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
                ImageView more = Ui.icon(a, R.drawable.ic_seta, Ui.ACCENT);
                head.addView(more, new LinearLayout.LayoutParams(dp(24), dp(24)));
                box.addView(head, new LinearLayout.LayoutParams(-1, -2));
                RecyclerView r = list(true);
                r.setPadding(0, dp(4), dp(24), dp(2));
                r.setRecycledViewPool(pool);
                ((LinearLayoutManager) r.getLayoutManager()).setInitialPrefetchItemCount(4);
                Adapters.Posters ad = new Adapters.Posters(a, 104, 156, false, (it, i) -> Ui.open(a, it, null));
                r.setAdapter(ad);
                box.addView(r, new LinearLayout.LayoutParams(-1, -2));
                RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(-1, -2);
                lp.topMargin = dp(14);
                box.setLayoutParams(lp);
                H h = new H(box, title, info, r, ad);
                head.setOnClickListener(v -> {
                    int i = h.getBindingAdapterPosition();
                    if (i >= 0 && i < rowPos.size()) openGrid(rowPos.get(i));
                });
                return h;
            }

            @Override public void onBindViewHolder(H h, int i) {
                int pos = rowPos.get(i);
                Xtream.Category c = cats.shown.get(pos);
                String key = c == null ? "★" : c.id;
                boolean same = key.equals(h.key);
                h.key = key;
                h.title.setText(c == null ? "Favoritos" : c.name);
                List<Item> l = c == null ? App.I.store.favList(type) : lists.get(key);
                if (l != null) {
                    fill(h, l, same);
                    return;
                }
                h.info.setText("Carregando…");
                h.ad.set(null);
                show(h, true);
                Xtream.async(() -> App.I.xt.itemsSync(type, c.id), (r, e) -> {
                    if (r != null) lists.put(key, r);
                    if (!key.equals(h.key)) return;
                    if (r == null) h.info.setText(e);
                    else fill(h, r, false);
                });
            }

            private void fill(H h, List<Item> l, boolean keepScroll) {
                show(h, !l.isEmpty());
                h.info.setText(count(l.size(), one(), many()));
                h.ad.set(sorted(l));
                if (!keepScroll) h.list.scrollToPosition(0);
            }

            /** Categoria vazia: a fileira some. */
            private void show(H h, boolean on) {
                RecyclerView.LayoutParams lp = (RecyclerView.LayoutParams) h.itemView.getLayoutParams();
                int want = on ? -2 : 0;
                if (lp.height != want) {
                    lp.height = want;
                    h.itemView.setLayoutParams(lp);
                }
                h.itemView.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
            }

            @Override public int getItemCount() { return rowPos.size(); }
        }
    }

    // ================================================================ Ao vivo

    static final class Live extends Page {
        private static final Pattern EPG = Pattern.compile("^(\\d{1,2}):(\\d{2})–(\\d{1,2}):(\\d{2})\\s+(.*)$");
        private final Cats cats = new Cats();
        private Adapters.Texts catAd;
        private Adapters.Channels chAd;
        private RecyclerView catList, chans;
        private TextView header, status, name, now, next, catChip, favChip, lastName;
        private ImageView logo, lastLogo;
        private ProgressBar nowBar;
        private View lastCard;
        private int loadingPos = -1, sel = -1;
        private Runnable pending, pendingEpg;
        private Item focused;

        Live(MainActivity a) { super(a); }

        @Override View build() {
            LinearLayout mid = new LinearLayout(a);
            mid.setOrientation(LinearLayout.VERTICAL);
            header = Ui.one(Ui.text(a, "", phone ? 17 : 15, Ui.WHITE, true));
            mid.addView(header);
            status = Ui.text(a, "Carregando…", 12.5f, Ui.DIM, false);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
            sl.topMargin = dp(5);
            mid.addView(status, sl);
            chans = list(false);
            chans.setPadding(0, dp(8), dp(phone ? 0 : 4), dp(20));
            chAd = new Adapters.Channels(a, (it, p) -> PlayerActivity.play(a, chAd.items, it, false), this::focusChannel);
            chAd.onChanged(() -> { if (sel == 0) loadCat(0); });
            chans.setAdapter(chAd);
            mid.addView(chans, new LinearLayout.LayoutParams(-1, 0, 1));

            if (phone) {
                LinearLayout col = new LinearLayout(a);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(side(), dp(4), side(), 0);
                col.addView(pageTitle("Ao vivo"));
                col.addView(lastCard());
                LinearLayout chips = new LinearLayout(a);
                chips.setGravity(Gravity.CENTER_VERTICAL);
                catChip = catChip(v -> pickCat());
                chips.addView(catChip);
                favChip = Ui.chip(a, "Favoritos", R.drawable.ic_biblioteca, v -> {
                    if (cats.loaded) loadCat(0);
                });
                LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-2, -2);
                fl.setMarginStart(dp(8));
                chips.addView(favChip, fl);
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
                cl.topMargin = dp(14);
                cl.bottomMargin = dp(14);
                col.addView(chips, cl);
                col.addView(mid, new LinearLayout.LayoutParams(-1, 0, 1));
                return col;
            }

            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(side(), dp(14), side(), 0);
            catAd = new Adapters.Texts(a, this::clickCat, this::focusCat);
            catList = list(false);
            catList.setAdapter(catAd);
            row.addView(sideColumn("Categorias", catList), new LinearLayout.LayoutParams(dp(170), -1));
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, -1, 1);
            mlp.setMarginStart(dp(18));
            row.addView(mid, mlp);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(260), -1);
            ilp.setMarginStart(dp(18));
            row.addView(panel(), ilp);
            return row;
        }

        /** TV: painel do canal em foco (logo, programacao atual, tela cheia). */
        private View panel() {
            LinearLayout info = new LinearLayout(a);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(0, dp(2), 0, dp(20));
            FrameLayout lbox = new FrameLayout(a);
            lbox.setBackgroundResource(R.drawable.cartao);
            logo = new ImageView(a);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            lbox.addView(logo, new FrameLayout.LayoutParams(dp(150), dp(84), Gravity.CENTER));
            info.addView(lbox, new LinearLayout.LayoutParams(-1, dp(146)));
            TextView live = Ui.text(a, "●  AO VIVO", 10.5f, Ui.ACCENT, true);
            live.setLetterSpacing(0.06f);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
            ll.topMargin = dp(12);
            info.addView(live, ll);
            name = Ui.one(Ui.text(a, "", 18, Ui.WHITE, true));
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
            nl.topMargin = dp(6);
            info.addView(name, nl);
            now = Ui.one(Ui.text(a, "Programação atual", 12.5f, Ui.DIM, false));
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2);
            wl.topMargin = dp(8);
            info.addView(now, wl);
            nowBar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            nowBar.setMax(1000);
            nowBar.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
            nowBar.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF3A3934));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(4));
            bl.topMargin = dp(8);
            info.addView(nowBar, bl);
            next = Ui.one(Ui.text(a, "", 12, Ui.DIM, false));
            LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams(-1, -2);
            xl.topMargin = dp(8);
            info.addView(next, xl);
            info.addView(new View(a), new LinearLayout.LayoutParams(1, 0, 1));
            TextView full = Ui.withIcon(Ui.primary(Ui.button(a, "Tela cheia", v -> {
                if (focused != null) PlayerActivity.play(a, chAd.items, focused, false);
            })), R.drawable.ic_play);
            info.addView(full, new LinearLayout.LayoutParams(-1, dp(40)));
            return info;
        }

        /** Celular: cartao do ultimo canal assistido. */
        private View lastCard() {
            LinearLayout c = new LinearLayout(a);
            c.setOrientation(LinearLayout.HORIZONTAL);
            c.setGravity(Gravity.CENTER_VERTICAL);
            c.setBackgroundResource(R.drawable.cartao);
            c.setPadding(dp(12), dp(12), dp(14), dp(12));
            c.setClickable(true);
            FrameLayout lbox = new FrameLayout(a);
            lbox.setBackgroundResource(R.drawable.numero);
            lastLogo = new ImageView(a);
            lastLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            lbox.addView(lastLogo, new FrameLayout.LayoutParams(dp(76), dp(44), Gravity.CENTER));
            c.addView(lbox, new LinearLayout.LayoutParams(dp(96), dp(60)));
            LinearLayout t = new LinearLayout(a);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setPadding(dp(14), 0, dp(8), 0);
            TextView l = Ui.text(a, "●  ÚLTIMO CANAL", 10.5f, Ui.ACCENT, true);
            l.setLetterSpacing(0.06f);
            t.addView(l);
            lastName = Ui.one(Ui.text(a, "", 16, Ui.WHITE, true));
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
            nl.topMargin = dp(6);
            t.addView(lastName, nl);
            TextView s = Ui.text(a, "Continuar assistindo", 12.5f, Ui.DIM, false);
            LinearLayout.LayoutParams snl = new LinearLayout.LayoutParams(-2, -2);
            snl.topMargin = dp(4);
            t.addView(s, snl);
            c.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            c.addView(Ui.icon(a, R.drawable.ic_play, Ui.ACCENT), new LinearLayout.LayoutParams(dp(26), dp(26)));
            c.setOnClickListener(v -> {
                Item it = App.I.store.lastLive();
                if (it == null) return;
                List<Item> l2 = chAd.items.contains(it) ? chAd.items : Collections.singletonList(it);
                PlayerActivity.play(a, l2, it, false);
            });
            lastCard = c;
            return c;
        }

        private void showLast() {
            if (lastCard == null) return;
            Item it = App.I.store.lastLive();
            lastCard.setVisibility(it == null ? View.GONE : View.VISIBLE);
            if (it == null) return;
            lastName.setText(it.name);
            App.I.img.load(lastLogo, it.icon, dp(76), dp(44));
        }

        @Override void show() {
            showLast();
            if (cats.stale()) loadCats();
        }

        @Override void resume() { showLast(); }

        private void loadCats() {
            Xtream.async(() -> App.I.xt.categoriesSync(Item.LIVE), (l, e) -> {
                if (l == null) {
                    status.setText(e);
                    return;
                }
                cats.fill(l);
                if (catAd != null) catAd.set(cats.labels);
                int adult = jumpToAdult ? firstAdult(cats.shown) : -1;
                jumpToAdult = false;
                loadCat(adult >= 0 ? adult : App.I.store.favList(Item.LIVE).isEmpty() && cats.shown.size() > 1 ? 1 : 0);
                if (adult >= 0 && catList != null) focusSelected(catList, catAd);
            });
        }

        private void pickCat() {
            if (!cats.loaded) {
                loadCats();
                return;
            }
            Ui.choose(a, "Categorias", cats.labels, sel, this::clickCat);
        }

        private void focusCat(int pos) {
            if (pending != null) catList.removeCallbacks(pending);
            if (cats.isLock(pos)) return;
            pending = () -> loadCat(pos);
            catList.postDelayed(pending, 350);
        }

        private void clickCat(int pos) {
            if (!cats.loaded) {
                loadCats();
                return;
            }
            if (cats.isLock(pos)) {
                Ui.unlockAdult(a, () -> {
                    a.focusTab();
                    jumpToAdult = true;
                    loadCats();
                });
                return;
            }
            if (sel != pos) loadCat(pos);
            if (!phone) chans.post(() -> {
                View first = chans.getLayoutManager().findViewByPosition(0);
                if (first != null) first.requestFocus();
            });
        }

        private void loadCat(int pos) {
            if (pos < 0 || pos >= cats.shown.size()) return;
            sel = pos;
            if (catAd != null) catAd.select(pos);
            if (phone) {
                favChip.setActivated(pos == 0);
                catChip.setActivated(pos != 0);
            }
            loadingPos = pos;
            Xtream.Category c = cats.shown.get(pos);
            header.setText(c == null ? "Canais favoritos" : c.name);
            if (c == null) {
                List<Item> f = App.I.store.favList(Item.LIVE);
                chAd.set(f);
                status.setText(f.isEmpty() ? (phone ? "Segure um canal para favoritar." : "Segure OK num canal para favoritar.")
                        : count(f.size(), "canal", "canais"));
                return;
            }
            status.setText("Carregando…");
            chAd.set(null);
            Xtream.async(() -> App.I.xt.itemsSync(Item.LIVE, c.id), (l, e) -> {
                if (loadingPos != pos) return;
                if (l == null) {
                    status.setText(e);
                    return;
                }
                chAd.set(l);
                chans.scrollToPosition(0);
                status.setText(count(l.size(), "canal disponível", "canais disponíveis"));
            });
        }

        private void focusChannel(Item it, int pos) {
            focused = it;
            if (name == null) return; // celular: sem painel
            name.setText(it.name);
            App.I.img.load(logo, it.icon, dp(150), dp(84));
            now.setText("Programação atual");
            nowBar.setProgress(0);
            next.setText("");
            if (pendingEpg != null) chans.removeCallbacks(pendingEpg);
            pendingEpg = () -> Xtream.async(() -> App.I.xt.epgSync(it.id), (r, e) -> {
                if (focused != it || r == null) return;
                if (r[0].isEmpty()) {
                    now.setText("Sem programação disponível");
                    return;
                }
                Matcher m = EPG.matcher(r[0]);
                if (m.matches()) {
                    now.setText(m.group(5));
                    nowBar.setProgress(progress(m));
                } else {
                    now.setText(r[0]);
                }
                Matcher n = EPG.matcher(r[1]);
                next.setText(r[1].isEmpty() ? "" : "A seguir: " + (n.matches() ? n.group(1) + ":" + n.group(2) + "  " + n.group(5) : r[1]));
            });
            chans.postDelayed(pendingEpg, 450);
        }

        /** Quanto do programa atual ja passou (0..1000), pelo horario de inicio e fim. */
        private static int progress(Matcher m) {
            int s = Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
            int e = Integer.parseInt(m.group(3)) * 60 + Integer.parseInt(m.group(4));
            Calendar c = Calendar.getInstance();
            int now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
            if (e <= s) e += 24 * 60;
            if (now < s) now += 24 * 60;
            return Math.max(0, Math.min(1000, (now - s) * 1000 / Math.max(1, e - s)));
        }

        @Override boolean enter() { return catList != null && focusSelected(catList, catAd); }

        @Override boolean key(View f, int dir) { return catList != null && sideKey(f, dir, catList, catAd, chans); }

        @Override boolean relock() {
            if (!(cats.loaded && cats.showingAdult && !App.adultUnlocked)) return false;
            chAd.set(null);
            loadCats();
            return true;
        }

        @Override boolean back() {
            View f = a.getCurrentFocus();
            if (catList != null && f != null && chans.findContainingItemView(f) != null) {
                View s = catList.getLayoutManager().findViewByPosition(Math.max(0, catAd.selected));
                if (s != null) {
                    s.requestFocus();
                    return true;
                }
            }
            return false;
        }
    }

    // ================================================================ Biblioteca

    static final class Library extends Page {
        private Row cont, movies, series, live;
        private TextView empty;

        Library(MainActivity a) { super(a); }

        @Override View build() {
            ScrollView sv = new ScrollView(a);
            sv.setVerticalScrollBarEnabled(false);
            sv.setClipChildren(false);
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setClipChildren(false);
            col.setPadding(side(), dp(phone ? 4 : 14), side(), dp(28));
            sv.addView(col);
            if (phone) col.addView(pageTitle("Biblioteca"));
            empty = Ui.text(a, phone ? "Sua biblioteca está vazia.\nToque no + de um título (ou segure a capa) para favoritar."
                    : "Sua biblioteca está vazia.\nSegure OK numa capa para favoritar.", 14, Ui.DIM, false);
            empty.setLineSpacing(0, 1.3f);
            col.addView(empty);
            int[] p = phone ? new int[]{104, 156} : new int[]{100, 150};
            cont = new Row(col, "Continuar assistindo", null, phone ? p[0] : 168, phone ? p[1] : 95, false,
                    (it, i) -> PlayerActivity.resume(a, it));
            cont.ad.sub(Pages::progressLine);
            movies = new Row(col, "Filmes favoritos", null, p[0], p[1], false, (it, i) -> Ui.open(a, it, null));
            series = new Row(col, "Séries favoritas", null, p[0], p[1], false, (it, i) -> Ui.open(a, it, null));
            live = new Row(col, "Canais favoritos", null, 120, 68, true, (it, i) -> PlayerActivity.play(a, this.live.ad.items, it, false));
            movies.ad.onChanged(this::resume);
            series.ad.onChanged(this::resume);
            live.ad.onChanged(this::resume);
            return sv;
        }

        @Override void show() { resume(); }

        @Override void resume() {
            cont.set(App.I.store.continueList());
            movies.set(App.I.store.favList(Item.MOVIE));
            series.set(App.I.store.favList(Item.SERIES));
            live.set(App.I.store.favList(Item.LIVE));
            boolean none = cont.ad.items.isEmpty() && movies.ad.items.isEmpty() && series.ad.items.isEmpty() && live.ad.items.isEmpty();
            empty.setVisibility(none ? View.VISIBLE : View.GONE);
        }

        @Override boolean enter() {
            for (Row r : new Row[]{cont, movies, series, live}) {
                if (r.box.getVisibility() == View.VISIBLE) {
                    RecyclerView l = (RecyclerView) r.box.getChildAt(1);
                    View v = l.getChildAt(0);
                    if (v != null) {
                        v.requestFocus();
                        return true;
                    }
                }
            }
            return false;
        }
    }

    // ================================================================ Busca

    static final class Search extends Page {
        private static final String[] FILTERS = {"Todos", "Filmes", "Séries", "Canais"};
        private EditText box;
        private TextView query, status;
        private Row rMovies, rSeries, rLive;
        private View sections;
        private RecyclerView gridView;
        private Adapters.Posters gridAd;
        private final TextView[] chips = new TextView[4];
        private Runnable pending;
        private List<Item> movies, series, live;
        private List<Item> resMovies = new ArrayList<>(), resSeries = new ArrayList<>(), resLive = new ArrayList<>();
        private int seq, filter;
        private String text = "";
        private View firstKey;

        Search(MainActivity a) { super(a); }

        @Override View build() {
            // Resultados: secoes (Filmes, Series, Canais)
            ScrollView sv = new ScrollView(a);
            sv.setVerticalScrollBarEnabled(false);
            sv.setClipChildren(false);
            LinearLayout res = new LinearLayout(a);
            res.setOrientation(LinearLayout.VERTICAL);
            res.setClipChildren(false);
            res.setPadding(0, 0, 0, dp(24));
            sv.addView(res);
            int[] p = phone ? new int[]{104, 156} : new int[]{92, 138};
            rMovies = new Row(res, "Filmes", () -> setFilter(1), p[0], p[1], false, (it, i) -> Ui.open(a, it, null));
            rSeries = new Row(res, "Séries", () -> setFilter(2), p[0], p[1], false, (it, i) -> Ui.open(a, it, null));
            rLive = new Row(res, "Canais", () -> setFilter(3), 120, 68, true, (it, i) -> PlayerActivity.play(a, rLive.ad.items, it, false));
            sections = sv;

            if (!phone) {
                // TV: teclado na tela a esquerda e resultados a direita
                LinearLayout row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(side(), dp(14), dp(20), 0);
                row.setClipChildren(false);
                row.addView(keyboard(), new LinearLayout.LayoutParams(dp(270), -1));
                LinearLayout right = new LinearLayout(a);
                right.setOrientation(LinearLayout.VERTICAL);
                right.setClipChildren(false);
                status = Ui.text(a, "Use o teclado para buscar filmes, séries e canais.", 12.5f, Ui.DIM, false);
                right.addView(status);
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -1);
                sl.topMargin = dp(-8);
                right.addView(sv, sl);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -1, 1);
                rl.setMarginStart(dp(24));
                row.addView(right, rl);
                return row;
            }

            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(8), dp(10), side(), 0);
            col.setClipChildren(false);
            col.addView(Ui.backHeader(a, "Buscar", () -> a.showPage(MainActivity.INICIO)));
            LinearLayout inner = new LinearLayout(a);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setClipChildren(false);
            inner.setPadding(dp(8), 0, 0, 0);
            col.addView(inner, new LinearLayout.LayoutParams(-1, 0, 1));

            FrameLayout field = new FrameLayout(a);
            box = new EditText(a);
            box.setHint("Buscar filmes, séries e canais");
            box.setHintTextColor(Ui.DIM);
            box.setTextColor(Ui.WHITE);
            box.setTextSize(15);
            box.setSingleLine(true);
            box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            box.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            box.setOnEditorActionListener((v, id, ev) -> {
                // tecla "buscar": fecha o teclado e busca na hora
                hideKeyboard();
                if (pending != null) box.removeCallbacks(pending);
                run(box.getText().toString());
                return true;
            });
            box.setBackgroundResource(R.drawable.campo);
            box.setPadding(dp(44), dp(12), dp(44), dp(12));
            box.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int i, int c, int a2) { }
                @Override public void onTextChanged(CharSequence s, int i, int b, int c) { }
                @Override public void afterTextChanged(Editable s) {
                    if (pending != null) box.removeCallbacks(pending);
                    pending = () -> run(s.toString());
                    box.postDelayed(pending, 450);
                }
            });
            field.addView(box, new FrameLayout.LayoutParams(-1, -2));
            ImageView si = Ui.icon(a, R.drawable.ic_busca, Ui.ACCENT);
            FrameLayout.LayoutParams sil = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.START | Gravity.CENTER_VERTICAL);
            sil.setMarginStart(dp(14));
            field.addView(si, sil);
            ImageView clear = Ui.iconButton(a, R.drawable.ic_fechar, v -> box.setText(""));
            clear.setImageTintList(ColorStateList.valueOf(Ui.DIM));
            FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.END | Gravity.CENTER_VERTICAL);
            cl.setMarginEnd(dp(6));
            field.addView(clear, cl);
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2);
            fl.topMargin = dp(8);
            inner.addView(field, fl);

            HorizontalScrollView hs = new HorizontalScrollView(a);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout cr = new LinearLayout(a);
            for (int i = 0; i < FILTERS.length; i++) {
                final int idx = i;
                chips[i] = Ui.chip(a, FILTERS[i], 0, v -> setFilter(idx));
                chips[i].setMinWidth(dp(68));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.setMarginEnd(dp(8));
                cr.addView(chips[i], lp);
            }
            chips[0].setActivated(true);
            hs.addView(cr);
            LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
            hl.topMargin = dp(14);
            inner.addView(hs, hl);

            status = Ui.text(a, "Digite pelo menos 2 letras.", 13, Ui.DIM, false);
            LinearLayout.LayoutParams stl = new LinearLayout.LayoutParams(-2, -2);
            stl.topMargin = dp(14);
            inner.addView(status, stl);

            FrameLayout body = new FrameLayout(a);
            body.setClipChildren(false);
            body.addView(sv, new FrameLayout.LayoutParams(-1, -1));
            int[] c = card(3, 32);
            gridView = grid(3);
            gridAd = new Adapters.Posters(a, c[0], c[1], false, (it, i) -> {
                if (it.type == Item.LIVE) PlayerActivity.play(a, gridAd.items, it, false);
                else Ui.open(a, it, null);
            });
            gridView.setAdapter(gridAd);
            gridView.setVisibility(View.GONE);
            body.addView(gridView, new FrameLayout.LayoutParams(-1, -1));
            inner.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
            return col;
        }

        /** Teclado da TV: letras, numeros, espaco, apagar e limpar. */
        private View keyboard() {
            LinearLayout k = new LinearLayout(a);
            k.setOrientation(LinearLayout.VERTICAL);
            k.setClipChildren(false);
            LinearLayout field = new LinearLayout(a);
            field.setGravity(Gravity.CENTER_VERTICAL);
            field.setBackgroundResource(R.drawable.campo);
            field.setPadding(dp(12), dp(9), dp(12), dp(9));
            field.addView(Ui.icon(a, R.drawable.ic_busca, Ui.ACCENT), new LinearLayout.LayoutParams(dp(18), dp(18)));
            query = Ui.one(Ui.text(a, "", 15, Ui.WHITE, false));
            query.setHint("Buscar");
            query.setHintTextColor(Ui.DIM);
            LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(0, -2, 1);
            ql.setMarginStart(dp(10));
            field.addView(query, ql);
            k.addView(field, new LinearLayout.LayoutParams(-1, -2));
            String keys = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
            LinearLayout line = null;
            for (int i = 0; i < keys.length(); i++) {
                if (i % 6 == 0) {
                    line = new LinearLayout(a);
                    line.setClipChildren(false);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(36));
                    lp.topMargin = dp(i == 0 ? 10 : 5);
                    k.addView(line, lp);
                }
                String s = String.valueOf(keys.charAt(i));
                TextView b = key(s, v -> type(s.toLowerCase(Locale.ROOT)));
                if (i == 0) firstKey = b;
                line.addView(b, keyLp(1));
            }
            LinearLayout last = new LinearLayout(a);
            last.setClipChildren(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(36));
            lp.topMargin = dp(5);
            k.addView(last, lp);
            last.addView(key("Espaço", v -> type(" ")), keyLp(3));
            TextView del = key("", v -> {
                if (!text.isEmpty()) setText(text.substring(0, text.length() - 1));
            });
            Ui.withIcon(del, R.drawable.ic_apagar);
            del.setPadding(dp(14), 0, 0, 0);
            last.addView(del, keyLp(1.5f));
            last.addView(key("Limpar", v -> setText("")), keyLp(1.5f));
            return k;
        }

        private TextView key(String s, View.OnClickListener l) {
            TextView b = Ui.button(a, s, l);
            b.setTextSize(13);
            b.setPadding(0, 0, 0, 0);
            return b;
        }

        private LinearLayout.LayoutParams keyLp(float w) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, w);
            lp.setMargins(dp(2.5f), 0, dp(2.5f), 0);
            return lp;
        }

        private void type(String s) {
            if (text.length() < 40) setText(text + s);
        }

        private void setText(String s) {
            text = s;
            query.setText(s);
            if (pending != null) query.removeCallbacks(pending);
            pending = () -> run(text);
            query.postDelayed(pending, 500);
        }

        private void hideKeyboard() {
            InputMethodManager im = (InputMethodManager) a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (im != null && box != null) im.hideSoftInputFromWindow(box.getWindowToken(), 0);
        }

        private void setFilter(int f) {
            filter = f;
            for (int i = 0; i < chips.length; i++) if (chips[i] != null) chips[i].setActivated(i == f);
            if (!phone) return;
            List<Item> l = f == 1 ? resMovies : f == 2 ? resSeries : f == 3 ? resLive : null;
            sections.setVisibility(l == null ? View.VISIBLE : View.GONE);
            gridView.setVisibility(l == null ? View.GONE : View.VISIBLE);
            if (l != null) {
                gridAd.set(l);
                gridView.scrollToPosition(0);
            }
        }

        @Override void show() {
            // celular: ja abre com o teclado pronto para digitar
            if (box != null && box.getText().length() == 0) {
                box.requestFocus();
                box.postDelayed(() -> {
                    InputMethodManager im = (InputMethodManager) a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
                    if (im != null) im.showSoftInput(box, InputMethodManager.SHOW_IMPLICIT);
                }, 150);
            }
        }

        @Override boolean enter() {
            if (firstKey != null) firstKey.requestFocus();
            else box.requestFocus();
            return true;
        }

        @Override boolean back() {
            if (phone) {
                hideKeyboard();
                return false;
            }
            return false;
        }

        private boolean searchedUnlocked;

        @Override boolean relock() {
            if (!(searchedUnlocked && !App.adultUnlocked)) return false;
            searchedUnlocked = false;
            if (box != null) box.setText("");
            else setText("");
            return true;
        }

        @Override void hide() {
            // Libera os catalogos completos da memoria ao sair da busca.
            movies = series = live = null;
            hideKeyboard();
        }

        private void run(String q) {
            final String nq = norm(q);
            final int my = ++seq;
            if (App.adultUnlocked) searchedUnlocked = true;
            if (nq.length() < 2) {
                resMovies = new ArrayList<>();
                resSeries = new ArrayList<>();
                resLive = new ArrayList<>();
                rMovies.set(null);
                rSeries.set(null);
                rLive.set(null);
                if (gridAd != null) gridAd.set(null);
                status.setText(phone ? "Digite pelo menos 2 letras." : "Use o teclado para buscar filmes, séries e canais.");
                return;
            }
            if (movies == null) status.setText("Preparando a busca (só demora na primeira vez)…");
            else status.setText("Buscando…");
            Xtream.async(() -> {
                Xtream x = App.I.xt;
                if (movies == null) {
                    x.categoriesSync(Item.MOVIE);
                    x.categoriesSync(Item.SERIES);
                    x.categoriesSync(Item.LIVE);
                    movies = x.itemsSync(Item.MOVIE, null);
                    series = x.itemsSync(Item.SERIES, null);
                    live = x.itemsSync(Item.LIVE, null);
                }
                List<List<Item>> r = new ArrayList<>();
                Set<String> seen = new HashSet<>();
                List<Item> m = new ArrayList<>(), s = new ArrayList<>(), ch = new ArrayList<>();
                match(movies, nq, m, 60, seen);
                match(series, nq, s, 60, seen);
                match(live, nq, ch, 30, null);
                r.add(m);
                r.add(s);
                r.add(ch);
                return r;
            }, (r, e) -> {
                if (my != seq) return;
                if (r == null) {
                    status.setText(e);
                    return;
                }
                resMovies = r.get(0);
                resSeries = r.get(1);
                resLive = r.get(2);
                rMovies.set(resMovies);
                rSeries.set(resSeries);
                rLive.set(resLive);
                int n = resMovies.size() + resSeries.size() + resLive.size();
                status.setText(n == 0 ? "Nada encontrado para “" + q.trim() + "”." : "Resultados para “" + q.trim() + "”");
                setFilter(filter);
            });
        }

        private static void match(List<Item> src, String q, List<Item> out, int max, Set<String> seen) {
            if (src == null) return;
            Xtream x = App.I.xt;
            for (Item it : src) {
                if (out.size() >= max) return;
                if (!App.adultUnlocked && x.isAdult(it)) continue;
                if (!norm(it.name).contains(q)) continue;
                if (seen != null && !seen.add(Xtream.dupKey(it))) continue;
                out.add(it);
            }
        }

        static String norm(String s) {
            String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
            return n.toLowerCase(Locale.ROOT).trim();
        }
    }

    // ================================================================ Configuracoes

    static final class Config extends Page {
        /** Uma linha de configuracao: icone, nome, valor (atualizavel) e acao. */
        private static final class Opt {
            final int icon;
            final String title;
            final Supplier<String> sub, value;
            final Runnable action;

            Opt(int icon, String title, Supplier<String> sub, Supplier<String> value, Runnable action) {
                this.icon = icon;
                this.title = title;
                this.sub = sub;
                this.value = value;
                this.action = action;
            }
        }

        private static final class Section {
            final String name, desc;
            final int icon;
            final List<Opt> opts = new ArrayList<>();

            Section(String name, int icon, String desc) {
                this.name = name;
                this.icon = icon;
                this.desc = desc;
            }
        }

        private final List<Section> sections = new ArrayList<>();
        private final List<Runnable> refreshers = new ArrayList<>();
        private LinearLayout sideBox, panel;
        private TextView panelTitle, panelDesc;
        private int open = -1;

        Config(MainActivity a) { super(a); }

        private void define() {
            Store s = App.I.store;
            Section conta = new Section("Conta", R.drawable.ic_conta, "Dados da sua assinatura.");
            conta.opts.add(new Opt(R.drawable.ic_conta, "Minha conta", () -> s.user() + " · " + host(s.server()), () -> "", null));
            conta.opts.add(new Opt(R.drawable.ic_info, "Validade do acesso", null,
                    () -> s.expires().isEmpty() ? "—" : s.expires(), null));
            Section cat = new Section("Catálogo", R.drawable.ic_filmes, "Filmes, séries e canais do servidor.");
            cat.opts.add(new Opt(R.drawable.ic_atualizar, "Atualizar catálogo", () -> "Filmes, séries e canais", () -> "", () -> {
                App.I.xt.clearCache();
                Ui.toast(a, "Catálogo será recarregado do servidor.");
                a.recreate();
            }));
            Section rep = new Section("Reprodução", R.drawable.ic_play, "Personalize sua experiência de cinema.");
            rep.opts.add(new Opt(R.drawable.ic_aovivo, "Formato ao vivo", () -> "HLS costuma abrir mais rápido",
                    () -> s.liveHls() ? "HLS" : "TS", () -> s.setLiveHls(!s.liveHls())));
            rep.opts.add(new Opt(R.drawable.ic_proximo, "Próximo episódio", () -> "Toca o seguinte sozinho ao terminar",
                    () -> s.autoNext() ? "Ativado" : "Desativado", () -> s.setAutoNext(!s.autoNext())));
            Section seg = new Section("Segurança", R.drawable.ic_cadeado, "Conteúdo protegido por PIN.");
            seg.opts.add(new Opt(R.drawable.ic_cadeado, "Controle parental", () -> "PIN do conteúdo protegido",
                    () -> s.pin().isEmpty() ? "Desligado" : s.pin().equals(Store.PIN_PADRAO) ? "Padrão 0000" : "Personalizado",
                    this::changePin));
            Section sobre = new Section("Sobre", R.drawable.ic_info, "Versão do app e sessão.");
            sobre.opts.add(new Opt(R.drawable.ic_info, "Sobre o " + Ui.APP, () -> "Para TV e celular", () -> "Versão " + Ui.VERSAO, null));
            sobre.opts.add(new Opt(R.drawable.ic_sair, "Sair da conta", () -> "Favoritos e progresso ficam salvos", () -> "", this::logout));
            sections.add(conta);
            sections.add(cat);
            sections.add(rep);
            sections.add(seg);
            sections.add(sobre);
        }

        private static String host(String server) {
            return server.replaceFirst("^https?://", "");
        }

        @Override View build() {
            define();
            if (phone) return buildPhone();
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(side(), dp(14), side(), 0);
            sideBox = new LinearLayout(a);
            sideBox.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < sections.size(); i++) {
                final int idx = i;
                Section sc = sections.get(i);
                TextView t = Ui.text(a, sc.name, 13.5f, Ui.WHITE, false);
                t.setBackgroundResource(R.drawable.item_lista);
                t.setTextColor(a.getColorStateList(R.color.texto_lista));
                t.setPadding(dp(12), dp(10), dp(12), dp(10));
                t.setFocusable(true);
                t.setClickable(true);
                Ui.withIcon(t, sc.icon, false);
                t.setOnFocusChangeListener((v, has) -> { if (has) openSection(idx); });
                t.setOnClickListener(v -> focusFirstOpt());
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.bottomMargin = dp(3);
                sideBox.addView(t, lp);
            }
            row.addView(sideBox, new LinearLayout.LayoutParams(dp(190), -2));
            ScrollView sv = new ScrollView(a);
            sv.setVerticalScrollBarEnabled(false);
            sv.setClipChildren(false);
            LinearLayout right = new LinearLayout(a);
            right.setOrientation(LinearLayout.VERTICAL);
            right.setClipChildren(false);
            right.setPadding(dp(4), 0, dp(4), dp(20));
            panelTitle = Ui.text(a, "", 20, Ui.WHITE, true);
            right.addView(panelTitle);
            panelDesc = Ui.text(a, "", 12.5f, Ui.DIM, false);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
            dl.topMargin = dp(6);
            dl.bottomMargin = dp(12);
            right.addView(panelDesc, dl);
            panel = new LinearLayout(a);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setClipChildren(false);
            right.addView(panel, new LinearLayout.LayoutParams(-1, -2));
            sv.addView(right);
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -1, 1);
            rl.setMarginStart(dp(26));
            row.addView(sv, rl);
            openSection(0);
            return row;
        }

        private void openSection(int i) {
            if (open == i) return;
            open = i;
            for (int k = 0; k < sideBox.getChildCount(); k++) sideBox.getChildAt(k).setActivated(k == i);
            Section sc = sections.get(i);
            panelTitle.setText(sc.name);
            panelDesc.setText(sc.desc);
            panel.removeAllViews();
            refreshers.clear();
            for (int k = 0; k < sc.opts.size(); k++) {
                if (k > 0) panel.addView(divider());
                panel.addView(optRow(sc.opts.get(k)));
            }
        }

        private void focusFirstOpt() {
            for (int k = 0; k < panel.getChildCount(); k++) {
                View v = panel.getChildAt(k);
                if (v.isFocusable()) {
                    v.requestFocus();
                    return;
                }
            }
        }

        private View buildPhone() {
            ScrollView sv = new ScrollView(a);
            sv.setVerticalScrollBarEnabled(false);
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(8), dp(10), side(), dp(28));
            sv.addView(col);
            col.addView(Ui.backHeader(a, "Configurações", () -> a.showPage(MainActivity.INICIO)));
            LinearLayout inner = new LinearLayout(a);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(dp(8), 0, 0, 0);
            col.addView(inner);

            // cartao da conta
            Store s = App.I.store;
            LinearLayout acc = new LinearLayout(a);
            acc.setOrientation(LinearLayout.VERTICAL);
            acc.setBackgroundResource(R.drawable.cartao);
            acc.setPadding(dp(16), dp(16), dp(16), dp(14));
            LinearLayout top = new LinearLayout(a);
            top.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout av = new FrameLayout(a);
            av.setBackgroundResource(R.drawable.numero);
            av.addView(Ui.icon(a, R.drawable.ic_conta, Ui.ACCENT), new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
            top.addView(av, new LinearLayout.LayoutParams(dp(46), dp(46)));
            LinearLayout t = new LinearLayout(a);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setPadding(dp(14), 0, 0, 0);
            t.addView(Ui.text(a, "Minha conta", 16, Ui.WHITE, true));
            TextView u = Ui.one(Ui.text(a, s.user() + " · " + host(s.server()), 12.5f, Ui.DIM, false));
            LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-1, -2);
            ul.topMargin = dp(5);
            t.addView(u, ul);
            TextView on = Ui.text(a, "●  Conta ativa", 12, Ui.ACCENT, false);
            LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-2, -2);
            ol.topMargin = dp(5);
            t.addView(on, ol);
            top.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            acc.addView(top);
            View d = divider();
            ((LinearLayout.LayoutParams) d.getLayoutParams()).setMargins(0, dp(14), 0, dp(12));
            acc.addView(d);
            LinearLayout exp = new LinearLayout(a);
            exp.addView(Ui.text(a, "Validade do acesso", 13.5f, Ui.WHITE, false), new LinearLayout.LayoutParams(0, -2, 1));
            exp.addView(Ui.text(a, s.expires().isEmpty() ? "—" : s.expires(), 13.5f, Ui.ACCENT, true));
            acc.addView(exp);
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2);
            al.topMargin = dp(10);
            inner.addView(acc, al);

            for (int i = 1; i < sections.size(); i++) {
                Section sc = sections.get(i);
                TextView lab = Ui.label(a, sc.name);
                LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
                ll.topMargin = dp(22);
                ll.bottomMargin = dp(8);
                ll.setMarginStart(dp(4));
                inner.addView(lab, ll);
                LinearLayout card = new LinearLayout(a);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setBackgroundResource(R.drawable.cartao);
                card.setPadding(dp(6), dp(4), dp(6), dp(4));
                for (int k = 0; k < sc.opts.size(); k++) {
                    if (k > 0) card.addView(divider());
                    card.addView(optRow(sc.opts.get(k)));
                }
                inner.addView(card, new LinearLayout.LayoutParams(-1, -2));
            }
            TextView foot = Ui.logo(a, 16);
            foot.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2);
            fl.topMargin = dp(26);
            inner.addView(foot, fl);
            TextView ver = Ui.text(a, "Seu cinema. Suas escolhas. · versão " + Ui.VERSAO, 12, Ui.DIM, false);
            ver.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-1, -2);
            vl.topMargin = dp(6);
            inner.addView(ver, vl);
            return sv;
        }

        private View divider() {
            View v = new View(a);
            v.setBackgroundColor(Ui.LINE);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 1);
            lp.setMargins(dp(phone ? 44 : 8), 0, dp(8), 0);
            v.setLayoutParams(lp);
            return v;
        }

        /** Linha: icone, titulo/subtitulo, valor e seta. */
        private View optRow(Opt o) {
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setBackgroundResource(R.drawable.linha);
            r.setPadding(dp(10), dp(13), dp(8), dp(13));
            r.addView(Ui.icon(a, o.icon, Ui.DIM), new LinearLayout.LayoutParams(dp(20), dp(20)));
            LinearLayout t = new LinearLayout(a);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setPadding(dp(14), 0, dp(8), 0);
            t.addView(Ui.one(Ui.text(a, o.title, 14.5f, Ui.WHITE, true)));
            TextView sub = Ui.one(Ui.text(a, "", 12, Ui.DIM, false));
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
            sl.topMargin = dp(4);
            t.addView(sub, sl);
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            TextView val = Ui.text(a, "", 13, Ui.DIM, false);
            r.addView(val);
            Runnable refresh = () -> {
                String sv = o.sub == null ? "" : o.sub.get();
                sub.setText(sv);
                sub.setVisibility(sv.isEmpty() ? View.GONE : View.VISIBLE);
                val.setText(o.value == null ? "" : o.value.get());
            };
            refresh.run();
            refreshers.add(refresh);
            if (o.action != null) {
                ImageView ch = Ui.icon(a, R.drawable.ic_seta, Ui.DIM);
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(20), dp(20));
                cl.setMarginStart(dp(4));
                r.addView(ch, cl);
                r.setFocusable(true);
                r.setClickable(true);
                r.setOnClickListener(v -> {
                    o.action.run();
                    for (Runnable x : refreshers) x.run();
                });
            } else if (!phone) {
                // TV: linhas so informativas tambem recebem foco, para dar para ler com o controle
                r.setFocusable(true);
            }
            if (o.title.equals("Sair da conta")) ((TextView) t.getChildAt(0)).setTextColor(Ui.ACCENT);
            return r;
        }

        private void logout() {
            Ui.dialog(a)
                    .setTitle("Sair da conta?")
                    .setMessage("Favoritos e progresso continuam salvos neste aparelho.")
                    .setPositiveButton("Sair", (d, w) -> {
                        App.I.store.clearAccount();
                        App.I.xt.clearCache();
                        a.startActivity(new Intent(a, LoginActivity.class));
                        a.finish();
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
        }

        private void changePin() {
            Store s = App.I.store;
            Runnable ask = () -> Ui.askPin(a, "Novo PIN (4 números, vazio remove)", p -> {
                if (p.isEmpty()) {
                    s.setPin("");
                    Ui.toast(a, "PIN removido. Conteúdo protegido fica sempre oculto.");
                } else if (p.length() != 4) {
                    Ui.toast(a, "O PIN precisa ter 4 números.");
                } else {
                    s.setPin(p);
                    Ui.toast(a, "PIN salvo.");
                }
                for (Runnable x : refreshers) x.run();
            });
            if (s.pin().isEmpty()) ask.run();
            else Ui.askPin(a, "PIN atual", p -> {
                if (p.equals(s.pin())) ask.run();
                else Ui.toast(a, "PIN incorreto.");
            });
        }

        @Override void show() {
            for (Runnable x : refreshers) x.run();
        }

        @Override boolean enter() {
            if (sideBox == null) return false;
            sideBox.getChildAt(Math.max(0, open)).requestFocus();
            return true;
        }

        @Override boolean key(View f, int dir) {
            if (sideBox == null) return false;
            if (dir == View.FOCUS_RIGHT && f.getParent() == sideBox) {
                focusFirstOpt();
                return true;
            }
            if (dir == View.FOCUS_LEFT && f.getParent() == panel) {
                sideBox.getChildAt(Math.max(0, open)).requestFocus();
                return true;
            }
            return false;
        }
    }
}
