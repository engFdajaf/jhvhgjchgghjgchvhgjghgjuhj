package com.soursenava.game;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

public class GameAudio {
    private final SoundPool soundPool;
    private final int shotSound;
    private final int reloadSound;
    private final int hitSound;
    private final int explosionSound;
    private final int impactSound;
    private float volume = 1.0f;

    public GameAudio(Context context) {
        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        soundPool = new SoundPool.Builder()
                .setMaxStreams(6)
                .setAudioAttributes(attributes)
                .build();
        shotSound = soundPool.load(context, R.raw.shot, 1);
        reloadSound = soundPool.load(context, R.raw.reload, 1);
        hitSound = soundPool.load(context, R.raw.hit, 1);
        explosionSound = soundPool.load(context, R.raw.explosion, 1);
        impactSound = soundPool.load(context, R.raw.impact, 1);
    }

    public void setVolume(float volume) {
        this.volume = Math.max(0f, Math.min(1f, volume));
    }

    public void playShot(int weaponIndex) {
        float pitch = weaponIndex == 2 ? 0.65f : weaponIndex == 1 ? 1.25f : 1.0f;
        soundPool.play(shotSound, volume, volume, 1, 0, pitch);
    }

    public void playReload() {
        soundPool.play(reloadSound, volume, volume, 1, 0, 1.0f);
    }

    public void playHit() {
        soundPool.play(hitSound, volume, volume, 1, 0, 1.0f);
    }

    public void playExplosion() {
        soundPool.play(explosionSound, volume, volume, 1, 0, 1.0f);
    }

    public void playImpact() {
        soundPool.play(impactSound, volume, volume, 1, 0, 1.0f);
    }

    public void release() {
        soundPool.release();
    }
}
