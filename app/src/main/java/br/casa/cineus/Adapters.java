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

        void set(List<Item> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        static final class H extends RecyclerView.ViewHolder {
            final ImageView img;
            final View bar;
            final TextView title;

            H(LinearLayout card) {
                super(card);
                FrameLayout frame = (FrameLayout) card.getChildAt(0);
                img = (ImageView) frame.getChildAt(0);
                bar = frame.getChildAt(1);
                title = (TextView) card.getChildAt(1);
            }
        }

        @Override public H onCreateViewHolder(ViewGroup p, int t) {
            return new H(Ui.posterCard(a, wDp, hDp, fit));
        }

        @Override public void onBindViewHolder(H h, int pos) {
            Item it = items.get(pos);
            h.title.setText(it.title());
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
                float s = has ? 1.07f : 1f;
                v.animate().scaleX(s).scaleY(s).setDuration(110).start();
                if (has && focus != null) focus.on(it, h.getBindingAdapterPosition());
            });
        }

        @Override public int getItemCount() { return items.size(); }
    }

    // ================================================================ lista de textos (categorias)

    static final class Texts extends RecyclerView.Adapter<Texts.H> {
        private final Activity a;
        private final OnPos click, focus;
        final List<String> labels = new ArrayList<>();
        int selected = -1;
        private boolean chips;

        Texts(Activity a, OnPos click, OnPos focus) {
            this.a = a;
            this.click = click;
            this.focus = focus;
        }

        /** Celular: itens lado a lado (chips) numa faixa horizontal. */
        Texts chips(boolean on) {
            chips = on;
            return this;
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
            TextView t = Ui.one(Ui.text(a, "", chips ? 13.5f : 14, Ui.WHITE, false));
            t.setBackgroundResource(chips ? R.drawable.chip : R.drawable.item_lista);
            int h = Ui.dp(a, 14), v = Ui.dp(a, chips ? 8 : 10);
            t.setPadding(h, v, h, v);
            t.setFocusable(true);
            t.setClickable(true);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(chips ? -2 : -1, -2);
            if (chips) lp.setMarginEnd(Ui.dp(a, 8));
            else lp.bottomMargin = Ui.dp(a, 2);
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
        private Runnable changed;
        final List<Item> items = new ArrayList<>();
        private final int logoW, logoH;

        Channels(Activity a, OnItem click, OnItem focus) {
            this.a = a;
            this.click = click;
            this.focus = focus;
            logoW = Ui.dp(a, 52);
            logoH = Ui.dp(a, 34);
        }

        Channels onChanged(Runnable r) { changed = r; return this; }

        void set(List<Item> l) {
            items.clear();
            if (l != null) items.addAll(l);
            notifyDataSetChanged();
        }

        static final class H extends RecyclerView.ViewHolder {
            final ImageView logo;
            final TextView num, name;

            H(LinearLayout row) {
                super(row);
                num = (TextView) row.getChildAt(0);
                logo = (ImageView) row.getChildAt(1);
                name = (TextView) row.getChildAt(2);
            }
        }

        @Override public H onCreateViewHolder(ViewGroup p, int type) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.item_lista);
            int h = Ui.dp(a, 10), v = Ui.dp(a, 6);
            row.setPadding(h, v, h, v);
            row.setFocusable(true);
            row.setClickable(true);
            row.setLongClickable(true);
            TextView num = Ui.text(a, "", 12, Ui.FAINT, false);
            row.addView(num, new LinearLayout.LayoutParams(Ui.dp(a, 34), -2));
            ImageView logo = new ImageView(a);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(logoW, logoH);
            llp.setMarginEnd(Ui.dp(a, 12));
            row.addView(logo, llp);
            TextView name = Ui.one(Ui.text(a, "", 14, Ui.WHITE, false));
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.dp(a, 2);
            row.setLayoutParams(lp);
            return new H(row);
        }

        @Override public void onBindViewHolder(H h, int pos) {
            Item it = items.get(pos);
            h.num.setText(String.valueOf(pos + 1));
            h.name.setText((App.I.store.isFav(it) ? "★ " : "") + it.name);
            App.I.img.load(h.logo, it.icon, logoW, logoH);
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
