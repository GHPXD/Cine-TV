package br.casa.cineus;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.OptIn;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Player em tela cheia (Media3/ExoPlayer) com controles proprios e leves.
 * VOD: OK pausa, setas avancam/voltam, salva progresso, proximo episodio automatico.
 * Ao vivo: cima/baixo trocam de canal, mostra "agora / a seguir".
 */
@OptIn(markerClass = UnstableApi.class)
public class PlayerActivity extends Activity {

    // A lista vai por memoria (pode ter milhares de canais; nao cabe num Intent).
    private static List<Item> sList = new ArrayList<>();
    private static int sIndex;
    private static boolean sResume;

    static void play(Activity a, List<Item> list, Item current, boolean resume) {
        sList = new ArrayList<>(list);
        int i = -1;
        for (int k = 0; k < sList.size(); k++) if (sList.get(k).key().equals(current.key())) i = k;
        if (i < 0) {
            sList.add(0, current);
            i = 0;
        }
        sIndex = i;
        sResume = resume;
        a.startActivity(new Intent(a, PlayerActivity.class));
    }

    /** Continua um filme/episodio de onde parou. */
    static void resume(Activity a, Item it) {
        play(a, Collections.singletonList(it), it, true);
    }

    private ExoPlayer player;
    private List<Item> list;
    private int index;
    private Item item;
    private boolean live;
    private boolean triedTs;
    private int retries;

    private AspectFrame frame;
    private View overlay;
    private TextView title, sub, time, msg;
    private ProgressBar bar, spinner;
    private final Runnable hideOverlay = () -> overlay.setVisibility(View.GONE);
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            updateTime();
            frame.postDelayed(this, 1000);
        }
    };
    private long lastSave;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Ui.orient(this, true);
        phone = Ui.phone(this);
        if (phone) immersive();
        list = sList;
        index = sIndex;
        if (list == null || list.isEmpty()) {
            finish();
            return;
        }
        setContentView(buildUi());

        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent("CineusTV/1.2 (Android)")
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(20_000);
        // Buffer limitado: o aparelho tem 1 GB de RAM.
        DefaultLoadControl load = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(10_000, 30_000, 1_500, 3_000)
                .setTargetBufferBytes(24 * 1024 * 1024)
                .setPrioritizeTimeOverSizeThresholds(false)
                .build();
        player = new ExoPlayer.Builder(this)
                .setLoadControl(load)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
                .build();
        player.setVideoSurfaceView(frame.surface);
        player.addListener(new Player.Listener() {
            @Override public void onVideoSizeChanged(VideoSize v) {
                if (v.width > 0 && v.height > 0) frame.setRatio(v.width * v.pixelWidthHeightRatio / v.height);
            }

            @Override public void onPlaybackStateChanged(int state) {
                spinner.setVisibility(state == Player.STATE_BUFFERING ? View.VISIBLE : View.GONE);
                if (state == Player.STATE_READY) {
                    retries = 0;
                    msg.setVisibility(View.GONE);
                }
                if (state == Player.STATE_ENDED) onEnded();
            }

            @Override public void onPlayerError(PlaybackException e) {
                onError(e);
            }
        });
        start(index, sResume);
        frame.post(tick);
    }

    /** Celular: esconde barras do sistema (voltam ao deslizar da borda). */
    @SuppressWarnings("deprecation")
    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has && phone) immersive();
    }

    private View buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        frame = new AspectFrame(this);
        root.addView(frame, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        spinner = new ProgressBar(this);
        spinner.setIndeterminateTintList(ColorStateList.valueOf(Ui.ACCENT));
        root.addView(spinner, new FrameLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48), Gravity.CENTER));

        msg = Ui.text(this, "", 16, Ui.WHITE, true);
        msg.setGravity(Gravity.CENTER);
        msg.setBackgroundResource(R.drawable.painel);
        msg.setPadding(Ui.dp(this, 22), Ui.dp(this, 14), Ui.dp(this, 22), Ui.dp(this, 14));
        msg.setVisibility(View.GONE);
        root.addView(msg, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        LinearLayout ov = new LinearLayout(this);
        ov.setOrientation(LinearLayout.VERTICAL);
        ov.setBackgroundResource(R.drawable.player_fade);
        ov.setPadding(Ui.dp(this, 36), Ui.dp(this, 40), Ui.dp(this, 36), Ui.dp(this, 22));
        ov.setGravity(Gravity.BOTTOM);
        title = Ui.one(Ui.text(this, "", 22, Ui.WHITE, true));
        ov.addView(title);
        sub = Ui.one(Ui.text(this, "", 13, Ui.DIM, false));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = Ui.dp(this, 6);
        ov.addView(sub, sl);
        LinearLayout prow = new LinearLayout(this);
        prow.setGravity(Gravity.CENTER_VERTICAL);
        if (phone) {
            // celular: barra arrastavel para pular para qualquer ponto
            SeekBar sb = new SeekBar(this);
            sb.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                    if (user && player != null && player.getDuration() > 0) {
                        time.setText(Ui.mmss(player.getDuration() * p / 1000) + " / " + Ui.mmss(player.getDuration()));
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar s) {
                    dragging = true;
                    overlay.removeCallbacks(hideOverlay);
                }
                @Override public void onStopTrackingTouch(SeekBar s) {
                    dragging = false;
                    if (player != null && player.getDuration() > 0) player.seekTo(player.getDuration() * s.getProgress() / 1000);
                    showOverlay();
                }
            });
            bar = sb;
        } else {
            bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        }
        bar.setMax(1000);
        bar.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x55EDE9E0));
        prow.addView(bar, new LinearLayout.LayoutParams(0, Ui.dp(this, phone ? 32 : 6), 1));
        time = Ui.text(this, "", 13, Ui.WHITE, false);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.setMarginStart(Ui.dp(this, 14));
        prow.addView(time, tl);
        if (phone) {
            ov.setPadding(Ui.dp(this, 24), Ui.dp(this, 40), Ui.dp(this, 24), Ui.dp(this, 14));
            ov.addView(phoneControls(), new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2);
        pl.topMargin = Ui.dp(this, phone ? 6 : 12);
        ov.addView(prow, pl);
        overlay = ov;
        root.addView(ov, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        if (phone) {
            // toque: 1 toque mostra/esconde os controles; 2 toques nas laterais = -10s / +10s
            GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }
                @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                    if (overlay.getVisibility() == View.VISIBLE) {
                        overlay.removeCallbacks(hideOverlay);
                        overlay.setVisibility(View.GONE);
                    } else {
                        showOverlay();
                    }
                    return true;
                }
                @Override public boolean onDoubleTap(MotionEvent e) {
                    if (!live && player != null) seek(e.getX() < root.getWidth() / 2f ? -10_000 : 10_000);
                    return true;
                }
            });
            root.setOnTouchListener((v, e) -> gd.onTouchEvent(e));
        }
        return root;
    }

    private boolean phone, dragging;
    private LinearLayout vodControls, liveControls;
    private TextView playBtn;

    /** Botoes do celular: filme/serie (voltar, pausar, avancar) ou ao vivo (canal anterior/proximo). */
    private View phoneControls() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        vodControls = controlRow();
        vodControls.addView(ctl("⏪  10s", v -> seek(-10_000)));
        playBtn = ctl("❚❚", v -> {
            if (player != null) player.setPlayWhenReady(!player.getPlayWhenReady());
            showOverlay();
        });
        Ui.primary(playBtn);
        vodControls.addView(playBtn);
        vodControls.addView(ctl("10s  ⏩", v -> seek(10_000)));
        box.addView(vodControls);
        liveControls = controlRow();
        liveControls.addView(ctl("▲  Canal anterior", v -> zap(-1)));
        liveControls.addView(ctl("Próximo canal  ▼", v -> zap(1)));
        box.addView(liveControls);
        return box;
    }

    private LinearLayout controlRow() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER);
        r.setPadding(0, 0, 0, Ui.dp(this, 10));
        return r;
    }

    private TextView ctl(String s, View.OnClickListener l) {
        TextView b = Ui.button(this, s, l);
        b.setFocusable(false); // so toque: nao atrapalha o controle remoto
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        b.setLayoutParams(lp);
        b.setMinWidth(Ui.dp(this, 88));
        return b;
    }

    // ================================================================ reproducao

    private void start(int i, boolean resume) {
        saveProgress();
        index = i;
        item = list.get(i);
        live = item.type == Item.LIVE;
        if (live) App.I.store.setLastLive(item);
        triedTs = !App.I.store.liveHls();
        retries = 0;
        msg.setVisibility(View.GONE);
        bar.setVisibility(live ? View.GONE : View.VISIBLE);
        time.setVisibility(live ? View.GONE : View.VISIBLE);
        if (phone) {
            vodControls.setVisibility(live ? View.GONE : View.VISIBLE);
            liveControls.setVisibility(live && list.size() > 1 ? View.VISIBLE : View.GONE);
        }
        title.setText(live ? (i + 1) + "  ·  " + item.name : item.title());
        sub.setText(item.type == Item.EPISODE ? item.name : "");
        load(App.I.xt.playUrl(item, !triedTs), resume ? App.I.store.position(item) : 0);
        showOverlay();
        if (live) loadEpg(item);
        if (item.type == Item.EPISODE && list.size() == 1) loadSeason(item);
    }

    private void load(String url, long pos) {
        MediaItem.Builder mb = new MediaItem.Builder().setUri(url);
        if (url.endsWith(".m3u8")) mb.setMimeType(MimeTypes.APPLICATION_M3U8);
        player.setMediaItem(mb.build(), pos);
        player.prepare();
        player.setPlayWhenReady(true);
    }

    private void onError(PlaybackException e) {
        if (live && !triedTs) {
            // Alguns servidores so entregam TS: tenta o outro formato uma vez.
            triedTs = true;
            load(App.I.xt.playUrl(item, false), 0);
            return;
        }
        if (retries < 2) {
            retries++;
            msg.setText("Reconectando…");
            msg.setVisibility(View.VISIBLE);
            long pos = live ? 0 : player.getCurrentPosition();
            frame.postDelayed(() -> load(App.I.xt.playUrl(item, !triedTs), pos), 2000);
            return;
        }
        msg.setText("Não foi possível reproduzir.\n" + reason(e) + "\n\nVoltar para sair" + (live ? " · ↑ ↓ outro canal" : ""));
        msg.setVisibility(View.VISIBLE);
        spinner.setVisibility(View.GONE);
    }

    private static String reason(PlaybackException e) {
        switch (e.errorCode) {
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED:
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT:
                return "Sem conexão com o servidor.";
            case PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS:
                return "O servidor recusou (conexões em uso ou conteúdo fora do ar).";
            case PlaybackException.ERROR_CODE_DECODER_INIT_FAILED:
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED:
                return "Formato de vídeo ou áudio não suportado por este aparelho.";
            default:
                return "Erro " + e.getErrorCodeName().replace("ERROR_CODE_", "").toLowerCase() + ".";
        }
    }

    private void onEnded() {
        if (!live && item != null) {
            App.I.store.saveProgress(item, player.getDuration(), player.getDuration());
        }
        if (item != null && item.type == Item.EPISODE && index + 1 < list.size() && App.I.store.autoNext()) {
            start(index + 1, false);
        } else if (!live) {
            finish();
        }
    }

    /** Episodio aberto sozinho (ex.: Continuar): busca a temporada para ter o proximo. */
    private void loadSeason(Item ep) {
        Xtream.async(() -> App.I.xt.seriesSync(ep.seriesId), (s, e) -> {
            if (s == null || item != ep) return;
            List<Item> season = s.seasons.get(ep.season);
            if (season == null) return;
            for (int k = 0; k < season.size(); k++) {
                if (season.get(k).id.equals(ep.id)) {
                    list = new ArrayList<>(season);
                    index = k;
                    item = list.get(k);
                    return;
                }
            }
        });
    }

    private void loadEpg(Item ch) {
        Xtream.async(() -> App.I.xt.epgSync(ch.id), (r, e) -> {
            if (r == null || item != ch) return;
            sub.setText(r[0].isEmpty() ? "" : "Agora: " + r[0] + (r[1].isEmpty() ? "" : "   ·   A seguir: " + r[1]));
        });
    }

    // ================================================================ controles

    @Override
    public boolean onKeyDown(int code, KeyEvent ev) {
        if (player == null) return super.onKeyDown(code, ev);
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (!live) player.setPlayWhenReady(!player.getPlayWhenReady());
                showOverlay();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
                player.setPlayWhenReady(true);
                return true;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                player.setPlayWhenReady(false);
                showOverlay();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                seek(ev.getRepeatCount() > 2 ? -30_000 : -10_000);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                seek(ev.getRepeatCount() > 2 ? 30_000 : 10_000);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_CHANNEL_UP:
                if (live && ev.getRepeatCount() == 0) zap(-1);
                else showOverlay();
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
                if (live && ev.getRepeatCount() == 0) zap(1);
                else showOverlay();
                return true;
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                if (index + 1 < list.size()) start(index + 1, false);
                return true;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                if (index > 0) start(index - 1, false);
                return true;
            default:
                return super.onKeyDown(code, ev);
        }
    }

    private void seek(long delta) {
        if (live) {
            showOverlay();
            return;
        }
        long d = player.getDuration();
        long p = player.getCurrentPosition() + delta;
        if (d > 0) p = Math.min(p, d - 1000);
        player.seekTo(Math.max(0, p));
        showOverlay();
        updateTime();
    }

    private void zap(int dir) {
        int n = list.size();
        if (n <= 1) return;
        start((index + dir + n) % n, false);
    }

    private void showOverlay() {
        overlay.setVisibility(View.VISIBLE);
        overlay.removeCallbacks(hideOverlay);
        overlay.postDelayed(hideOverlay, live ? 5000 : 4000);
        updateTime();
    }

    private void updateTime() {
        if (player == null || live) return;
        long p = player.getCurrentPosition(), d = player.getDuration();
        if (d > 0 && !dragging) {
            bar.setProgress((int) (p * 1000 / d));
            time.setText(Ui.mmss(p) + " / " + Ui.mmss(d) + (player.getPlayWhenReady() ? "" : "   ❚❚"));
        }
        if (playBtn != null) playBtn.setText(player.getPlayWhenReady() ? "❚❚" : "▶");
        if (System.currentTimeMillis() - lastSave > 10_000) saveProgress();
    }

    private void saveProgress() {
        lastSave = System.currentTimeMillis();
        if (player == null || item == null || live) return;
        long d = player.getDuration();
        if (d > 0) App.I.store.saveProgress(item, player.getCurrentPosition(), d);
    }

    @Override
    protected void onStop() {
        super.onStop();
        saveProgress();
        if (player != null) {
            frame.removeCallbacks(tick);
            player.release();
            player = null;
        }
        finish(); // libera tudo: o projetor tem pouca memoria
    }

    // ================================================================ proporcao do video

    static final class AspectFrame extends FrameLayout {
        final SurfaceView surface;
        private float ratio = 16f / 9f;

        AspectFrame(Context c) {
            super(c);
            surface = new SurfaceView(c);
            addView(surface, new FrameLayout.LayoutParams(-1, -1));
        }

        void setRatio(float r) {
            if (Math.abs(r - ratio) > 0.01f) {
                ratio = r;
                requestLayout();
            }
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec), h = MeasureSpec.getSize(hSpec);
            if (w > 0 && h > 0) {
                if (w / (float) h > ratio) w = Math.round(h * ratio);
                else h = Math.round(w / ratio);
            }
            super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }
    }
}
