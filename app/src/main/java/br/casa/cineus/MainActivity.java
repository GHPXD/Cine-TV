package br.casa.cineus;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Locale;

/**
 * Tela principal: menu + uma "pagina" por vez (so a visivel fica montada).
 * TV: logo, abas no meio e busca/config a direita. Celular: cabecalho com busca/config e abas embaixo.
 */
public class MainActivity extends Activity {

    static final int INICIO = 0, FILMES = 1, SERIES = 2, AO_VIVO = 3, BIBLIOTECA = 4, BUSCAR = 5, CONFIG = 6;
    private static final String[] TABS = {"Início", "Filmes", "Séries", "Ao vivo", "Biblioteca"};
    private static final int[] ICONS = {R.drawable.ic_inicio, R.drawable.ic_filmes, R.drawable.ic_series,
            R.drawable.ic_aovivo, R.drawable.ic_biblioteca};

    /** 0..4 = abas; 5 = busca; 6 = configuracoes (icones). */
    private final View[] tabs = new View[7];
    private final Pages.Page[] pages = new Pages.Page[7];
    private FrameLayout content;
    private View header;
    private TextView clock;
    private int current = -1;
    private Runnable pendingTab;
    private boolean phone;

    private final BroadcastReceiver tick = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { updateClock(); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!App.I.store.hasAccount()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        Ui.orient(this, false);
        phone = Ui.phone(this);
        setContentView(buildUi());
        showPage(INICIO);
        if (!phone) tabs[INICIO].requestFocus();
        refreshAccount();
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setClipChildren(false);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        int side = Ui.dp(this, phone ? 16 : 28);
        top.setPadding(side, Ui.dp(this, phone ? 12 : 12), Ui.dp(this, phone ? 8 : 22), Ui.dp(this, phone ? 6 : 8));
        top.setClipChildren(false);
        top.addView(Ui.logo(this, phone ? 20 : 18));
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));

        if (phone) {
            // celular: barra de abas embaixo, com icone + nome
            LinearLayout nav = new LinearLayout(this);
            nav.setOrientation(LinearLayout.HORIZONTAL);
            nav.setBackgroundResource(R.drawable.barra_fundo);
            nav.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8));
            for (int i = 0; i < TABS.length; i++) {
                final int idx = i;
                LinearLayout t = new LinearLayout(this);
                t.setOrientation(LinearLayout.VERTICAL);
                t.setGravity(Gravity.CENTER);
                t.setClickable(true);
                t.setBackgroundResource(R.drawable.aba);
                t.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
                t.addView(Ui.icon(this, ICONS[i], Ui.DIM), new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
                TextView l = Ui.text(this, TABS[i], 11, Ui.DIM, true);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-2, -2);
                llp.topMargin = Ui.dp(this, 4);
                t.addView(l, llp);
                t.setOnClickListener(v -> showPage(idx));
                nav.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
                tabs[i] = t;
            }
            addIcon(top, BUSCAR, R.drawable.ic_busca);
            addIcon(top, CONFIG, R.drawable.ic_config);
            header = top;
            root.addView(top, new LinearLayout.LayoutParams(-1, -2));
            content = new FrameLayout(this);
            content.setClipChildren(true);
            root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
            root.addView(nav, new LinearLayout.LayoutParams(-1, -2));
            return root;
        }

        // TV: abas de texto no meio
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setClipChildren(false);
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            TextView t = Ui.text(this, TABS[i], 14.5f, Ui.DIM, true);
            t.setBackgroundResource(R.drawable.aba);
            t.setPadding(Ui.dp(this, 14), Ui.dp(this, 7), Ui.dp(this, 14), Ui.dp(this, 7));
            t.setFocusable(true);
            t.setClickable(true);
            t.setOnClickListener(v -> showPage(idx));
            t.setOnFocusChangeListener((v, has) -> {
                paint(idx);
                if (has) later(idx, v);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginEnd(Ui.dp(this, 2));
            nav.addView(t, lp);
            tabs[i] = t;
        }
        top.addView(nav);
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        addIcon(top, BUSCAR, R.drawable.ic_busca);
        addIcon(top, CONFIG, R.drawable.ic_config);
        clock = Ui.text(this, "", 14, Ui.DIM, true);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.setMarginStart(Ui.dp(this, 12));
        top.addView(clock, clp);
        header = top;
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));
        View line = new View(this);
        line.setBackgroundColor(Ui.LINE);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, 1);
        ll.setMargins(side, 0, side, 0);
        root.addView(line, ll);

        content = new FrameLayout(this);
        // Recorta a pagina na propria area: ao rolar, as capas nao passam por cima do menu.
        content.setClipChildren(true);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        return root;
    }

    private void addIcon(LinearLayout top, int idx, int res) {
        ImageView v = Ui.iconButton(this, res, x -> showPage(idx));
        if (!phone) {
            v.setOnFocusChangeListener((x, has) -> {
                paint(idx);
                if (has) later(idx, x);
            });
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40));
        lp.setMarginStart(Ui.dp(this, 4));
        top.addView(v, lp);
        tabs[idx] = v;
    }

    /** No controle: parar numa aba abre a pagina depois de um instante. */
    private void later(int idx, View v) {
        if (pendingTab != null) v.removeCallbacks(pendingTab);
        pendingTab = () -> showPage(idx);
        v.postDelayed(pendingTab, 260);
    }

    /** Cor da aba: ambar se aberta; no celular, cinza se nao. */
    private void paint(int i) {
        View t = tabs[i];
        if (t == null) return;
        boolean sel = i == current;
        if (t instanceof TextView) {
            ((TextView) t).setTextColor(sel ? Ui.ACCENT : t.hasFocus() ? Ui.WHITE : Ui.DIM);
        } else if (t instanceof ImageView) {
            ((ImageView) t).setImageTintList(ColorStateList.valueOf(sel ? Ui.ACCENT : Ui.WHITE));
        } else if (t instanceof LinearLayout) {
            LinearLayout l = (LinearLayout) t;
            int c = sel ? Ui.ACCENT : Ui.DIM;
            ((ImageView) l.getChildAt(0)).setImageTintList(ColorStateList.valueOf(c));
            ((TextView) l.getChildAt(1)).setTextColor(c);
        }
    }

    void showPage(int i) {
        if (i == current) return;
        int old = current;
        if (current >= 0 && pages[current] != null) {
            pages[current].hide();
            content.removeView(pages[current].root);
        }
        current = i;
        if (old >= 0) paint(old);
        if (pages[i] == null) pages[i] = Pages.create(this, i);
        content.addView(pages[i].root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        paint(i);
        // celular: busca e configuracoes tem cabecalho proprio (com voltar)
        if (phone) header.setVisibility(i == BUSCAR || i == CONFIG ? View.GONE : View.VISIBLE);
        pages[i].show();
    }

    /** Vai para a aba e coloca o foco nela (TV). */
    void goTo(int i) {
        showPage(i);
        if (!phone) tabs[i].requestFocus();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (clock == null) return;
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(tick, f);
        updateClock();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!App.adultUnlocked) {
            boolean changed = false;
            for (Pages.Page p : pages) if (p != null && p.relock()) changed = true;
            if (changed) focusTab();
        }
        if (current >= 0 && pages[current] != null) pages[current].resume();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (clock == null) return;
        try {
            unregisterReceiver(tick);
        } catch (IllegalArgumentException ignored) { }
    }

    void focusTab() {
        if (current >= 0 && !phone) tabs[current].requestFocus();
    }

    private int tabIndex(View v) {
        for (int i = 0; i < tabs.length; i++) if (tabs[i] == v) return i;
        return -1;
    }

    private static int dir(int key) {
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_UP: return View.FOCUS_UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return View.FOCUS_DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return View.FOCUS_LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return View.FOCUS_RIGHT;
            default: return 0;
        }
    }

    /**
     * Navegacao previsivel com o controle:
     * - de uma aba, "baixo" entra no ponto certo da pagina (ex.: a categoria aberta);
     * - dentro da pagina, so "cima" volta ao menu, e sempre na aba atual.
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int d = dir(e.getKeyCode());
        View f = getCurrentFocus();
        if (!phone && d != 0 && e.getAction() == KeyEvent.ACTION_DOWN && f != null && current >= 0) {
            int ti = tabIndex(f);
            if (ti >= 0) {
                if (d == View.FOCUS_DOWN) {
                    if (ti != current) {
                        if (pendingTab != null) f.removeCallbacks(pendingTab);
                        showPage(ti);
                    }
                    if (pages[current] != null && pages[current].enter()) return true;
                }
            } else if (!(f instanceof EditText) || d == View.FOCUS_UP || d == View.FOCUS_DOWN) {
                Pages.Page p = pages[current];
                if (p != null && p.key(f, d)) return true;
                View n = f.focusSearch(d);
                if (n == null) return true;
                if (tabIndex(n) >= 0) {
                    if (d == View.FOCUS_UP) tabs[current].requestFocus();
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onBackPressed() {
        if (current >= 0 && pages[current] != null && pages[current].back()) return;
        if (phone) {
            // toque: voltar leva ao Inicio e, de la, sai
            if (current != INICIO) showPage(INICIO);
            else super.onBackPressed();
            return;
        }
        View f = getCurrentFocus();
        if (tabIndex(f) < 0) {
            tabs[current].requestFocus();
        } else if (current != INICIO) {
            goTo(INICIO);
        } else {
            super.onBackPressed();
        }
    }

    private void updateClock() {
        if (clock == null) return;
        Calendar c = Calendar.getInstance();
        clock.setText(String.format(Locale.ROOT, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)));
    }

    /** Atualiza o vencimento em segundo plano (sem travar nada). */
    private void refreshAccount() {
        Store s = App.I.store;
        Xtream.async(() -> App.I.xt.loginSync(s.server(), s.user(), s.pass()), (exp, err) -> {
            if (err == null) {
                s.setExpires(exp);
            } else if (err.contains("incorretos") || err.startsWith("Conta")) {
                Ui.toast(this, err);
            }
        });
    }
}
