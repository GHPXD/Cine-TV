package br.casa.cineus;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Login Xtream: servidor, usuario e senha digitados no proprio aparelho. */
public class LoginActivity extends Activity {

    private EditText server, user, pass;
    private TextView status, enter;
    private boolean busy, phone;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.orient(this, false);
        phone = Ui.phone(this);

        // Formulario
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        TextView h = Ui.text(this, "Entre na sua conta", phone ? 22 : 20, Ui.WHITE, true);
        form.addView(h);
        TextView hint = Ui.text(this, "Use os dados do seu provedor (Xtream Codes).", 13, Ui.DIM, false);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2);
        hl.topMargin = dp(8);
        hl.bottomMargin = dp(10);
        form.addView(hint, hl);

        Store s = App.I.store;
        server = field("http://servidor.com:8080", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, s.server(), R.drawable.ic_aovivo);
        user = field("Seu usuário", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, s.user(), R.drawable.ic_conta);
        pass = field("Sua senha", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, "", R.drawable.ic_cadeado);
        pass.setTypeface(android.graphics.Typeface.DEFAULT); // senha com a mesma letra dos outros campos
        pass.setImeOptions(EditorInfo.IME_ACTION_DONE);
        pass.setOnEditorActionListener((v, a, e) -> {
            login();
            return true;
        });
        addField(form, "Servidor", server);
        addField(form, "Usuário", user);
        addField(form, "Senha", pass);

        enter = Ui.primary(Ui.button(this, "Entrar", v -> login()));
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, dp(phone ? 48 : 42));
        el.topMargin = dp(20);
        form.addView(enter, el);
        status = Ui.text(this, "", 13, Ui.ACCENT, false);
        status.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = dp(12);
        form.addView(status, sl);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        if (phone) {
            // celular: marca em cima, formulario embaixo; rola (o teclado ocupa metade da tela)
            ScrollView sv = new ScrollView(this);
            sv.setFillViewport(true);
            sv.setVerticalScrollBarEnabled(false);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(24), dp(48), dp(24), dp(24));
            ImageView logo = brand();
            col.addView(logo, new LinearLayout.LayoutParams(-1, dp(132)));
            TextView tag = tagline();
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
            tl.topMargin = dp(14);
            tl.bottomMargin = dp(36);
            col.addView(tag, tl);
            col.addView(form, new LinearLayout.LayoutParams(-1, -2));
            sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
            root.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        } else {
            // TV: marca a esquerda, formulario num painel a direita
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(48), dp(24), dp(48), dp(24));
            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.setGravity(Gravity.CENTER);
            left.addView(brand(), new LinearLayout.LayoutParams(-1, dp(150)));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
            tl.topMargin = dp(14);
            left.addView(tagline(), tl);
            row.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
            form.setBackgroundResource(R.drawable.painel);
            form.setPadding(dp(26), dp(24), dp(26), dp(20));
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(dp(400), -2);
            fl.setMarginStart(dp(40));
            row.addView(form, fl);
            root.addView(row, new FrameLayout.LayoutParams(-1, -1));
        }
        setContentView(root);
        if (!phone) (s.server().isEmpty() ? server : pass).requestFocus();
    }

    private int dp(float v) { return Ui.dp(this, v); }

    private ImageView brand() {
        ImageView v = new ImageView(this);
        v.setImageResource(R.drawable.marca);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return v;
    }

    private TextView tagline() {
        TextView t = Ui.text(this, "Seu cinema. Suas escolhas.", 14, Ui.DIM, false);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private EditText field(String hint, int type, String value, int icon) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(Ui.FAINT);
        e.setTextColor(Ui.WHITE);
        e.setTextSize(15);
        e.setSingleLine(true);
        e.setInputType(type);
        e.setText(value);
        e.setBackgroundResource(R.drawable.campo);
        int hp = dp(14), vp = dp(phone ? 13 : 10);
        e.setPadding(hp, vp, hp, vp);
        android.graphics.drawable.Drawable d = getDrawable(icon);
        if (d != null) {
            d.setBounds(0, 0, dp(18), dp(18));
            e.setCompoundDrawablesRelative(d, null, null, null);
            e.setCompoundDrawablePadding(dp(12));
            e.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.DIM));
        }
        e.setOnFocusChangeListener((v, has) ->
                e.setCompoundDrawableTintList(ColorStateList.valueOf(has ? Ui.ACCENT : Ui.DIM)));
        return e;
    }

    private void addField(LinearLayout form, String label, EditText e) {
        TextView l = Ui.label(this, label);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
        ll.topMargin = dp(14);
        ll.bottomMargin = dp(7);
        form.addView(l, ll);
        form.addView(e, new LinearLayout.LayoutParams(-1, -2));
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
        enter.setAlpha(0.6f);
        Xtream.async(() -> App.I.xt.loginSync(norm, us, pw), (exp, err) -> {
            busy = false;
            enter.setEnabled(true);
            enter.setAlpha(1f);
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
        if (!phone && f != server) server.requestFocus();
        else super.onBackPressed();
    }
}
