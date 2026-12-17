package br.casa.cineus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Pecas de interface compartilhadas. */
final class Ui {
    private Ui() { }

    static final String APP = "Cine TV", VERSAO = "1.1";
    static final int WHITE = 0xFFFFFFFF, DIM = 0xB3FFFFFF, FAINT = 0x80FFFFFF, ACCENT = 0xFFC084FC;
    private static final DecelerateInterpolator EASE = new DecelerateInterpolator();

    private static Boolean phone;

    /**
     * true = celular/tablet (toque); false = TV/projetor (controle remoto).
     * Alguns projetores dizem ter tela de toque, entao a TV e detectada pelos recursos de TV.
     */
    static boolean phone(Context c) {
        if (phone == null) {
            android.content.pm.PackageManager pm = c.getPackageManager();
            android.app.UiModeManager um = (android.app.UiModeManager) c.getSystemService(Context.UI_MODE_SERVICE);
            boolean tv = pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
                    || pm.hasSystemFeature("android.hardware.type.television")
                    || (um != null && um.getCurrentModeType() == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION);
            phone = !tv;
        }
        return phone;
    }

    /** Celular: telas em pe e player deitado (gira com o sensor). TV: sempre deitado. */
    static void orient(Activity a, boolean player) {
        int o;
        if (!phone(a)) o = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
        else if (player) o = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
        else o = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        a.setRequestedOrientation(o);
    }

    /** Largura util da tela em dp. */
    static int screenWidthDp(Context c) {
        android.util.DisplayMetrics m = c.getResources().getDisplayMetrics();
        int w = Math.min(m.widthPixels, m.heightPixels); // celular fica em pe
        return Math.round(w / m.density);
    }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static void zoom(View v, float scale) {
        v.setOnFocusChangeListener((view, has) -> {
            float s = has ? scale : 1f;
            view.animate().scaleX(s).scaleY(s).setDuration(110).setInterpolator(EASE).start();
        });
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        return t;
    }

    static TextView one(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    /** Botao em pilula (focavel). */
    static TextView button(Context c, String s, View.OnClickListener l) {
        TextView b = text(c, s, 15, WHITE, true);
        b.setBackgroundResource(R.drawable.botao);
        int h = dp(c, 18), v = dp(c, 10);
        b.setPadding(h, v, h, v);
        b.setFocusable(true);
        b.setClickable(true);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(l);
        zoom(b, 1.05f);
        return b;
    }

    /** Botao principal: no celular ja nasce colorido (na TV a cor vem do foco do controle). */
    static TextView primary(TextView b) {
        if (phone(b.getContext())) b.setBackgroundResource(R.drawable.botao_principal);
        return b;
    }

    /** Cartao de capa: imagem arredondada + titulo embaixo. Filhos: 0=frame(img, barra), 1=titulo. */
    static LinearLayout posterCard(Context c, int wDp, int hDp, boolean fit) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setFocusable(true);
        card.setClickable(true);
        card.setLongClickable(true);
        int pad = dp(c, 3);
        card.setPadding(pad, pad, pad, pad);

        FrameLayout frame = new FrameLayout(c);
        frame.setBackgroundResource(R.drawable.anel_capa);
        frame.setPadding(pad, pad, pad, pad);
        frame.setDuplicateParentStateEnabled(true);
        ImageView img = new ImageView(c);
        img.setScaleType(fit ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
        img.setBackgroundResource(R.drawable.capa);
        img.setClipToOutline(true);
        if (fit) {
            int p = dp(c, 10);
            img.setPadding(p, p, p, p);
        }
        frame.addView(img, new FrameLayout.LayoutParams(dp(c, wDp), dp(c, hDp)));
        View bar = new View(c);
        bar.setBackgroundColor(0xFFD946EF);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(0, dp(c, 3), Gravity.BOTTOM);
        frame.addView(bar, blp);
        bar.setVisibility(View.GONE);
        card.addView(frame);

        TextView t = one(text(c, "", 11.5f, DIM, false));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(c, wDp + 6), -2);
        tlp.topMargin = dp(c, 5);
        card.addView(t, tlp);
        zoom(card, 1.07f);
        return card;
    }

    static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }

    /** Pede um PIN de 4 digitos. */
    static void askPin(Activity a, String title, Consumer<String> ok) {
        EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        e.setGravity(Gravity.CENTER);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        FrameLayout box = new FrameLayout(a);
        int p = dp(a, 24);
        box.setPadding(p, dp(a, 8), p, 0);
        box.addView(e);
        AlertDialog dlg = new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("OK", (d, w) -> ok.accept(e.getText().toString()))
                .setNegativeButton("Cancelar", null)
                .create();
        final boolean[] done = {false};
        Runnable confirm = () -> {
            if (done[0]) return;
            done[0] = true;
            dlg.dismiss();
            ok.accept(e.getText().toString());
        };
        // No controle remoto: confirma sozinho ao completar 4 numeros (ou com o Enter do teclado).
        e.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int i, int c, int x) { }
            @Override public void onTextChanged(CharSequence s, int i, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable s) {
                if (s.length() == 4) e.post(confirm);
            }
        });
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        e.setOnEditorActionListener((v, id, ev) -> {
            confirm.run();
            return true;
        });
        dlg.show();
        e.requestFocus();
    }

    /** Libera conteudo adulto: pede o PIN (ou avisa para criar um). */
    static void unlockAdult(Activity a, Runnable after) {
        String pin = App.I.store.pin();
        if (pin.isEmpty()) {
            toast(a, "Conteúdo protegido desligado. Defina um PIN em Config para liberar.");
            return;
        }
        askPin(a, "PIN do conteúdo protegido", s -> {
            if (s.equals(pin)) {
                App.adultUnlocked = true;
                // espera o dialogo sumir: ao fechar, o Android devolve o foco ao 1o item da tela
                a.getWindow().getDecorView().postDelayed(after, 250);
            } else {
                toast(a, "PIN incorreto.");
            }
        });
    }

    /** Menu de segurar OK num item: favoritar. */
    static void itemMenu(Activity a, Item it, Runnable changed) {
        boolean fav = App.I.store.isFav(it);
        List<String> opts = new ArrayList<>();
        opts.add(fav ? "Remover dos favoritos" : "Adicionar aos favoritos");
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(it.title())
                .setItems(opts.toArray(new String[0]), (d, w) -> {
                    boolean now = App.I.store.toggleFav(it);
                    toast(a, now ? "Adicionado aos favoritos" : "Removido dos favoritos");
                    if (changed != null) changed.run();
                })
                .show();
    }

    /** Abre o item: filmes/series vao para detalhes, episodios/canais tocam. */
    static void open(Activity a, Item it, List<Item> liveList) {
        if (it.type == Item.MOVIE || it.type == Item.SERIES) {
            a.startActivity(new Intent(a, DetailsActivity.class).putExtra("item", it.toJson().toString()));
        } else if (it.type == Item.LIVE) {
            PlayerActivity.play(a, liveList != null ? liveList : java.util.Collections.singletonList(it), it, false);
        } else {
            PlayerActivity.play(a, java.util.Collections.singletonList(it), it, true);
        }
    }

    static String mmss(long ms) {
        long s = Math.max(0, ms / 1000);
        long h = s / 3600, m = (s % 3600) / 60, ss = s % 60;
        return h > 0 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, ss)
                : String.format(java.util.Locale.ROOT, "%d:%02d", m, ss);
    }
}
