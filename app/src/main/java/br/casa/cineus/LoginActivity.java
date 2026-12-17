package br.casa.cineus;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Login Xtream: servidor, usuario e senha digitados no proprio aparelho. */
public class LoginActivity extends Activity {

    private EditText server, user, pass;
    private TextView status, enter;
    private boolean busy;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.painel);
        int p = Ui.dp(this, 28);
        box.setPadding(p, p, p, p);

        LinearLayout brand = new LinearLayout(this);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        TextView badge = Ui.text(this, "C", 20, Ui.WHITE, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackgroundResource(R.drawable.logo_badge);
        brand.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38)));
        TextView name = Ui.text(this, Ui.APP, 24, Ui.WHITE, true);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.setMarginStart(Ui.dp(this, 12));
        brand.addView(name, nl);
        box.addView(brand);

        TextView hint = Ui.text(this, "Entre com os dados da sua conta (Xtream Codes).", 13, Ui.DIM, false);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2);
        hl.topMargin = Ui.dp(this, 12);
        hl.bottomMargin = Ui.dp(this, 10);
        box.addView(hint, hl);

        Store s = App.I.store;
        server = field("Servidor (ex.: http://servidor.com:8080)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, s.server());
        user = field("Usuário", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, s.user());
        pass = field("Senha", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, "");
        pass.setImeOptions(EditorInfo.IME_ACTION_DONE);
        pass.setOnEditorActionListener((v, a, e) -> {
            login();
            return true;
        });
        box.addView(server, fl());
        box.addView(user, fl());
        box.addView(pass, fl());

        enter = Ui.primary(Ui.button(this, "Entrar", v -> login()));
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, -2);
        el.topMargin = Ui.dp(this, 8);
        box.addView(enter, el);
        status = Ui.text(this, "", 13, Ui.ACCENT, false);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.topMargin = Ui.dp(this, 12);
        box.addView(status, sl);

        Ui.orient(this, false);
        if (Ui.phone(this)) {
            // celular: largura toda e rolavel (o teclado ocupa metade da tela)
            android.widget.ScrollView sv = new android.widget.ScrollView(this);
            sv.setFillViewport(true);
            FrameLayout holder = new FrameLayout(this);
            int m = Ui.dp(this, 16);
            holder.setPadding(m, m, m, m);
            holder.addView(box, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
            sv.addView(holder, new FrameLayout.LayoutParams(-1, -1));
            root.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        } else {
            root.addView(box, new FrameLayout.LayoutParams(Ui.dp(this, 440), -2, Gravity.CENTER));
        }
        setContentView(root);
        (s.server().isEmpty() ? server : pass).requestFocus();
    }

    private EditText field(String hint, int type, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(Ui.FAINT);
        e.setTextColor(Ui.WHITE);
        e.setSingleLine(true);
        e.setInputType(type);
        e.setText(value);
        e.setBackgroundResource(R.drawable.campo);
        int h = Ui.dp(this, 16), v = Ui.dp(this, 10);
        e.setPadding(h, v, h, v);
        return e;
    }

    private LinearLayout.LayoutParams fl() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 10);
        return lp;
    }

    private void login() {
        if (busy) return;
        String sv = server.getText().toString().trim(), us = user.getText().toString().trim(), pw = pass.getText().toString();
        if (sv.isEmpty() || us.isEmpty() || pw.isEmpty()) {
            status.setText("Preencha servidor, usuário e senha.");
            return;
        }
        final String norm = Xtream.normalizeServer(sv);
        busy = true;
        status.setText("Conectando…");
        enter.setEnabled(false);
        Xtream.async(() -> App.I.xt.loginSync(norm, us, pw), (exp, err) -> {
            busy = false;
            enter.setEnabled(true);
            if (err != null) {
                status.setText(err);
                return;
            }
            App.I.xt.clearCache();
            App.I.store.setAccount(norm, us, pw, exp);
            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
    }

    @Override
    public void onBackPressed() {
        View f = getCurrentFocus();
        if (!Ui.phone(this) && f != server) server.requestFocus();
        else super.onBackPressed();
    }
}
