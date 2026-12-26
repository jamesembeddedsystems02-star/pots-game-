package com.jamesembedded.blockfall;

import android.app.Activity;
import android.os.Bundle;

public final class MainActivity extends Activity {
    private GameView view;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        view = new GameView(this);
        setContentView(view);
    }

    @Override
    protected void onPause() {
        super.onPause();
        view.leave();
    }

    @Override
    protected void onDestroy() {
        view.release();
        super.onDestroy();
    }
}
