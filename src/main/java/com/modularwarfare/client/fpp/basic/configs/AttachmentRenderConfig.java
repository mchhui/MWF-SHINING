package com.modularwarfare.client.fpp.basic.configs;


import com.modularwarfare.ModularWarfare;
import com.modularwarfare.common.guns.WeaponSoundType;
import com.modularwarfare.utility.SoundEntry;

import org.lwjgl.util.vector.Vector3f;

import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;

public class AttachmentRenderConfig {

    public String modelFileName = "";

    public AttachmentRenderConfig.Extra extra = new AttachmentRenderConfig.Extra();

    public AttachmentRenderConfig.Sight sight = new AttachmentRenderConfig.Sight();
    public AttachmentRenderConfig.Grip grip = new AttachmentRenderConfig.Grip();
    public AttachmentRenderConfig.Stock stock = new AttachmentRenderConfig.Stock();
    public AttachmentRenderConfig.Laser laser = new AttachmentRenderConfig.Laser();
    public AttachmentRenderConfig.Flashlight flashlight = new AttachmentRenderConfig.Flashlight();
    public AttachmentRenderConfig.Pistolgrip pistolgrip = new AttachmentRenderConfig.Pistolgrip();
    public AttachmentRenderConfig.Handguard handguard = new AttachmentRenderConfig.Handguard();

    public static class Extra {

        public float modelScale = 1.0f;
    }

    public static class Sight {
        //cache
        private transient float[] stageFovZoomRange = null;


        //倍率切换(滚轮切换) 默认关闭 可以指定初始倍率
        public float[] fovZoomStage = null;
        public int fovZoomStageIndex = 0;


        //无级倍率(滚轮切换) 默认关闭
        public float fovZoomMin = -1F;
        public float fovZoomMax = -1F;

        public float fovZoom = 1f;

        public float mouseSensitivityFactor = 1.0f;
        public float rectileScale = 1.0f;
        
        public float factorCrossScale = 0.2f;
        public String maskTexture="default_mask";
        // 控制 mask 纹理的采样方式,默认使用线性采样
        public boolean maskLinearSampling = true;
        public float maskSize=0.75f;
        public float uniformMaskRange=0.1f;
        public float uniformDrawRange=245f/1600;
        public float uniformStrength=3f;
        public float uniformScaleRangeY=1f;
        public float uniformScaleStrengthY=1f;
        public float uniformVerticality=0f;

        // 后坐力影响瞄准贴图位置的系数
        public float recoilOverlayFactor = 1.0f;

        // FOV optics can project the enhanced aim axis. The legacy pixel factor remains the fallback.
        public boolean alignRecoilToRay = false;

        /**
         * Atomic secondary RT max edge (px). Larger = sharper mirror. {@code 0} = auto
         * {@code clamp(min(displayW,displayH), 256, 1024)}. Zoom still uses {@link #fovZoom}
         * / stage / min-max — this field is resolution only.
         */
        public int mirrorRtMaxEdge = 0;

        public float[] GetStageFovZoomRange()
        {
            if(stageFovZoomRange!=null)return stageFovZoomRange;
            float max = Float.MIN_VALUE , min = Float.MAX_VALUE;
            for(float v : fovZoomStage)
            {
                max = Math.max(v,max);
                min = Math.min(min,v);
            }
            stageFovZoomRange = new float[]{min,max};
            return stageFovZoomRange;
        }

    }

    /** Marker-relative wrist, plus parent-local finger rotations. Quaternions are glTF XYZW. */
    public static class GripPose {
        public String contact;
        public Vector3f wrist;
        public float[] orientation;
        public HashMap<String, float[]> fingers;
    }

    public static class Grip {
        public HashMap<String, GripPose> poses;
        public Vector3f leftArmOffset = new Vector3f(0F, 0F, 0F);
    }

    public static class Pistolgrip {
        public float modelRecoilBackwardsFactor = 1.0f;
        public float modelRecoilUpwardsFactor = 1.0f;
        public float modelRecoilShakeFactor = 1.0f;
    }

    public static class Handguard {
        public float modelRecoilBackwardsFactor = 1.0f;
        public float modelRecoilUpwardsFactor = 1.0f;
        public float modelRecoilShakeFactor = 1.0f;
    }
    
    public static class Stock {
        public float modelRecoilBackwardsFactor = 1.0f;
        public float modelRecoilUpwardsFactor = 1.0f;
        public float modelRecoilShakeFactor = 1.0f;
    }

    public static class Laser {
        public float[] laserColor = {1.0f, 0.0f, 0.0f};
        public float laserAlpha = 1.0f;
        public double maxDistance = 100f;
        public float dotSize = 2.0f;
    }

    /** Atomic 射灯；线性 RGB。firstPerson/thirdPerson 为偏移与旋转微调。 */
    public static class Flashlight {
        public float[] color = {1.0f, 0.95f, 0.85f};
        /** Deferred surface spot intensity (linear). */
        public float intensity = 5.0f;
        public float range = 28.0f;
        public float innerDeg = 10.0f;
        public float outerDeg = 26.0f;
        /**
         * Air-beam multiplier only ({@code AtomicLightSpec.withBeamFactor}); does not change surface
         * lighting. {@code 0} disables beams; {@code 1} matches intensity.
         */
        public float beamFactor = 0.2f;
        /**
         * Skip near entity casters in this light's shadow fill (Atomic API-001).
         * Flashlight defaults off — wall clip is handled by MWF LOS ray, not this flag.
         */
        public boolean nearGeometryCull = false;
        /**
         * GLTF node on this flashlight attachment used as the light origin.
         * When missing, GunNodeWorld falls back to the gun {@code flashlightOriginNode}.
         */
        public String originNode = "mwf_flashlight_point";
        public ViewTune firstPerson = new ViewTune();
        public ViewTune thirdPerson = new ViewTune();

        public static class ViewTune {
            public Vector3f posOffset = new Vector3f(0F, 0F, 0F);
            public Vector3f rotOffset = new Vector3f(0F, 0F, 0F);
        }
    }

    
    public void init() {
        //sight.maskTextureLocation=new ResourceLocation(sight.maskTexture);
    }
}