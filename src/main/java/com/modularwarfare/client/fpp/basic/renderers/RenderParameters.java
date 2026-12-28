package com.modularwarfare.client.fpp.basic.renderers;

import com.modularwarfare.client.ClientRenderHooks;
import com.modularwarfare.client.fpp.enhanced.renderers.RenderGunEnhanced;

import java.util.Arrays;
import java.util.HashSet;

public class RenderParameters {

    public static float adsSwitch = 0f;

    public static float sprintSwitch = 0f;
    public static float crouchSwitch = 0f;
    public static float reloadSwitch = 1f;
    public static float attachmentSwitch = 0f;

    public static float triggerPullSwitch;

    public static String lastModel = "";

    //Default minecraft smoothing tick
    public static float smoothing;

    public static float GUN_BALANCING_X = 0;
    public static float GUN_BALANCING_Y = 0;

    public static float GUN_CHANGE_Y = 0;

    public static float GUN_ROT_X = 0;
    public static float GUN_ROT_Y = 0;
    public static float GUN_ROT_Z = 0;

    public static float GUN_ROT_X_LAST = 0;
    public static float GUN_ROT_Y_LAST = 0;
    public static float GUN_ROT_Z_LAST = 0;

    public static float collideFrontDistance;

    // Recoil variables
    /**
     * The recoil applied to the player view by shooting
     */
    public static float playerRecoilPitch;
    public static float playerRecoilYaw;
    public static float playerRecoilPitch_LAST;
    public static float playerRecoilYaw_LAST;
    public static final float RECOIL_DECAY = 0.8f;
    private static int recoilTick;
    private static int shotTick;
    private static float framePhase, shotPhase, impulsePitch, impulseYaw, shotInterval;

    public static void beginRecoilFrame(float partialTicks) {
        framePhase = partialTicks;
    }

    public static void decayRecoil() {
        ++recoilTick;
        playerRecoilPitch_LAST = playerRecoilPitch;
        playerRecoilYaw_LAST = playerRecoilYaw;
        playerRecoilPitch *= RECOIL_DECAY;
        playerRecoilYaw *= RECOIL_DECAY;
    }

    // FireManager traces with the simulation values. At an extra tick boundary
    // the new visual impulse must start on the previous continuous curve.
    private static final org.joml.Vector2f beforeImpulse = new org.joml.Vector2f();

    public static void startRecoilImpulse(long cooldownMs) {
        sampleOpticRecoil(framePhase, playerRecoilYaw_LAST, playerRecoilPitch_LAST, beforeImpulse);
        shotInterval = cooldownMs / 50f;
        shotTick = recoilTick;
        shotPhase = framePhase;
        impulsePitch = playerRecoilPitch - beforeImpulse.y;
        impulseYaw = playerRecoilYaw - beforeImpulse.x;
    }

    public static void sampleOpticRecoil(float partialTicks, org.joml.Vector2f out) {
        sampleOpticRecoil(partialTicks, playerRecoilYaw, playerRecoilPitch, out);
    }

    /** The raw recoil already contains whole-tick decay. Evaluate only the fractional
     * part and ramp the last impulse over 22ms, independently of display frame rate. */
    private static void sampleOpticRecoil(float phase, float yaw, float pitch, org.joml.Vector2f out) {
        int ticks = recoilTick - shotTick;
        float fraction = phase - shotPhase;
        float elapsed = ticks + fraction;
        out.set(yaw, pitch);
        if (ticks >= 0 && elapsed < 0.44f) {
            float t = Math.max(0f, elapsed / 0.44f);
            float pending = (1f - t * t * (3f - 2f * t)) * (ticks == 0 ? 1f : RECOIL_DECAY);
            out.sub(impulseYaw * pending, impulsePitch * pending);
        }
        // Ease onto the expected decay at the next legal shot. Both halves
        // are monotone cubic Hermite segments with unit slope at the outer
        // ends and zero slope at the join. No reversal if the shot is late.
        float fromShot = elapsed - shotInterval;
        if (shotInterval >= 1.5f && Math.abs(fromShot) < 1.5f) {
            float bias = (float) Math.floor(shotPhase + shotInterval) - shotInterval;
            float width = Math.max(0.75f, 1.5f * Math.abs(bias));
            float u = Math.abs(fromShot) / width;
            if (u < 1f) {
                float blend = (1f - u) * (1f - u);
                fraction += blend * (bias * (1f + 2f * u) - fromShot);
            }
        }
        out.mul((float) Math.pow(RECOIL_DECAY, fraction));
    }

    public static float prevPitch = 0;
    public static float playerAntiRecoilFactor = 0;
    public static float playerAntiRecoilStartTime = 0;

    public static float rate;
    public static boolean phase;


    /**
     * The amount of compensation applied to recoil in order to bring it back to normal
     */
    public static float antiRecoilPitch;
    public static float antiRecoilYaw;

    /**
     * SWAY
     **/
    public static float SMOOTH_SWING;
    public static float VAL;
    public static float VAL2;
    public static float VALROT;
    public static float VALSPRINT;
    public static float VALSPRINT2;
    
    public static float CROSS_ROTATE=0;

    public static HashSet<String> partsWithAmmo = new HashSet<>(Arrays.asList("flashModel", "leftArmModel", "leftArmLayerModel", "leftArmSlimModel", "leftArmLayerSlimModel", "rightArmModel", "rightArmLayerModel", "rightArmSlimModel", "rightArmLayerSlimModel"));
    public static HashSet<String> partsWithoutAmmo = new HashSet<>(Arrays.asList("flashModel", "leftArmModel", "leftArmLayerModel", "leftArmSlimModel", "leftArmLayerSlimModel", "rightArmModel", "rightArmLayerModel", "rightArmSlimModel", "rightArmLayerSlimModel", "ammoModel"));

    public RenderParameters(){
        for(int i = 0; i< RenderGunEnhanced.BULLET_MAX_RENDER; i++) {
            partsWithAmmo.add("bulletModel_"+i);
        }
        for(int i=0;i<RenderGunEnhanced.BULLET_MAX_RENDER;i++) {
            partsWithoutAmmo.add("bulletModel_"+i);
        }
    }

    // Resets render modifiers
    public static void resetRenderMods() {
        RenderParameters.reloadSwitch = 0f;
        RenderParameters.sprintSwitch = 0f;
        RenderParameters.adsSwitch = 0f;
        RenderParameters.crouchSwitch = 0f;
        ClientRenderHooks.isAimingScope = false;
        ClientRenderHooks.isAiming = false;
    }

}
