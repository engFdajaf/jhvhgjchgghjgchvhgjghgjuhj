package com.soursenava.game;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final int INVALID_POINTER = -1;

    private GameRenderer renderer;
    private GameAudio audio;
    private GLSurfaceView glView;
    private TextView hudText;
    private TextView menuTitle;
    private TextView menuStatus;
    private Button menuPrimary;
    private Button menuSecondary;
    private LinearLayout menuLayout;
    private Handler handler;
    private Runnable hudUpdater;
    private int menuMode;
    private int lookPointerId = INVALID_POINTER;
    private float lastLookX;
    private float lastLookY;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        renderer = new GameRenderer(this);
        audio = new GameAudio(this);
        renderer.setEventListener(new GameRenderer.GameEventListener() {
            @Override
            public void onShot(int weaponIndex) {
                if (audio != null) {
                    audio.playShot(weaponIndex);
                }
            }

            @Override
            public void onReload() {
                if (audio != null) {
                    audio.playReload();
                }
            }

            @Override
            public void onPlayerHit() {
                if (audio != null) {
                    audio.playHit();
                }
            }

            @Override
            public void onEnemyKilled() {
                if (audio != null) {
                    audio.playExplosion();
                }
            }

            @Override
            public void onImpact() {
                if (audio != null) {
                    audio.playImpact();
                }
            }
        });
        handler = new Handler(Looper.getMainLooper());
        hudUpdater = new Runnable() {
            @Override
            public void run() {
                updateHud();
                handler.postDelayed(this, 200);
            }
        };
        buildContentView();
        renderer.setPaused(true);
        showMainMenu();
        handler.post(hudUpdater);
    }

    private void buildContentView() {
        RelativeLayout root = new RelativeLayout(this);

        glView = new GLSurfaceView(this);
        glView.setEGLContextClientVersion(2);
        glView.setRenderer(renderer);
        glView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        glView.setPreserveEGLContextOnPause(true);
        root.addView(glView, new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT,
                RelativeLayout.LayoutParams.MATCH_PARENT));
        glView.setOnTouchListener(this::onGLTouch);

        hudText = new TextView(this);
        hudText.setTextColor(Color.WHITE);
        hudText.setTextSize(12);
        hudText.setTypeface(Typeface.MONOSPACE);
        hudText.setBackgroundColor(0x80000000);
        hudText.setPadding(dp(8), dp(6), dp(8), dp(6));
        RelativeLayout.LayoutParams hudParams = new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT,
                RelativeLayout.LayoutParams.WRAP_CONTENT);
        hudParams.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        hudParams.setMargins(dp(8), dp(8), dp(72), 0);
        root.addView(hudText, hudParams);

        Button pauseButton = makeButton("II");
        pauseButton.setOnClickListener(v -> showPauseMenu());
        RelativeLayout.LayoutParams pauseParams = new RelativeLayout.LayoutParams(dp(52), dp(48));
        pauseParams.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        pauseParams.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
        pauseParams.setMargins(0, dp(8), dp(8), 0);
        root.addView(pauseButton, pauseParams);

        JoystickView joystick = new JoystickView(this);
        joystick.setOnMoveListener(new JoystickView.OnMoveListener() {
            @Override
            public void onMove(float forward, float strafe) {
                renderer.setMoveInput(forward, strafe);
            }

            @Override
            public void onRelease() {
                renderer.setMoveInput(0, 0);
            }
        });
        RelativeLayout.LayoutParams joystickParams = new RelativeLayout.LayoutParams(dp(170), dp(170));
        joystickParams.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
        joystickParams.addRule(RelativeLayout.ALIGN_PARENT_LEFT);
        joystickParams.setMargins(dp(16), 0, 0, dp(16));
        root.addView(joystick, joystickParams);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setBackgroundColor(0x40000000);
        controls.setPadding(dp(4), dp(4), dp(4), dp(4));
        RelativeLayout.LayoutParams controlsParams = new RelativeLayout.LayoutParams(
                dp(230), RelativeLayout.LayoutParams.WRAP_CONTENT);
        controlsParams.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
        controlsParams.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
        controlsParams.setMargins(0, 0, dp(16), dp(16));
        root.addView(controls, controlsParams);
        addControlRow(controls, new String[]{"FIRE", "AIM"});
        addControlRow(controls, new String[]{"RELOAD", "SWITCH"});
        addControlRow(controls, new String[]{"JUMP", "CROUCH"});
        addControlRow(controls, new String[]{"RUN", "VIEW"});

        menuLayout = new LinearLayout(this);
        menuLayout.setOrientation(LinearLayout.VERTICAL);
        menuLayout.setGravity(Gravity.CENTER);
        menuLayout.setBackgroundColor(0xE0101010);
        root.addView(menuLayout, new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT,
                RelativeLayout.LayoutParams.MATCH_PARENT));

        menuTitle = new TextView(this);
        menuTitle.setTextColor(Color.WHITE);
        menuTitle.setTextSize(26);
        menuTitle.setTypeface(Typeface.DEFAULT_BOLD);
        menuTitle.setGravity(Gravity.CENTER);
        menuLayout.addView(menuTitle, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        menuStatus = new TextView(this);
        menuStatus.setTextColor(0xFFBBBBBB);
        menuStatus.setTextSize(16);
        menuStatus.setGravity(Gravity.CENTER);
        menuStatus.setPadding(dp(20), dp(16), dp(20), dp(16));
        menuLayout.addView(menuStatus, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        menuPrimary = makeButton("START");
        menuPrimary.setTextSize(18);
        menuPrimary.setOnClickListener(v -> onMenuPrimary());
        LinearLayout.LayoutParams primaryParams = new LinearLayout.LayoutParams(dp(260), dp(56));
        primaryParams.setMargins(dp(20), dp(8), dp(20), dp(8));
        menuLayout.addView(menuPrimary, primaryParams);

        menuSecondary = makeButton("RESTART");
        menuSecondary.setTextSize(16);
        menuSecondary.setOnClickListener(v -> onMenuSecondary());
        LinearLayout.LayoutParams secondaryParams = new LinearLayout.LayoutParams(dp(260), dp(52));
        secondaryParams.setMargins(dp(20), dp(8), dp(20), dp(8));
        menuLayout.addView(menuSecondary, secondaryParams);

        setContentView(root);
    }

    private void addControlRow(LinearLayout parent, String[] labels) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (String label : labels) {
            Button button = makeButton(label);
            button.setTextSize(10);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
            params.setMargins(dp(2), dp(2), dp(2), dp(2));
            row.addView(button, params);
            button.setOnTouchListener((v, event) -> onControlTouch(label, event));
        }
        parent.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private Button makeButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setBackgroundColor(0x60333333);
        button.setMinHeight(dp(44));
        return button;
    }

    private boolean onControlTouch(String action, MotionEvent event) {
        int state = event.getActionMasked();
        boolean down = state == MotionEvent.ACTION_DOWN;
        boolean up = state == MotionEvent.ACTION_UP || state == MotionEvent.ACTION_CANCEL;
        switch (action) {
            case "FIRE":
                renderer.setFiring(down);
                if (up) {
                    renderer.setFiring(false);
                }
                break;
            case "AIM":
                renderer.setAiming(down);
                if (up) {
                    renderer.setAiming(false);
                }
                break;
            case "CROUCH":
                renderer.setCrouching(down);
                if (up) {
                    renderer.setCrouching(false);
                }
                break;
            case "RUN":
                renderer.setRunning(down);
                if (up) {
                    renderer.setRunning(false);
                }
                break;
            case "RELOAD":
                if (down) {
                    renderer.reload();
                }
                break;
            case "SWITCH":
                if (down) {
                    renderer.switchWeapon();
                }
                break;
            case "JUMP":
                if (down) {
                    renderer.jump();
                }
                break;
            case "VIEW":
                if (down) {
                    renderer.toggleView();
                }
                break;
            default:
                break;
        }
        return true;
    }

    private boolean onGLTouch(View view, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            if (lookPointerId == INVALID_POINTER) {
                int index = event.getActionIndex();
                lookPointerId = event.getPointerId(index);
                lastLookX = event.getX(index);
                lastLookY = event.getY(index);
            }
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            int index = event.findPointerIndex(lookPointerId);
            if (index >= 0) {
                float x = event.getX(index);
                float y = event.getY(index);
                renderer.look(x - lastLookX, y - lastLookY);
                lastLookX = x;
                lastLookY = y;
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                || action == MotionEvent.ACTION_POINTER_UP) {
            int index = event.getActionIndex();
            if (index >= 0 && event.getPointerId(index) == lookPointerId) {
                lookPointerId = INVALID_POINTER;
            }
            return true;
        }
        return true;
    }

    private void showMainMenu() {
        menuMode = 0;
        menuLayout.setVisibility(View.VISIBLE);
        menuTitle.setText("OPERATION: SHADOW STRIKE");
        menuStatus.setText("READY");
        menuPrimary.setText("START");
        menuSecondary.setText("RESTART");
        menuSecondary.setVisibility(View.VISIBLE);
    }

    private void showPauseMenu() {
        if (renderer.isMissionEnded()) {
            showEndMenu();
            return;
        }
        menuMode = 1;
        renderer.setPaused(true);
        menuLayout.setVisibility(View.VISIBLE);
        menuTitle.setText("PAUSED");
        menuStatus.setText(renderer.getObjective());
        menuPrimary.setText("RESUME");
        menuSecondary.setText("RESTART");
        menuSecondary.setVisibility(View.VISIBLE);
    }

    private void showEndMenu() {
        menuMode = 2;
        renderer.setPaused(true);
        menuLayout.setVisibility(View.VISIBLE);
        menuTitle.setText(renderer.isVictory() ? "MISSION COMPLETE" : "GAME OVER");
        menuStatus.setText(renderer.getObjective());
        menuPrimary.setText("RESTART");
        menuSecondary.setText("QUIT");
        menuSecondary.setVisibility(View.VISIBLE);
    }

    private void onMenuPrimary() {
        if (menuMode == 1) {
            renderer.setPaused(false);
        } else {
            renderer.restart();
            renderer.setPaused(false);
        }
        menuLayout.setVisibility(View.GONE);
    }

    private void onMenuSecondary() {
        if (menuMode == 2) {
            finish();
            return;
        }
        renderer.restart();
        renderer.setPaused(false);
        menuLayout.setVisibility(View.GONE);
    }

    private void updateHud() {
        if (renderer == null || hudText == null) {
            return;
        }
        String reload = renderer.isReloading() ? "  RELOADING" : "";
        hudText.setText(String.format(Locale.US,
                "HP:%d  %s  AMMO:%d/%d%s\nENEMIES:%d  KILLS:%d  FPS:%d\n%s",
                renderer.getPlayerHP(), renderer.getWeaponName(), renderer.getAmmo(),
                renderer.getReserveAmmo(), reload, renderer.getEnemiesAlive(),
                renderer.getKills(), renderer.getFps(), renderer.getObjective()));
        if (renderer.isMissionEnded() && menuLayout.getVisibility() != View.VISIBLE) {
            showEndMenu();
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (glView != null) {
            glView.onPause();
        }
        if (renderer != null && !renderer.isMissionEnded()
                && menuLayout != null && menuLayout.getVisibility() != View.VISIBLE) {
            showPauseMenu();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (glView != null) {
            glView.onResume();
        }
    }

    @Override
    protected void onDestroy() {
        if (handler != null && hudUpdater != null) {
            handler.removeCallbacks(hudUpdater);
        }
        if (audio != null) {
            audio.release();
        }
        super.onDestroy();
    }
}
