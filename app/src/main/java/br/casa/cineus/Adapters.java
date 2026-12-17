package br.casa.cineus;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** Adaptadores das listas (todas recicladas: so existem as views visiveis). */
final class Adapters {
    private Adapters() { }

    interface OnItem {
        void on(Item it, int position);
    }

    interface OnPos {
        void on(int position);
    }

    // ================================================================ capas

    static final class Posters extends RecyclerView.Adapter<Posters.H> {
        private final Activity a;
        private final int wDp, hDp, wPx, hPx;
        private final boolean fit;
        private final OnItem click;
        private OnItem focus;
        private Runnable changed;
        private Function<Item, String> sub;
        final List<Item> items = new ArrayList<>();

        Posters(Activity a, int wDp, int hDp, boolean fit, OnItem click) {
            this.a = a;
            this.wDp = wDp;
            this.hDp = hDp;
            this.wPx = Ui.dp(a, wDp);
            this.hPx = Ui.dp(a, hDp);
            this.fit = fit;
            this.click = click;
            setHasStableIds(false);
        }

        Posters onFocus(OnItem f) { focus = f; return this; }
        Posters onChanged(Runnable r) { changed = r; return this; }
        /** Segunda linha embaixo do titulo (ex.: "59 min restantes"). */
        Posters sub(Function<Item, String> f) { sub = f; return this; }

        void set(List<Item> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        static final class H extends RecyclerView.ViewHolder {
            final ImageView img;
            final View bar;
            final TextView title, line;

            H(LinearLayout card) {
                super(card);
                FrameLayout frame = (FrameLayout) card.getChildAt(0);
                img = (ImageView) frame.getChildAt(0);
                bar = frame.getChildAt(1);
                title = (TextView) card.getChildAt(1);
                line = (TextView) card.getChildAt(2);
            }
        }

        @Override public H onCreateViewHolder(ViewGroup p, int t) {
            return new H(Ui.posterCard(a, wDp, hDp, fit));
        }

        @Override public void onBindViewHolder(H h, int pos) {
            Item it = items.get(pos);
            String extra;
            if (it.type == Item.EPISODE && !it.seriesName.isEmpty()) {
                h.title.setText(it.seriesName);
                extra = sub == null ? "" : sub.apply(it);
            } else if (sub == null && (it.type == Item.MOVIE || it.type == Item.SERIES)) {
                // titulo em cima e o ano embaixo
                String[] ty = Ui.splitYear(it.name);
                h.title.setText(ty[0]);
                extra = ty[1];
            } else {
                h.title.setText(it.title());
                extra = sub == null ? "" : sub.apply(it);
            }
            h.line.setText(extra);
            h.line.setVisibility(extra == null || extra.isEmpty() ? View.GONE : View.VISIBLE);
            App.I.img.load(h.img, it.icon, wPx, hPx);
            float f = App.I.store.fraction(it);
            if (f > 0.02f && f < 0.92f) {
                h.bar.setVisibility(View.VISIBLE);
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) h.bar.getLayoutParams();
                lp.width = Math.round(wPx * f);
                h.bar.setLayoutParams(lp);
            } else {
                h.bar.setVisibility(View.GONE);
            }
            h.itemView.setOnClickListener(v -> click.on(it, h.getBindingAdapterPosition()));
            h.itemView.setOnLongClickListener(v -> {
                Ui.itemMenu(a, it, changed);
                return true;
            });
            h.itemView.setOnFocusChangeListener((v, has) -> {
                float s = has ? 1.06f : 1f;
                v.animate().scaleX(s).scaleY(s).setDuration(110).start();
                if (has && focus != null) focus.on(it, h.getBindingAdapterPosition());
            });
        }

        @Override public int getItemCount() { return items.size(); }
    }

    // ================================================================ lista de textos (categorias da TV)

    static final class Texts extends RecyclerView.Adapter<Texts.H> {
        private final Activity a;
        private final OnPos click, focus;
        final List<String> labels = new ArrayList<>();
        int selected = -1;

        Texts(Activity a, OnPos click, OnPos focus) {
            this.a = a;
            this.click = click;
            this.focus = focus;
        }

        void set(List<String> l) {
            labels.clear();
            labels.addAll(l);
            notifyDataSetChanged();
        }

        void select(int i) {
            int old = selected;
            selected = i;
            if (old >= 0) notifyItemChanged(old);
            if (i >= 0) notifyItemChanged(i);
        }

        static final class H extends RecyclerView.ViewHolder {
            final TextView t;
            H(TextView t) { super(t); this.t = t; }
        }

        @Override public H onCreateViewHolder(ViewGroup p, int type) {
            TextView t = Ui.one(Ui.text(a, "", 13.5f, Ui.WHITE, false));
            t.setBackgroundResource(R.drawable.item_lista);
            t.setTextColor(a.getColorStateList(R.color.texto_lista));
            int h = Ui.dp(a, 12), v = Ui.dp(a, 9);
            t.setPadding(h, v, h, v);
            t.setFocusable(true);
            t.setClickable(true);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.dp(a, 2);
            t.setLayoutParams(lp);
            return new H(t);
        }

        @Override public void onBindViewHolder(H h, int pos) {
            h.t.setText(labels.get(pos));
            h.t.setActivated(pos == selected);
            h.t.setOnClickListener(v -> click.on(h.getBindingAdapterPosition()));
            h.t.setOnFocusChangeListener((v, has) -> {
                if (has && focus != null) focus.on(h.getBindingAdapterPosition());
            });
        }

        @Override public int getItemCount() { return labels.size(); }
    }

    // ================================================================ canais

    static final class Channels extends RecyclerView.Adapter<Channels.H> {
        private final Activity a;
        private final OnItem click, focus;
        private final boolean phone;
        private Runnable changed;
        final List<Item> items = new ArrayList<>();
        private final int logoW, logoH;

        Channels(Activity a, OnItem click, OnItem focus) {
            this.a = a;
            this.click = click;
            this.focus = focus;
            this.phone = Ui.phone(a);
            logoW = Ui.dp(a, 30);
            logoH = Ui.dp(a, 30);
        }

        Channels onChanged(Runnable r) { changed = r; return this; }

        void set(List<Item> l) {
            items.clear();
            if (l != null) items.addAll(l);
            notifyDataSetChanged();
        }

        static final class H extends RecyclerView.ViewHolder {
            final ImageView logo;
            final TextView num, name, sel;

            H(LinearLayout row, TextView num, ImageView logo, TextView name, TextView sel) {
                super(row);
                this.num = num;
                this.logo = logo;
                this.name = name;
                this.sel = sel;
            }
        }

        @Override public H onCreateViewHolder(ViewGroup p, int type) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setFocusable(true);
            row.setClickable(true);
            row.setLongClickable(true);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(-1, -2);
            row.setLayoutParams(lp);
            if (!phone) {
                // TV: so o nome (o painel ao lado mostra logo e programacao)
                row.setBackgroundResource(R.drawable.item_lista);
                row.setPadding(Ui.dp(a, 12), Ui.dp(a, 9), Ui.dp(a, 10), Ui.dp(a, 9));
                lp.bottomMargin = Ui.dp(a, 3);
                TextView num = Ui.text(a, "", 11, Ui.DIM, false);
                num.setTextColor(a.getColorStateList(R.color.texto_lista));
                row.addView(num, new LinearLayout.LayoutParams(Ui.dp(a, 28), -2));
                TextView name = Ui.one(Ui.text(a, "", 13.5f, Ui.WHITE, false));
                name.setTextColor(a.getColorStateList(R.color.texto_lista));
                name.setDuplicateParentStateEnabled(true);
                num.setDuplicateParentStateEnabled(true);
                row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
                TextView sel = Ui.selo(a, "");
                row.addView(sel);
                return new H(row, num, null, name, sel);
            }
            // Celular: numero, logo, nome + "Canal ao vivo", selo de qualidade e play
            row.setBackgroundResource(R.drawable.linha);
            row.setPadding(Ui.dp(a, 4), Ui.dp(a, 10), Ui.dp(a, 4), Ui.dp(a, 10));
            TextView num = Ui.text(a, "", 12, Ui.DIM, false);
            row.addView(num, new LinearLayout.LayoutParams(Ui.dp(a, 26), -2));
            FrameLayout lbox = new FrameLayout(a);
            lbox.setBackgroundResource(R.drawable.numero);
            ImageView logo = new ImageView(a);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            lbox.addView(logo, new FrameLayout.LayoutParams(logoW, logoH, Gravity.CENTER));
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 44));
            llp.setMarginEnd(Ui.dp(a, 12));
            row.addView(lbox, llp);
            LinearLayout txt = new LinearLayout(a);
            txt.setOrientation(LinearLayout.VERTICAL);
            TextView name = Ui.one(Ui.text(a, "", 14.5f, Ui.WHITE, true));
            txt.addView(name);
            TextView s = Ui.text(a, "Canal ao vivo", 12, Ui.DIM, false);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
            sl.topMargin = Ui.dp(a, 4);
            txt.addView(s, sl);
            row.addView(txt, new LinearLayout.LayoutParams(0, -2, 1));
            TextView sel = Ui.selo(a, "");
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
            slp.setMarginEnd(Ui.dp(a, 10));
            row.addView(sel, slp);
            ImageView play = Ui.icon(a, R.drawable.ic_play, Ui.ACCENT);
            row.addView(play, new LinearLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22)));
            return new H(row, num, logo, name, sel);
        }

        @Override public void onBindViewHolder(H h, int pos) {
            Item it = items.get(pos);
            h.num.setText(String.format(Locale.ROOT, "%02d", pos + 1));
            h.name.setText((App.I.store.isFav(it) ? "★ " : "") + it.name);
            String q = Ui.quality(it.name);
            h.sel.setText(q);
            h.sel.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
            if (h.logo != null) App.I.img.load(h.logo, it.icon, logoW, logoH);
            h.itemView.setOnClickListener(v -> click.on(it, h.getBindingAdapterPosition()));
            h.itemView.setOnLongClickListener(v -> {
                Ui.itemMenu(a, it, () -> {
                    notifyItemChanged(h.getBindingAdapterPosition());
                    if (changed != null) changed.run();
                });
                return true;
            });
            h.itemView.setOnFocusChangeListener((v, has) -> {
                if (has && focus != null) focus.on(it, h.getBindingAdapterPosition());
            });
        }

        @Override public int getItemCount() { return items.size(); }
    }
}
