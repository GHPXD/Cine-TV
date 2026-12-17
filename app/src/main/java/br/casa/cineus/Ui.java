package br.casa.cineus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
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
import java.util.Locale;
import java.util.function.Consumer;

/** Pecas de interface compartilhadas. */
final class Ui {
    private Ui() { }

    static final String APP = "Cineus TV", VERSAO = "1.2";

    // Paleta: Carvao, Grafite, Ambar, Marfim, Cinza.
    static final int BG = 0xFF10100F, SURF = 0xFF1D1D1A, ACCENT = 0xFFD8B77D, WHITE = 0xFFEDE9E0, DIM = 0xFF898780;
    /** Cinza mais apagado (dicas) e "tinta" sobre o ambar. */
    static final int FAINT = 0xB3898780, INK = BG, LINE = 0xFF2A2A26;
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
            // Para testar o visual de TV num celular/emulador: adb shell setprop debug.cineus.tv 1
            if (!tv) {
                try {
                    Object v = Class.forName("android.os.SystemProperties").getMethod("get", String.class).invoke(null, "debug.cineus.tv");
                    tv = "1".equals(v);
                } catch (Exception ignored) { }
            }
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

    /** Titulo de secao em caixa alta (CATALOGO, REPRODUCAO...). */
    static TextView label(Context c, String s) {
        TextView t = text(c, s.toUpperCase(Locale.ROOT), 11, DIM, true);
        t.setLetterSpacing(0.08f);
        return t;
    }

    /** Nome do app: "Cineus" em marfim e "TV" em ambar. */
    static TextView logo(Context c, float sp) {
        SpannableString s = new SpannableString(APP);
        int i = APP.lastIndexOf(' ');
        if (i > 0) s.setSpan(new ForegroundColorSpan(ACCENT), i + 1, APP.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView t = text(c, "", sp, WHITE, true);
        t.setText(s);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        return t;
    }

    /** Icone vetorial pintado numa cor. */
    static ImageView icon(Context c, int res, int color) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return v;
    }

    /** Icone tocavel/focavel (busca, config, voltar...). */
    static ImageView iconButton(Context c, int res, View.OnClickListener l) {
        ImageView v = icon(c, res, WHITE);
        int p = dp(c, 8);
        v.setPadding(p, p, p, p);
        v.setBackgroundResource(R.drawable.icone_botao);
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(l);
        return v;
    }

    /** Botao (focavel). */
    static TextView button(Context c, String s, View.OnClickListener l) {
        TextView b = text(c, s, 15, WHITE, true);
        b.setBackgroundResource(R.drawable.botao);
        int h = dp(c, 18), v = dp(c, 11);
        b.setPadding(h, v, h, v);
        b.setFocusable(true);
        b.setClickable(true);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(l);
        zoom(b, 1.05f);
        return b;
    }

    /** Botao principal: ambar com texto carvao (TV e celular). */
    static TextView primary(TextView b) {
        b.setBackgroundResource(R.drawable.botao_principal);
        b.setTextColor(INK);
        b.setCompoundDrawableTintList(ColorStateList.valueOf(INK));
        return b;
    }

    /** Coloca um icone a esquerda do texto do botao, na cor do texto. */
    static TextView withIcon(TextView b, int res) {
        return withIcon(b, res, true);
    }

    /** center=false: icone e texto alinhados a esquerda (listas). */
    static TextView withIcon(TextView b, int res, boolean center) {
        android.graphics.drawable.Drawable d = b.getContext().getDrawable(res);
        if (d == null) return b;
        int s = dp(b.getContext(), 18);
        d.setBounds(0, 0, s, s);
        b.setCompoundDrawablesRelative(d, null, null, null);
        b.setCompoundDrawablePadding(dp(b.getContext(), 8));
        b.setCompoundDrawableTintList(b.getTextColors());
        // icone colado no texto, os dois juntos no meio do botao
        if (center) b.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> centerIcon(b, s));
        return b;
    }

    private static void centerIcon(TextView b, int icon) {
        int w = b.getWidth();
        if (w == 0) return;
        float tw = b.getPaint().measureText(b.getText().toString());
        int side = (int) Math.max(dp(b.getContext(), 12), (w - tw - icon - b.getCompoundDrawablePadding()) / 2);
        if (Math.abs(b.getPaddingStart() - side) > 1) b.setPaddingRelative(side, b.getPaddingTop(), side, b.getPaddingBottom());
    }

    private static final java.util.regex.Pattern YEAR = java.util.regex.Pattern.compile("^(.*?)\\s*\\((\\d{4})\\)\\s*(.*)$");

    /** "Batman (2022) [Dub]" -> {"Batman [Dub]", "2022"}; sem ano -> {nome, ""}. */
    static String[] splitYear(String name) {
        java.util.regex.Matcher m = YEAR.matcher(name == null ? "" : name.trim());
        if (!m.matches()) return new String[]{name == null ? "" : name.trim(), ""};
        String rest = m.group(3).trim();
        return new String[]{(m.group(1) + (rest.isEmpty() ? "" : " " + rest)).trim(), m.group(2)};
    }

    /** "Chip" de filtro (celular): grafite; ambar quando ativo. */
    static TextView chip(Context c, String s, int iconRes, View.OnClickListener l) {
        TextView t = text(c, s, 13, WHITE, true);
        t.setBackgroundResource(R.drawable.chip);
        t.setTextColor(c.getColorStateList(R.color.texto_chip));
        t.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
        t.setGravity(Gravity.CENTER);
        t.setFocusable(true);
        t.setClickable(true);
        t.setOnClickListener(l);
        if (iconRes != 0) {
            android.graphics.drawable.Drawable d = c.getDrawable(iconRes);
            if (d != null) {
                int s2 = dp(c, 16);
                d.setBounds(0, 0, s2, s2);
                t.setCompoundDrawablesRelative(d, null, null, null);
                t.setCompoundDrawablePadding(dp(c, 6));
                t.setCompoundDrawableTintList(c.getColorStateList(R.color.texto_chip));
            }
        }
        return t;
    }

    /** Selo pequeno com contorno (4K, FHD, HD, SD). */
    static TextView selo(Context c, String s) {
        TextView t = text(c, s, 9.5f, DIM, true);
        t.setBackgroundResource(R.drawable.selo);
        t.setPadding(dp(c, 5), dp(c, 2), dp(c, 5), dp(c, 2));
        return t;
    }

    /** Qualidade pelo nome do canal: "SBT SP FHD" -> "FHD". Vazio se nao der para saber. */
    static String quality(String name) {
        String n = " " + name.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", " ") + " ";
        if (n.contains(" 4K ") || n.contains(" UHD ")) return "4K";
        if (n.contains(" FHD ") || n.contains(" 1080 ") || n.contains(" 1080P ") || n.contains(" FULLHD ")) return "FHD";
        if (n.contains(" HD ") || n.contains(" 720 ") || n.contains(" 720P ")) return "HD";
        if (n.contains(" SD ")) return "SD";
        return "";
    }

    /** Cartao de capa: imagem arredondada + titulo (+ linha extra). Filhos: 0=frame(img, barra), 1=titulo, 2=linha extra. */
    static LinearLayout posterCard(Context c, int wDp, int hDp, boolean fit) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setFocusable(true);
        card.setClickable(true);
        card.setLongClickable(true);
        card.setDefaultFocusHighlightEnabled(false); // o foco e o anel ambar, sem a caixa cinza do Android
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
        bar.setBackgroundColor(ACCENT);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(0, dp(c, 3), Gravity.BOTTOM);
        frame.addView(bar, blp);
        bar.setVisibility(View.GONE);
        card.addView(frame);

        TextView t = one(text(c, "", 12, WHITE, false));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(c, wDp + 6), -2);
        tlp.topMargin = dp(c, 6);
        card.addView(t, tlp);
        TextView sub = one(text(c, "", 11, DIM, false));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(c, wDp + 6), -2);
        slp.topMargin = dp(c, 3);
        card.addView(sub, slp);
        sub.setVisibility(View.GONE);
        zoom(card, 1.06f);
        return card;
    }

    /** Cabecalho com seta de voltar (telas do celular sem o menu de cima). */
    static LinearLayout backHeader(Context c, String title, Runnable back) {
        LinearLayout h = new LinearLayout(c);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        ImageView b = iconButton(c, R.drawable.ic_voltar, v -> back.run());
        h.addView(b, new LinearLayout.LayoutParams(dp(c, 40), dp(c, 40)));
        TextView t = text(c, title, 20, WHITE, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginStart(dp(c, 4));
        h.addView(t, lp);
        return h;
    }

    static AlertDialog.Builder dialog(Context c) {
        return new AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert);
    }

    /** Lista de escolha (categorias, temporadas...). */
    static void choose(Activity a, String title, List<String> items, int selected, Consumer<Integer> pick) {
        dialog(a).setTitle(title)
                .setSingleChoiceItems(items.toArray(new String[0]), selected, (d, w) -> {
                    d.dismiss();
                    pick.accept(w);
                })
                .setNegativeButton("Fechar", null)
                .show();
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
        AlertDialog dlg = dialog(a)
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
            toast(a, "Conteúdo protegido desligado. Defina um PIN em Configurações para liberar.");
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
        dialog(a)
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
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, ss)
                : String.format(Locale.ROOT, "%d:%02d", m, ss);
    }

    /** "1h 40min restantes" / "52 min restantes". */
    static String left(long ms) {
        long m = Math.max(1, ms / 60000);
        return m >= 60 ? (m / 60) + "h " + (m % 60) + "min restantes" : m + " min restantes";
    }
}
