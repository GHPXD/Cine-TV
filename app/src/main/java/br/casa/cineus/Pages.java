package br.casa.cineus;

import android.app.AlertDialog;
import android.content.Intent;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;

/** As paginas da tela principal. */
final class Pages {
    private Pages() { }

    static Page create(MainActivity a, int i) {
        switch (i) {
            case 0: return new Home(a);
            case 1: return new Catalog(a, Item.MOVIE);
            case 2: return new Catalog(a, Item.SERIES);
            case 3: return new Live(a);
            case 4: return new Search(a);
            default: return new Config(a);
        }
    }

    abstract static class Page {
        final MainActivity a;
        /** Celular (toque, em pe) em vez de TV (controle remoto, deitado). */
        final boolean phone;
        final View root;

        Page(MainActivity a) {
            this.a = a;
            this.phone = Ui.phone(a);
            this.root = build();
        }

        /** Margem lateral das paginas. */
        int side() { return dp(phone ? 16 : 28); }

        /** Capa (largura, altura em dp) para caber 'cols' colunas na largura do celular. */
        int[] card(int cols, int usedDp) {
            int w = (Ui.screenWidthDp(a) - usedDp) / cols - 16;
            return new int[]{w, Math.round(w * 1.5f)};
        }

        /** Categorias: lista lateral na TV, faixa de "chips" rolando de lado no celular. */
        RecyclerView catList(Adapters.Texts ad) {
            RecyclerView r = list(phone);
            if (phone) r.setPadding(0, dp(2), dp(16), dp(6));
            else r.setPadding(0, 0, dp(6), dp(20));
            r.setAdapter(ad.chips(phone));
            return r;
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

        /** Foca a categoria aberta da lista lateral (rolando ate ela se preciso). */
        boolean focusSelected(RecyclerView list, Adapters.Texts ad) {
            if (ad.getItemCount() == 0) return false;
            focusAt(list, Math.max(0, Math.min(ad.selected, ad.getItemCount() - 1)), 0);
            return true;
        }

        /** Foca a linha p so depois que a lista terminou de se atualizar
         *  (focar uma linha velha faz o foco "fugir" quando ela e removida). */
        private void focusAt(RecyclerView list, int p, int tries) {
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
            r.setClipChildren(false);
            r.setOverScrollMode(View.OVER_SCROLL_NEVER);
            r.setHasFixedSize(true);
            return r;
        }

        RecyclerView grid(int span) {
            RecyclerView r = new RecyclerView(a);
            r.setLayoutManager(new GridLayoutManager(a, span));
            r.setItemAnimator(null);
            r.setClipToPadding(false);
            r.setClipChildren(false);
            r.setOverScrollMode(View.OVER_SCROLL_NEVER);
            r.setHasFixedSize(true);
            r.setPadding(0, dp(6), 0, dp(20));
            return r;
        }
    }

    // ================================================================ Inicio

    static final class Home extends Page {
        private LinearLayout col;
        private TextView heroLabel, heroTitle, heroSub, heroBtn;
        private ImageView heroImg;
        private Item heroItem;
        private Row cont, favs, movies, series;
        private boolean loadedRecent;
        private int heroW, heroH;

        Home(MainActivity a) { super(a); }

        private final class Row {
            final LinearLayout box;
            final Adapters.Posters ad;

            Row(String title, Adapters.OnItem click) {
                box = new LinearLayout(a);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setClipChildren(false);
                TextView t = Ui.text(a, title, 15, Ui.WHITE, true);
                box.addView(t);
                RecyclerView r = list(true);
                r.setPadding(0, dp(6), dp(24), dp(4));
                ad = new Adapters.Posters(a, 88, 132, false, click);
                ad.onChanged(Home.this::resume);
                r.setAdapter(ad);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = dp(4);
                box.addView(r, lp);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
                blp.topMargin = dp(14);
                col.addView(box, blp);
                box.setVisibility(View.GONE);
            }

            void set(List<Item> l) {
                ad.set(l);
                box.setVisibility(l == null || l.isEmpty() ? View.GONE : View.VISIBLE);
            }
        }

        @Override View build() {
            ScrollView sv = new ScrollView(a);
            sv.setVerticalScrollBarEnabled(false);
            sv.setClipChildren(false);
            sv.setSmoothScrollingEnabled(true);
            col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setClipChildren(false);
            col.setPadding(side(), dp(6), side(), dp(24));
            sv.addView(col);

            // Destaque: texto a esquerda e imagem a direita
            // celular: o cartaz (em pe) cabe inteiro a direita, na altura do cartao
            heroH = dp(phone ? 190 : 150);
            heroW = phone ? heroH * 2 / 3 : dp(330);
            FrameLayout hero = new FrameLayout(a);
            hero.setBackgroundResource(R.drawable.destaque);
            hero.setClipToOutline(true);
            heroImg = new ImageView(a);
            heroImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            hero.addView(heroImg, new FrameLayout.LayoutParams(heroW, -1, Gravity.END));
            View fade = new View(a);
            fade.setBackgroundResource(R.drawable.destaque_fade);
            hero.addView(fade, new FrameLayout.LayoutParams(phone ? heroW / 2 : heroW, -1, Gravity.END | Gravity.TOP));
            if (phone) ((FrameLayout.LayoutParams) fade.getLayoutParams()).rightMargin = heroW / 2;
            LinearLayout txt = new LinearLayout(a);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setGravity(Gravity.CENTER_VERTICAL);
            txt.setPadding(dp(phone ? 18 : 24), dp(14), phone ? heroW + dp(4) : dp(24), dp(14));
            heroLabel = Ui.text(a, "BEM-VINDO", 11, Ui.ACCENT, true);
            heroTitle = Ui.one(Ui.text(a, "Comece a assistir", phone ? 21 : 24, Ui.WHITE, true));
            heroSub = Ui.one(Ui.text(a, "Filmes, séries e canais ao vivo em um só lugar.", 13, Ui.DIM, false));
            if (phone) {
                // texto mais estreito no celular: ate 2 linhas
                heroTitle.setSingleLine(false);
                heroTitle.setMaxLines(2);
                heroSub.setSingleLine(false);
                heroSub.setMaxLines(2);
            }
            heroBtn = Ui.primary(Ui.button(a, "▶  Explorar filmes", v -> heroAction()));
            txt.addView(heroLabel);
            int tw = phone ? -1 : dp(420);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(tw, -2);
            tl.topMargin = dp(6);
            txt.addView(heroTitle, tl);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(tw, -2);
            sl.topMargin = dp(6);
            txt.addView(heroSub, sl);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
            bl.topMargin = dp(14);
            txt.addView(heroBtn, bl);
            hero.addView(txt, new FrameLayout.LayoutParams(-1, -1));
            col.addView(hero, new LinearLayout.LayoutParams(-1, heroH));

            cont = new Row("Continuar assistindo", (it, p) -> PlayerActivity.resume(a, it));
            favs = new Row("Favoritos", (it, p) -> Ui.open(a, it, favs.ad.items));
            movies = new Row("Filmes adicionados recentemente", (it, p) -> Ui.open(a, it, null));
            series = new Row("Séries adicionadas recentemente", (it, p) -> Ui.open(a, it, null));
            return sv;
        }

        private void heroAction() {
            if (heroItem != null) PlayerActivity.resume(a, heroItem);
            else a.goTo(1);
        }

        @Override void show() {
            resume();
            if (!loadedRecent) loadRecent();
        }

        @Override void resume() {
            List<Item> c = App.I.store.continueList();
            cont.set(c);
            favs.set(App.I.store.favList(0));
            heroItem = c.isEmpty() ? null : c.get(0);
            if (heroItem != null) {
                long left = App.I.store.duration(heroItem) - App.I.store.position(heroItem);
                heroLabel.setText("CONTINUE DE ONDE PAROU");
                heroTitle.setText(heroItem.title());
                heroSub.setText(left > 0 ? "Faltam " + Math.max(1, left / 60000) + " min" : "");
                heroBtn.setText("▶  Continuar");
                App.I.img.load(heroImg, heroItem.icon, heroW, heroH);
            } else {
                heroLabel.setText("BEM-VINDO");
                heroTitle.setText("Comece a assistir");
                heroSub.setText("Filmes, séries e canais ao vivo em um só lugar.");
                heroBtn.setText("▶  Explorar filmes");
                if (!movies.ad.items.isEmpty()) App.I.img.load(heroImg, movies.ad.items.get(0).icon, heroW, heroH);
            }
            movies.ad.notifyDataSetChanged();
            series.ad.notifyDataSetChanged();
        }

        private void loadRecent() {
            loadedRecent = true;
            Xtream.async(() -> App.I.xt.recentSync(Item.MOVIE, 24), (l, e) -> {
                if (l != null) {
                    movies.set(l);
                    if (heroItem == null && !l.isEmpty()) App.I.img.load(heroImg, l.get(0).icon, heroW, heroH);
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

    static final class Catalog extends Page {
        private final int type;
        private Adapters.Texts catAd;
        private Adapters.Posters gridAd;
        private RecyclerView cats, grid;
        private TextView header, status;
        private final List<Xtream.Category> shown = new ArrayList<>();
        private boolean hasAdult, loaded;
        private int loadingPos = -1;
        private Runnable pending;

        Catalog(MainActivity a, int type) {
            super(a);
            this.type = type;
        }

        @Override View build() {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(phone ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            row.setPadding(side(), dp(8), phone ? 0 : dp(20), 0);
            row.setClipChildren(false);

            catAd = new Adapters.Texts(a, this::clickCat, this::focusCat);
            cats = catList(catAd);
            row.addView(cats, phone ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(dp(196), -1));

            LinearLayout right = new LinearLayout(a);
            right.setOrientation(LinearLayout.VERTICAL);
            right.setClipChildren(false);
            if (phone) right.setPadding(0, dp(6), side(), 0);
            header = Ui.one(Ui.text(a, "", 17, Ui.WHITE, true));
            right.addView(header);
            status = Ui.text(a, "Carregando categorias…", 13, Ui.DIM, false);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
            slp.topMargin = dp(4);
            right.addView(status, slp);
            int[] c = phone ? card(3, 32) : new int[]{92, 138};
            grid = grid(phone ? 3 : 5);
            gridAd = new Adapters.Posters(a, c[0], c[1], false, (it, p) -> Ui.open(a, it, null));
            gridAd.onChanged(() -> { if (catAd.selected == 0) loadCat(0); });
            grid.setAdapter(gridAd);
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, -1);
            glp.topMargin = dp(4);
            right.addView(grid, glp);
            LinearLayout.LayoutParams rlp;
            if (phone) {
                rlp = new LinearLayout.LayoutParams(-1, 0, 1);
            } else {
                rlp = new LinearLayout.LayoutParams(0, -1, 1);
                rlp.setMarginStart(dp(18));
            }
            row.addView(right, rlp);
            return row;
        }

        @Override void show() {
            if (!loaded || App.adultUnlocked != showingAdult) loadCats();
        }

        private boolean showingAdult;

        private void loadCats() {
            Xtream.async(() -> App.I.xt.categoriesSync(type), (l, e) -> {
                if (l == null) {
                    status.setText(e + "  (aperte OK numa categoria para tentar de novo)");
                    return;
                }
                loaded = true;
                showingAdult = App.adultUnlocked;
                shown.clear();
                hasAdult = false;
                List<String> labels = new ArrayList<>();
                labels.add("★  Favoritos");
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
                catAd.set(labels);
                boolean favEmpty = App.I.store.favList(type).isEmpty();
                int first = favEmpty && shown.size() > 1 ? 1 : 0;
                int adult = jumpToAdult ? firstAdult(shown) : -1;
                jumpToAdult = false;
                loadCat(adult >= 0 ? adult : first);
                if (adult >= 0) focusSelected(cats, catAd);
            });
        }

        private boolean isLock(int pos) {
            return hasAdult && pos == shown.size() - 1;
        }

        private void focusCat(int pos) {
            if (pending != null) cats.removeCallbacks(pending);
            if (isLock(pos)) return;
            pending = () -> loadCat(pos);
            cats.postDelayed(pending, 350);
        }

        private void clickCat(int pos) {
            if (!loaded) {
                loadCats();
                return;
            }
            if (isLock(pos)) {
                Ui.unlockAdult(a, () -> {
                    // o item do cadeado some: segura o foco no menu e depois vai para a 1a categoria liberada
                    a.focusTab();
                    jumpToAdult = true;
                    loadCats();
                });
                return;
            }
            if (pending != null) cats.removeCallbacks(pending);
            if (catAd.selected != pos) loadCat(pos);
            grid.post(() -> {
                View first = grid.getLayoutManager().findViewByPosition(0);
                if (first != null) first.requestFocus();
            });
        }

        private void loadCat(int pos) {
            if (pos < 0 || pos >= shown.size()) return;
            catAd.select(pos);
            loadingPos = pos;
            Xtream.Category c = shown.get(pos);
            header.setText(c == null ? "Favoritos" : c.name);
            if (c == null) {
                List<Item> f = App.I.store.favList(type);
                gridAd.set(f);
                status.setText(f.isEmpty() ? "Segure OK numa capa para adicionar aos favoritos." : f.size() + " títulos");
                return;
            }
            status.setText("Carregando…");
            gridAd.set(null);
            Xtream.async(() -> App.I.xt.itemsSync(type, c.id), (l, e) -> {
                if (loadingPos != pos) return;
                if (l == null) {
                    status.setText(e);
                    return;
                }
                gridAd.set(l);
                status.setText(l.isEmpty() ? "Nada nesta categoria." : l.size() + " títulos");
                grid.scrollToPosition(0);
            });
        }

        @Override void resume() {
            gridAd.notifyDataSetChanged();
        }

        @Override boolean enter() { return focusSelected(cats, catAd); }

        @Override boolean key(View f, int dir) { return sideKey(f, dir, cats, catAd, grid); }

        @Override boolean relock() {
            if (!(loaded && showingAdult && !App.adultUnlocked)) return false;
            gridAd.set(null);
            loadCats();
            return true;
        }

        @Override boolean back() {
            View f = a.getCurrentFocus();
            if (f != null && grid.findContainingItemView(f) != null) {
                View sel = cats.getLayoutManager().findViewByPosition(Math.max(0, catAd.selected));
                if (sel != null) {
                    sel.requestFocus();
                    return true;
                }
            }
            return false;
        }
    }

    // ================================================================ Ao vivo

    static final class Live extends Page {
        private Adapters.Texts catAd;
        private Adapters.Channels chAd;
        private RecyclerView cats, chans;
        private TextView status, name, now, next;
        private ImageView logo;
        private final List<Xtream.Category> shown = new ArrayList<>();
        private boolean hasAdult, loaded, showingAdult;
        private int loadingPos = -1;
        private Runnable pending, pendingEpg;
        private Item focused;

        Live(MainActivity a) { super(a); }

        @Override View build() {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(phone ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            row.setPadding(side(), dp(8), phone ? 0 : dp(28), 0);

            catAd = new Adapters.Texts(a, this::clickCat, this::focusCat);
            cats = catList(catAd);
            row.addView(cats, phone ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(dp(190), -1));

            LinearLayout mid = new LinearLayout(a);
            mid.setOrientation(LinearLayout.VERTICAL);
            if (phone) mid.setPadding(0, dp(6), side(), 0);
            status = Ui.text(a, "Carregando…", 13, Ui.DIM, false);
            mid.addView(status);
            chans = list(false);
            chans.setPadding(0, dp(4), dp(6), dp(20));
            chAd = new Adapters.Channels(a, (it, p) -> PlayerActivity.play(a, chAd.items, it, false), this::focusChannel);
            chAd.onChanged(() -> { if (catAd.selected == 0) loadCat(0); });
            chans.setAdapter(chAd);
            mid.addView(chans, new LinearLayout.LayoutParams(-1, -1));
            LinearLayout.LayoutParams mlp;
            if (phone) {
                mlp = new LinearLayout.LayoutParams(-1, 0, 1);
            } else {
                mlp = new LinearLayout.LayoutParams(0, -1, 1);
                mlp.setMarginStart(dp(14));
            }
            row.addView(mid, mlp);

            LinearLayout info = new LinearLayout(a);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setBackgroundResource(R.drawable.painel);
            info.setPadding(dp(18), dp(18), dp(18), dp(18));
            logo = new ImageView(a);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            info.addView(logo, new LinearLayout.LayoutParams(-1, dp(84)));
            name = Ui.text(a, "", 17, Ui.WHITE, true);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
            nl.topMargin = dp(12);
            info.addView(name, nl);
            info.addView(label("AGORA"));
            now = Ui.text(a, "", 13, Ui.WHITE, false);
            info.addView(now);
            info.addView(label("A SEGUIR"));
            next = Ui.text(a, "", 13, Ui.DIM, false);
            info.addView(next);
            View sp = new View(a);
            info.addView(sp, new LinearLayout.LayoutParams(1, 0, 1));
            info.addView(Ui.text(a, "OK assistir · segure OK favoritar", 11, Ui.FAINT, false));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(230), -1);
            ilp.setMarginStart(dp(14));
            ilp.bottomMargin = dp(20);
            row.addView(info, ilp);
            // celular: sem painel lateral (a programacao aparece no player)
            if (phone) info.setVisibility(View.GONE);
            return row;
        }

        private TextView label(String s) {
            TextView t = Ui.text(a, s, 10.5f, Ui.ACCENT, true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.topMargin = dp(14);
            lp.bottomMargin = dp(4);
            t.setLayoutParams(lp);
            return t;
        }

        @Override void show() {
            if (!loaded || App.adultUnlocked != showingAdult) loadCats();
        }

        private void loadCats() {
            Xtream.async(() -> App.I.xt.categoriesSync(Item.LIVE), (l, e) -> {
                if (l == null) {
                    status.setText(e);
                    return;
                }
                loaded = true;
                showingAdult = App.adultUnlocked;
                shown.clear();
                hasAdult = false;
                List<String> labels = new ArrayList<>();
                labels.add("★  Favoritos");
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
                catAd.set(labels);
                int adult = jumpToAdult ? firstAdult(shown) : -1;
                jumpToAdult = false;
                loadCat(adult >= 0 ? adult : App.I.store.favList(Item.LIVE).isEmpty() && shown.size() > 1 ? 1 : 0);
                if (adult >= 0) focusSelected(cats, catAd);
            });
        }

        private boolean isLock(int pos) {
            return hasAdult && pos == shown.size() - 1;
        }

        private void focusCat(int pos) {
            if (pending != null) cats.removeCallbacks(pending);
            if (isLock(pos)) return;
            pending = () -> loadCat(pos);
            cats.postDelayed(pending, 350);
        }

        private void clickCat(int pos) {
            if (!loaded) {
                loadCats();
                return;
            }
            if (isLock(pos)) {
                Ui.unlockAdult(a, () -> {
                    // o item do cadeado some: segura o foco no menu e depois vai para a 1a categoria liberada
                    a.focusTab();
                    jumpToAdult = true;
                    loadCats();
                });
                return;
            }
            if (catAd.selected != pos) loadCat(pos);
            chans.post(() -> {
                View first = chans.getLayoutManager().findViewByPosition(0);
                if (first != null) first.requestFocus();
            });
        }

        private void loadCat(int pos) {
            if (pos < 0 || pos >= shown.size()) return;
            catAd.select(pos);
            loadingPos = pos;
            Xtream.Category c = shown.get(pos);
            if (c == null) {
                List<Item> f = App.I.store.favList(Item.LIVE);
                chAd.set(f);
                status.setText(f.isEmpty() ? "Segure OK num canal para favoritar." : "Favoritos · " + f.size() + " canais");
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
                status.setText(c.name + " · " + l.size() + " canais");
            });
        }

        private void focusChannel(Item it, int pos) {
            focused = it;
            name.setText(it.name);
            App.I.img.load(logo, it.icon, dp(194), dp(84));
            now.setText("…");
            next.setText("");
            if (pendingEpg != null) chans.removeCallbacks(pendingEpg);
            pendingEpg = () -> Xtream.async(() -> App.I.xt.epgSync(it.id), (r, e) -> {
                if (focused != it || r == null) return;
                now.setText(r[0].isEmpty() ? "Sem programação disponível" : r[0]);
                next.setText(r[1]);
            });
            chans.postDelayed(pendingEpg, 450);
        }

        @Override boolean enter() { return focusSelected(cats, catAd); }

        @Override boolean key(View f, int dir) { return sideKey(f, dir, cats, catAd, chans); }

        @Override boolean relock() {
            if (!(loaded && showingAdult && !App.adultUnlocked)) return false;
            chAd.set(null);
            loadCats();
            return true;
        }

        @Override boolean back() {
            View f = a.getCurrentFocus();
            if (f != null && chans.findContainingItemView(f) != null) {
                View sel = cats.getLayoutManager().findViewByPosition(Math.max(0, catAd.selected));
                if (sel != null) {
                    sel.requestFocus();
                    return true;
                }
            }
            return false;
        }
    }

    // ================================================================ Busca

    static final class Search extends Page {
        private EditText box;
        private TextView status;
        private Adapters.Posters vodAd, liveAd;
        private LinearLayout liveRow;
        private Runnable pending;
        private List<Item> movies, series, live;
        private int seq;

        Search(MainActivity a) { super(a); }

        @Override View build() {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(side(), dp(8), side(), 0);
            col.setClipChildren(false);

            box = new EditText(a);
            box.setHint("Buscar filmes, séries e canais");
            box.setHintTextColor(Ui.FAINT);
            box.setTextColor(Ui.WHITE);
            box.setSingleLine(true);
            box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            box.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            box.setOnEditorActionListener((v, id, ev) -> {
                // tecla "buscar": fecha o teclado e busca na hora
                android.view.inputmethod.InputMethodManager im =
                        (android.view.inputmethod.InputMethodManager) a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
                if (im != null) im.hideSoftInputFromWindow(box.getWindowToken(), 0);
                if (pending != null) box.removeCallbacks(pending);
                run(box.getText().toString());
                return true;
            });
            box.setBackgroundResource(R.drawable.campo);
            box.setPadding(dp(18), dp(10), dp(18), dp(10));
            box.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int i, int c, int a2) { }
                @Override public void onTextChanged(CharSequence s, int i, int b, int c) { }
                @Override public void afterTextChanged(Editable s) {
                    if (pending != null) box.removeCallbacks(pending);
                    pending = () -> run(s.toString());
                    box.postDelayed(pending, 450);
                }
            });
            col.addView(box, new LinearLayout.LayoutParams(phone ? -1 : dp(520), -2));
            status = Ui.text(a, "Digite pelo menos 2 letras.", 13, Ui.DIM, false);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
            sl.topMargin = dp(8);
            col.addView(status, sl);

            liveRow = new LinearLayout(a);
            liveRow.setOrientation(LinearLayout.VERTICAL);
            liveRow.setClipChildren(false);
            liveRow.addView(Ui.text(a, "Canais", 14, Ui.WHITE, true));
            RecyclerView lr = list(true);
            lr.setPadding(0, dp(4), 0, dp(2));
            liveAd = new Adapters.Posters(a, 104, 62, true, (it, p) -> PlayerActivity.play(a, liveAd.items, it, false));
            lr.setAdapter(liveAd);
            liveRow.addView(lr, new LinearLayout.LayoutParams(-1, -2));
            liveRow.setVisibility(View.GONE);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2);
            ll.topMargin = dp(8);
            col.addView(liveRow, ll);

            int[] c = phone ? card(3, 32) : new int[]{80, 120};
            RecyclerView g = grid(phone ? 3 : 7);
            vodAd = new Adapters.Posters(a, c[0], c[1], false, (it, p) -> Ui.open(a, it, null));
            g.setAdapter(vodAd);
            LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, -1);
            gl.topMargin = dp(6);
            col.addView(g, gl);
            return col;
        }

        @Override boolean enter() {
            box.requestFocus();
            return true;
        }

        private boolean searchedUnlocked;

        @Override boolean relock() {
            if (!(searchedUnlocked && !App.adultUnlocked)) return false;
            searchedUnlocked = false;
            box.setText("");
            return true;
        }

        @Override void hide() {
            // Libera os catalogos completos da memoria ao sair da busca.
            movies = series = live = null;
        }

        private void run(String q) {
            final String nq = norm(q);
            final int my = ++seq;
            if (App.adultUnlocked) searchedUnlocked = true;
            if (nq.length() < 2) {
                vodAd.set(null);
                liveAd.set(null);
                liveRow.setVisibility(View.GONE);
                status.setText("Digite pelo menos 2 letras.");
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
                List<Item> vod = new ArrayList<>();
                Set<String> seen = new HashSet<>();
                match(movies, nq, vod, 60, seen);
                match(series, nq, vod, 120, seen);
                List<Item> ch = new ArrayList<>();
                match(live, nq, ch, 30, null);
                r.add(vod);
                r.add(ch);
                return r;
            }, (r, e) -> {
                if (my != seq) return;
                if (r == null) {
                    status.setText(e);
                    return;
                }
                vodAd.set(r.get(0));
                liveAd.set(r.get(1));
                liveRow.setVisibility(r.get(1).isEmpty() ? View.GONE : View.VISIBLE);
                int n = r.get(0).size() + r.get(1).size();
                status.setText(n == 0 ? "Nada encontrado." : n + " resultados");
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

    // ================================================================ Config

    static final class Config extends Page {
        private TextView acc, pinBtn, fmtBtn;

        Config(MainActivity a) { super(a); }

        @Override View build() {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(side(), dp(12), side(), 0);
            col.setClipChildren(false);
            col.setClipToPadding(false);

            col.addView(Ui.text(a, "Conta", 13, Ui.ACCENT, true));
            acc = Ui.text(a, "", 15, Ui.WHITE, false);
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2);
            al.topMargin = dp(6);
            al.bottomMargin = dp(18);
            col.addView(acc, al);

            add(col, Ui.button(a, "Atualizar catálogo", v -> {
                App.I.xt.clearCache();
                Ui.toast(a, "Catálogo será recarregado do servidor.");
                a.recreate();
            }));
            pinBtn = Ui.button(a, "", v -> changePin());
            add(col, pinBtn);
            fmtBtn = Ui.button(a, "", v -> {
                App.I.store.setLiveHls(!App.I.store.liveHls());
                refresh();
            });
            add(col, fmtBtn);
            add(col, Ui.button(a, "Sair da conta", v -> new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Sair da conta?")
                    .setMessage("Favoritos e progresso continuam salvos neste aparelho.")
                    .setPositiveButton("Sair", (d, w) -> {
                        App.I.store.clearAccount();
                        App.I.xt.clearCache();
                        a.startActivity(new Intent(a, LoginActivity.class));
                        a.finish();
                    })
                    .setNegativeButton("Cancelar", null)
                    .show()));

            TextView ver = Ui.text(a, Ui.APP + " " + Ui.VERSAO + " · para TV e celular", 12, Ui.FAINT, false);
            LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-2, -2);
            vl.topMargin = dp(18);
            col.addView(ver, vl);
            return col;
        }

        private void add(LinearLayout col, TextView b) {
            b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(phone ? -1 : dp(380), -2);
            lp.bottomMargin = dp(10);
            col.addView(b, lp);
        }

        private void refresh() {
            Store s = App.I.store;
            acc.setText(s.user() + "  ·  " + s.server().replaceFirst("^https?://", "")
                    + (s.expires().isEmpty() ? "" : "  ·  vence " + s.expires()));
            String pin = s.pin();
            pinBtn.setText("PIN do conteúdo protegido: " + (pin.isEmpty() ? "desligado (sempre oculto)"
                    : pin.equals(Store.PIN_PADRAO) ? "padrão 0000" : "personalizado"));
            fmtBtn.setText("Formato ao vivo: " + (s.liveHls() ? "HLS (recomendado)" : "TS"));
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
                refresh();
            });
            if (s.pin().isEmpty()) ask.run();
            else Ui.askPin(a, "PIN atual", p -> {
                if (p.equals(s.pin())) ask.run();
                else Ui.toast(a, "PIN incorreto.");
            });
        }

        @Override void show() {
            refresh();
        }
    }
}
