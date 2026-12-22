/*
 * Copyright (C) 2018 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.lineageos.settings.dirac;

import android.content.Context;
import android.media.AudioManager;
import android.media.audiofx.AudioEffect;
import android.util.Log;

import java.util.function.Function;

/**
 * The Dirac effect of this process, shared by the settings page, the tile and the boot receiver.
 *
 * There must be only one: every new effect takes the control over Dirac from the older ones, and
 * their calls throw from then on. All methods are to be called on the main thread.
 */
public final class DiracUtils {

    private static final String TAG = "DiracUtils";

    private static DiracUtils sInstance;

    private DiracSound mDiracSound;
    private boolean mAudioServerDown;
    private Runnable mListener;

    /** The first call creates the effect and turns it on if the switch is on. */
    public static DiracUtils getInstance(Context context) {
        if (sInstance == null) {
            sInstance = new DiracUtils(context.getApplicationContext());
        }
        return sInstance;
    }

    private DiracUtils(Context context) {
        // The effect dies with audioserver: create it again when audioserver is back.
        context.getSystemService(AudioManager.class).setAudioServerStateCallback(
                context.getMainExecutor(), new AudioManager.AudioServerStateCallback() {
            @Override
            public void onAudioServerDown() {
                mAudioServerDown = true;
                release();
            }

            @Override
            public void onAudioServerUp() {
                mAudioServerDown = false;
                release();
                isDiracEnabled();
                notifyListener();
            }
        });
        isDiracEnabled();
    }

    /** The open settings page: the tile can turn Dirac on and off under it. */
    void setListener(Runnable listener) {
        mListener = listener;
    }

    /** Returns false if nothing was changed. */
    boolean setEnabled(boolean enable) {
        final boolean done = call(effect -> {
            setEffectEnabled(effect, enable);
            effect.setMusic(enable ? 1 : 0);
            return true;
        }, false);
        notifyListener();
        return done;
    }

    boolean isDiracEnabled() {
        return call(effect -> effect.getMusic() == 1, false);
    }

    void setLevel(String preset) {
        final String[] level = preset.split("\\s*,\\s*");
        call(effect -> {
            for (int band = 0; band < level.length; band++) {
                effect.setLevel(band, Float.valueOf(level[band]));
            }
            return null;
        }, null);
    }

    void setHeadsetType(int type) {
        call(effect -> {
            effect.setHeadsetType(type);
            return null;
        }, null);
    }

    /** Calls the effect; if it is gone or cannot be controlled, creates it again and retries once. */
    private <T> T call(Function<DiracSound, T> function, T fallback) {
        // Creating an effect without audioserver blocks for seconds.
        for (int attempt = 0; attempt < 2 && !mAudioServerDown; attempt++) {
            try {
                if (mDiracSound == null) {
                    create();
                }
                return function.apply(mDiracSound);
            } catch (RuntimeException e) {
                Log.w(TAG, "Dirac effect failed, attempt " + attempt, e);
                release();
            }
        }
        return fallback;
    }

    /**
     * The library keeps the switch (the "music" parameter) in a property, but a new effect always
     * starts disabled: without turning it on here the switch says "on" and nothing is processed.
     */
    private void create() {
        mDiracSound = new DiracSound(0, 0);
        if (mDiracSound.getMusic() == 1) {
            setEffectEnabled(mDiracSound, true);
        }
    }

    private void notifyListener() {
        if (mListener != null) {
            mListener.run();
        }
    }

    private void release() {
        if (mDiracSound != null) {
            mDiracSound.release();
            mDiracSound = null;
        }
    }

    private static void setEffectEnabled(DiracSound effect, boolean enable) {
        final int status = effect.setEnabled(enable);
        if (status != AudioEffect.SUCCESS) {
            throw new IllegalStateException("setEnabled(" + enable + ") returned " + status);
        }
    }
}
