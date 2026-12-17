package br.casa.cineus;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentCallbacks2;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Singletons do app: armazenamento, cliente Xtream, imagens e threads. */
public class App extends Application {

    static App I;
    /** Rede/JSON (2 threads) separado das imagens para uma nao travar a outra. */
    final ExecutorService io = Executors.newFixedThreadPool(2);
    final Handler main = new Handler(Looper.getMainLooper());
    Store store;
    Xtream xt;
    Img img;

    /** Conteudo adulto liberado por PIN ate o app sair da tela. */
    static boolean adultUnlocked;
    private int started;

    @Override
    public void onCreate() {
        super.onCreate();
        I = this;
        store = new Store(this);
        xt = new Xtream(this, store);
        img = new Img(this);
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(Activity a) { started++; }
            @Override public void onActivityStopped(Activity a) {
                if (--started <= 0) {
                    started = 0;
                    adultUnlocked = false;
                }
            }
            @Override public void onActivityCreated(Activity a, Bundle b) { }
            @Override public void onActivityResumed(Activity a) { }
            @Override public void onActivityPaused(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) { }
        });
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            img.trim();
            xt.trim();
        }
    }

    static void bg(Runnable r) {
        I.io.execute(r);
    }

    static void ui(Runnable r) {
        I.main.post(r);
    }
}
