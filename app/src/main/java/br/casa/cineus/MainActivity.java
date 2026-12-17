package br.casa.cineus;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Locale;

/** Tela principal: menu no topo + uma "pagina" por vez (so a visivel fica montada). */
public class MainActivity extends Activity {

    private static final String[] TABS = {"Início", "Filmes", "Séries", "Ao vivo", "Buscar", "Config"};

    private final TextView[] tabs = new TextView[TABS.length];
    private final Pages.Page[] pages = new Pages.Page[TABS.length];
    private FrameLayout content;
    private TextView clock, account;
    private int current = -1;
    private Runnable pendingTab;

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
        showPage(0);
        if (!phone) tabs[0].requestFocus();
        refreshAccount();
    }

    private boolean phone;

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setClipChildren(false);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        int side = Ui.dp(this, phone ? 16 : 28);
        top.setPadding(side, Ui.dp(this, phone ? 12 : 10), side, Ui.dp(this, 6));
        top.setClipChildren(false);

        TextView badge = Ui.text(this, "C", 18, Ui.WHITE, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackgroundResource(R.drawable.logo_badge);
        top.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
        TextView name = Ui.text(this, Ui.APP, 19, Ui.WHITE, true);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-2, -2);
        nlp.setMarginStart(Ui.dp(this, 10));
        nlp.setMarginEnd(Ui.dp(this, phone ? 8 : 26));
        top.addView(name, nlp);

        // TV: abas no topo. Celular: barra de abas embaixo (alcance do polegar).
        LinearLayout nav = top;
        if (phone) {
            nav = new LinearLayout(this);
            nav.setOrientation(LinearLayout.HORIZONTAL);
            nav.setGravity(Gravity.CENTER_VERTICAL);
            nav.setBackgroundColor(0xF00C0718);
            nav.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 8));
        }
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            TextView t = Ui.text(this, TABS[i], phone ? 12.5f : 15, Ui.DIM, true);
            t.setBackgroundResource(R.drawable.aba);
            if (phone) {
                t.setGravity(Gravity.CENTER);
                t.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));
            } else {
                t.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
            }
            t.setFocusable(true);
            t.setClickable(true);
            t.setOnClickListener(v -> showPage(idx));
            t.setOnFocusChangeListener((v, has) -> {
                ((TextView) v).setTextColor(has || idx == current ? Ui.WHITE : Ui.DIM);
                if (has) {
                    if (pendingTab != null) v.removeCallbacks(pendingTab);
                    pendingTab = () -> showPage(idx);
                    v.postDelayed(pendingTab, 260);
                }
            });
            LinearLayout.LayoutParams lp = phone ? new LinearLayout.LayoutParams(0, -2, 1) : new LinearLayout.LayoutParams(-2, -2);
            if (phone) lp.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
            else lp.setMarginEnd(Ui.dp(this, 4));
            nav.addView(t, lp);
            tabs[i] = t;
        }

        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        account = Ui.one(Ui.text(this, "", phone ? 11 : 12, Ui.DIM, false));
        account.setBackgroundResource(R.drawable.pilula);
        account.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        top.addView(account);
        clock = Ui.text(this, "", 16, Ui.WHITE, true);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.setMarginStart(Ui.dp(this, 14));
        top.addView(clock, clp);
        if (phone) clock.setVisibility(View.GONE); // o celular ja mostra a hora
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));

        content = new FrameLayout(this);
        // Recorta a pagina na propria area: ao rolar, as capas nao passam por cima do menu.
        content.setClipChildren(true);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        if (phone) root.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        updateAccount();
        return root;
    }

    void showPage(int i) {
        if (i == current) return;
        if (current >= 0 && pages[current] != null) {
            pages[current].hide();
            content.removeView(pages[current].root);
            tabs[current].setSelected(false);
            tabs[current].setTextColor(tabs[current].hasFocus() ? Ui.WHITE : Ui.DIM);
        }
        current = i;
        if (pages[i] == null) pages[i] = Pages.create(this, i);
        content.addView(pages[i].root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tabs[i].setSelected(true);
        tabs[i].setTextColor(Ui.WHITE);
        pages[i].show();
    }

    /** Vai para a aba e coloca o foco no conteudo dela. */
    void goTo(int i) {
        showPage(i);
        tabs[i].requestFocus();
    }

    @Override
    protected void onStart() {
        super.onStart();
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
        try {
            unregisterReceiver(tick);
        } catch (IllegalArgumentException ignored) { }
    }

    void focusTab() {
        if (current >= 0) tabs[current].requestFocus();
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
        if (d != 0 && e.getAction() == KeyEvent.ACTION_DOWN && f != null && current >= 0) {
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
            if (current != 0) showPage(0);
            else super.onBackPressed();
            return;
        }
        View f = getCurrentFocus();
        boolean inTabs = false;
        for (TextView t : tabs) if (t == f) inTabs = true;
        if (!inTabs) {
            tabs[current].requestFocus();
        } else if (current != 0) {
            goTo(0);
        } else {
            super.onBackPressed();
        }
    }

    private void updateClock() {
        Calendar c = Calendar.getInstance();
        clock.setText(String.format(Locale.ROOT, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)));
    }

    void updateAccount() {
        String exp = App.I.store.expires();
        account.setText(exp.isEmpty() ? App.I.store.user() : "vence " + exp);
    }

    /** Atualiza o vencimento em segundo plano (sem travar nada). */
    private void refreshAccount() {
        Store s = App.I.store;
        Xtream.async(() -> App.I.xt.loginSync(s.server(), s.user(), s.pass()), (exp, err) -> {
            if (err == null) {
                s.setExpires(exp);
                updateAccount();
            } else if (err.contains("incorretos") || err.startsWith("Conta")) {
                Ui.toast(this, err);
            }
        });
    }
}
