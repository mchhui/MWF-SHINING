package com.modularwarfare.client.fpp.enhanced.animation;

import com.modularwarfare.ModularWarfare;
import com.modularwarfare.client.ClientEventHandler;
import com.modularwarfare.client.ClientProxy;
import com.modularwarfare.client.ClientRenderHooks;
import com.modularwarfare.client.fpp.basic.animations.ReloadType;
import com.modularwarfare.client.fpp.basic.renderers.RenderParameters;
import com.modularwarfare.client.fpp.enhanced.AnimationType;
import com.modularwarfare.client.fpp.enhanced.AnimationType.AnimationTypeJsonAdapter;
import com.modularwarfare.client.fpp.enhanced.configs.EnhancedRenderConfig;
import com.modularwarfare.client.fpp.enhanced.configs.EnhancedRenderConfig.DynamicTextureConfig;
import com.modularwarfare.client.fpp.enhanced.configs.GunEnhancedRenderConfig;
import com.modularwarfare.client.fpp.enhanced.renderers.RenderGunEnhanced;
import com.modularwarfare.client.gui.GuiGunModify;
import com.modularwarfare.client.handler.ClientTickHandler;
import com.modularwarfare.client.input.KeyBindingUtil;
import com.modularwarfare.client.view.AutoSwitchToFirstView;
import com.modularwarfare.common.guns.*;
import com.modularwarfare.common.grenades.GrenadeType;
import com.modularwarfare.common.grenades.ItemGrenade;
import com.modularwarfare.common.network.PacketGunTransform;
import com.modularwarfare.utility.maths.Interpolation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.lwjgl.input.Mouse;
import mchhui.hegltf.PoseTransition;

public class AnimationController {
    /**
     * 动画控制器动画机
     * */
    public final EntityLivingBase player;

    private EnhancedRenderConfig config;

    private ActionPlayback playback;

    public double DEFAULT;
    public double DRAW;
    public double TAKEDOWN;
    public double ADS;
    public double RELOAD;
    public double SPRINT;
    private double sprintProgress;
    private PoseTransition baseTransition;

    public PoseTransition getBaseTransition() {
        return baseTransition;
    }

    private void configureTransitions() {
        baseTransition = null;
        if (!(config instanceof GunEnhancedRenderConfig)) return;
        for (Map.Entry<AnimationType, EnhancedRenderConfig.Animation> e : config.animations.entrySet()) {
            // Aim and sprint are layers, not actions played by ActionPlayback.
            if (e.getKey() == AnimationType.SPRINT || e.getKey() == AnimationType.AIM) continue;
            EnhancedRenderConfig.Animation clip = e.getValue();
            if (clip != null && (clip.fadeFrames(true) > 0 || clip.fadeFrames(false) > 0)) {
                baseTransition = new PoseTransition();
                break;
            }
        }
    }
    public double SPRINT_LOOP;
    public double SPRINT_RANDOM;
    public double INSPECT=1;
    public double FIRE;
    public double GRENADE_THROW;
    public double MODE_CHANGE;
    public double CUSTOM=1;
    public double TRANSFORM=1;
    
    public double POST_SMOKE=0;
    public double EJECTION_SMOKE=0;
    public double FIRE_FLASH=0;
    public double SHELL_UPDATE=0;
    
    public double PANEL_LOGO=0;
    public double PANEL_AMMO=0;
    public double PANEL_RELOAD=0;
    public double PANEL_INSPECT=0;

    
    public long sprintCoolTime=0;
    public long sprintLoopCoolTime=0;

    public int oldCurrentItem;
    public ItemStack oldItemstack;
    public boolean isJumping=false;
    
    public boolean nextResetDefault=false;

    public boolean hasPlayedDrawSound = true;
    public boolean hasPlayedTakedownSound = true;
    public boolean hasPlayedTransformSound = true;
    public ISound inspectSound=null;
    public ISound transformSound = null;
    public String customAnimation="null";
    public double startTime;
    public double endTime;
    public double customAnimationSpeed=1;
    public boolean customAnimationHold;
    public double customLoopStart = -1, customLoopEnd = -1;
    public boolean customAnimationReload=false;
    public boolean customAnimationFire=false;
    
    public DynamicTextureConfig lastAmmoCfg;
    
    public static ISound drawSound=null;

    public String pendingTransformGun = null;
    private boolean keepTransformAnimation=false;
    private int keepTransformTargetState=0;
    private boolean avoidDrawAnimation=false;
    private static UUID transformVersionUUID=null;

    private boolean drawSoundSkipFlag = false;

    private static AnimationType[] RELOAD_TYPE =
        new AnimationType[] {AnimationType.PRE_LOAD, AnimationType.LOAD, AnimationType.POST_LOAD,
            AnimationType.PRE_UNLOAD, AnimationType.UNLOAD, AnimationType.POST_UNLOAD, AnimationType.PRE_RELOAD,
            AnimationType.PRE_RELOAD_EMPTY, AnimationType.RELOAD_FIRST, AnimationType.RELOAD_SECOND,
            AnimationType.RELOAD_FIRST_EMPTY, AnimationType.RELOAD_SECOND_EMPTY, AnimationType.RELOAD_FIRST_QUICKLY,
            AnimationType.RELOAD_SECOND_QUICKLY, AnimationType.POST_RELOAD, AnimationType.POST_RELOAD_EMPTY,};
    
    private static AnimationType[] FIRE_TYPE=new AnimationType[] {
            AnimationType.FIRE,AnimationType.FIRE_LAST, AnimationType.FIRE_ADS, AnimationType.FIRE_LAST_ADS,
            AnimationType.PRE_FIRE, AnimationType.POST_FIRE, AnimationType.POST_FIRE_EMPTY, AnimationType.PRE_FIRE_ADS, AnimationType.POST_FIRE_ADS, AnimationType.POST_FIRE_ADS_EMPTY,
    };
    
    private static AnimationType[] GRENADE_THROW_TYPE =
        new AnimationType[] {AnimationType.PRE_THROW, AnimationType.THROW_FIRST, AnimationType.THROW_SECOND, AnimationType.POST_THROW, AnimationType.PRE_THROW_LOW, AnimationType.THROW_FIRST_LOW, AnimationType.THROW_SECOND_LOW, AnimationType.POST_THROW_LOW,};

    private static AnimationType[] TRANSFORM_TYPE =
        new AnimationType[] {AnimationType.TRANSFORM_0, AnimationType.TRANSFORM_1, AnimationType.TRANSFORM_2, AnimationType.TRANSFORM_3, AnimationType.TRANSFORM_4};
        
    public AnimationController(EntityLivingBase player,EnhancedRenderConfig config){
        this.config = config;
        configureTransitions();
        this.playback = new ActionPlayback(this,config);
        this.playback.action = AnimationType.DRAW;
        this.player = player;
        if(player!=null&&config!=null) {
            updateActionAndTime();
        }
    }
    
    public void reset(boolean resetSprint) {
        DEFAULT=0;
        DRAW=0f;
        hasPlayedDrawSound = false;
        hasPlayedTakedownSound=false;
        hasPlayedTransformSound = false;
        ADS=0;
        RELOAD=0;
        if (baseTransition != null) baseTransition.clear();
        if(resetSprint) {
            sprintProgress = 0;
            SPRINT=0;
        }
        SPRINT_LOOP=0;
        INSPECT=1;
        TRANSFORM=1;
        if(inspectSound!=null) {
            Minecraft.getMinecraft().getSoundHandler().stopSound(inspectSound);
            inspectSound=null;
        }
        if(drawSound!=null) {
            Minecraft.getMinecraft().getSoundHandler().stopSound(drawSound);
            drawSound=null;
        }
        if(transformSound!=null) {
            Minecraft.getMinecraft().getSoundHandler().stopSound(transformSound);
            transformSound=null;
        }
        FIRE=0;
        MODE_CHANGE=1;
        EJECTION_SMOKE=0;
        POST_SMOKE=0;
        CUSTOM=1;
        PANEL_LOGO=0;
        updateActionAndTime();
    }
    
    public void resetView() {
        INSPECT=1;
        MODE_CHANGE=1;
    }

    public void onTickRender(float stepTick) {
        if(config==null) {
            return;
        }
        long time=System.currentTimeMillis();
        // ClientTickHandler expresses animation time in 60 steps per second.
        double elapsedSeconds = stepTick / 60.0;
        if (baseTransition != null) baseTransition.advance(elapsedSeconds);
        EnhancedStateMachine anim = ClientRenderHooks.getEnhancedAnimMachine(player);
        float moveDistance=player.distanceWalkedModified-player.prevDistanceWalkedModified;
        double speedFactor=Math.sqrt((player.posX-player.prevPosX)*(player.posX-player.prevPosX)+(player.posY-player.prevPosY)*(player.posY-player.prevPosY)+(player.posZ-player.prevPosZ)*(player.posZ-player.prevPosZ))/0.21;
        
        /** TRANSFORM **/
        if(TRANSFORM < 1F) {
            double transformSpeed = 1.0;
            int targetState = 0;
            String pendingGun = pendingTransformGun;
            
            if(pendingGun != null) {
                ItemGun targetGun = ModularWarfare.gunTypes.get(pendingGun);
                if(targetGun != null) {
                    for(Map.Entry<Integer, String> entry : targetGun.type.transformations.entrySet()) {
                        if(entry.getValue().equals(pendingGun)) {
                            targetState = entry.getKey();
                            break;
                        }
                    }
                }
            }
            
            AnimationType transformType = AnimationType.valueOf("TRANSFORM_" + targetState);
            
            if(config.animations.containsKey(transformType)) {
                transformSpeed = config.animations.get(transformType).getSpeed(config.FPS) * stepTick;
            }
            TRANSFORM = Math.max(0, TRANSFORM + transformSpeed);
        }

        /** DEFAULT **/
        double defaultSpeed = config.animations.get(AnimationType.DEFAULT).getSpeed(config.FPS) * stepTick;
        if(playback.action==AnimationType.DEFAULT_EMPTY) {
            defaultSpeed = config.animations.get(AnimationType.DEFAULT_EMPTY).getSpeed(config.FPS) * stepTick;
        }
        if(DEFAULT==0&&DRAW==1) {
            if (player.getHeldItemMainhand().getItem() instanceof ItemGun && player instanceof EntityPlayer) {
                GunType type=((ItemGun)player.getHeldItemMainhand().getItem()).type;
                if(playback.action==AnimationType.DEFAULT_EMPTY) {
                    type.playClientSound((EntityPlayer)player, WeaponSoundType.IdleEmpty);
                }else {
                    type.playClientSound((EntityPlayer)player, WeaponSoundType.Idle);
                }
            } else if (player.getHeldItemMainhand().getItem() instanceof ItemGrenade) {
                GrenadeType type = ((ItemGrenade)player.getHeldItemMainhand().getItem()).type;
                type.playClientSound((EntityPlayer)player, WeaponSoundType.GrenadeIdle);
            }
        }
        DEFAULT = Math.max(0F,DEFAULT + defaultSpeed);
        if(DEFAULT>1) {
            DEFAULT=0;
        }
        
        /** DRAW **/
        double drawSpeed = config.animations.get(AnimationType.DRAW).getSpeed(config.FPS) * stepTick;
        if(playback.action==AnimationType.DRAW_EMPTY) {
            drawSpeed = config.animations.get(AnimationType.DRAW_EMPTY).getSpeed(config.FPS) * stepTick;
        }
        DRAW = Math.max(0, DRAW + drawSpeed);
        if(DRAW>1F) {
            DRAW=1F;
//            if(drawSound!=null) {
//                Minecraft.getMinecraft().getSoundHandler().stopSound(drawSound);
//                drawSound=null;
//            }
        }
        if(TAKEDOWN>0) {
            double takedownSpeed = 1;
            if(config.animations.get(AnimationType.TAKEDOWN)!=null) {
                if(!isDrawing()) {
                    takedownSpeed = config.animations.get(AnimationType.TAKEDOWN).getSpeed(config.FPS) * stepTick;
                }
            }
            if(config.animations.get(AnimationType.TAKEDOWN_EMPTY)!=null) {
                if(playback.action==AnimationType.TAKEDOWN_EMPTY) {
                    if(!isDrawing()) {
                        takedownSpeed = config.animations.get(AnimationType.TAKEDOWN_EMPTY).getSpeed(config.FPS) * stepTick;
                    }
                }  
            }
            if(player.getHeldItemMainhand().getItem() instanceof ItemGun) {
                GunType type = ((ItemGun)player.getHeldItemMainhand().getItem()).type;
                if(type.drawForce) {
                    if(DRAW<1) {
                        takedownSpeed=0;  
                    }
                }
            }
            TAKEDOWN-=takedownSpeed;
            if(TAKEDOWN<=0) {
                TAKEDOWN=0;
                ClientRenderHooks.currentGun=-1;
                resetClientController();
                return;
            }
        }
        if(TAKEDOWN<=0) {
            TAKEDOWN=0;
        }
//        System.out.println(INSPECT);
        /** INSPECT **/
        if (INSPECT == 0) {

            if (DRAW < 1.0) {
                INSPECT = 1.0;
                return;
            }

            if (player.getHeldItemMainhand().getItem() instanceof ItemGun&&player==Minecraft.getMinecraft().player) {
                
                if(inspectSound!=null) {
                    Minecraft.getMinecraft().getSoundHandler().stopSound(inspectSound);
                    inspectSound=null;
                }
                
                GunType type = ((ItemGun)player.getHeldItemMainhand().getItem()).type;
                SoundEvent se = type.getSound((EntityPlayer)player, WeaponSoundType.Inspect);
                if (!ItemGun.hasNextShot(player.getHeldItemMainhand())
                    && ((ItemGun)player.getHeldItemMainhand().getItem()).type
                        .hasWeaponSound(WeaponSoundType.InspectEmpty)) {
                    se = type.getSound((EntityPlayer)player, WeaponSoundType.InspectEmpty);
                }
                if(se!=null) {
                    inspectSound=PositionedSoundRecord.getRecord(se, 1, 1);
                    Minecraft.getMinecraft().getSoundHandler().playSound(inspectSound);  
                }
            } else if (player.getHeldItemMainhand().getItem() instanceof ItemGrenade && player == Minecraft.getMinecraft().player) {
                GrenadeType type = ((ItemGrenade)player.getHeldItemMainhand().getItem()).type;
                SoundEvent se = type.getSound((EntityPlayer)player, WeaponSoundType.Inspect);
                if(se != null) {
                    inspectSound = PositionedSoundRecord.getRecord(se, 1, 1);
                    Minecraft.getMinecraft().getSoundHandler().playSound(inspectSound);  
                }
            }
            
            PANEL_INSPECT=0;
        }
        if(INSPECT == 1) {
            if(inspectSound!=null) {
                Minecraft.getMinecraft().getSoundHandler().stopSound(inspectSound);
                inspectSound=null;
            }
        }
        if(!config.animations.containsKey (AnimationType.INSPECT)) {
            INSPECT=1;
        }else {
            double modeChangeVal = config.animations.get(AnimationType.INSPECT).getSpeed(config.FPS) * stepTick;
            if(playback.action==AnimationType.INSPECT_EMPTY) {
                modeChangeVal = config.animations.get(AnimationType.INSPECT_EMPTY).getSpeed(config.FPS) * stepTick;
            }
            INSPECT+=modeChangeVal;
            if(INSPECT>=1) {
                INSPECT=1;
            }
        }
        if(CUSTOM<1) {
            try {
                AnimationType type=AnimationTypeJsonAdapter.fromString(customAnimation);  
                CUSTOM+=customAnimationSpeed*config.animations.get(type).getSpeed(config.FPS) * stepTick;
            }catch(Exception e) {
                double a=(endTime/config.FPS)-(startTime/config.FPS);
                if(a<=0) {
                    a=1;
                }
                CUSTOM+=customAnimationSpeed/a*stepTick;
            }
            if(CUSTOM>=1) {
                if (customAnimationHold && customAnimation.isEmpty()) {
                    if (customLoopStart >= 0 && customLoopEnd > customLoopStart) {
                        double overflow = (CUSTOM - 1) * (endTime - startTime);
                        startTime = customLoopStart; endTime = customLoopEnd;
                        CUSTOM = (overflow % (endTime - startTime)) / (endTime - startTime);
                    } else CUSTOM = Math.nextDown(1.0);
                } else CUSTOM=1;
            }
        }
        if(player==Minecraft.getMinecraft().player) {
            if(POST_SMOKE>0) {
                if(POST_SMOKE<1) {
                    RenderGunEnhanced.postSmokeTp=(float)(1-POST_SMOKE);
                    if(Math.abs(player.moveStrafing)>0) {
                        RenderGunEnhanced.postSmokeAlpha-=0.005*Math.abs(player.moveStrafing)*speedFactor*stepTick;
                        RenderGunEnhanced.postSmokeWind+=0.01*Math.abs(player.moveStrafing)*speedFactor*stepTick;
                    }else {
                        if(player.moveForward>0) {
                            POST_SMOKE-=0.01*player.moveForward*speedFactor*stepTick;
                        }
                        if(player.moveForward<0&&POST_SMOKE<0.9) {
                            RenderGunEnhanced.postSmokeAlpha-=0.005*(-player.moveForward)*speedFactor*stepTick;
                            POST_SMOKE-=0.01*(-player.moveForward)*speedFactor*stepTick;
                        }
                    }
                    if(Math.abs(player.moveVertical)>0) {
                        RenderGunEnhanced.postSmokeAlpha-=0.005*Math.abs(player.moveVertical)*speedFactor*stepTick;
                    }
                    if(Math.abs(player.motionY)>0) {
                        RenderGunEnhanced.postSmokeAlpha-=0.005*Math.abs(player.motionY)*speedFactor*stepTick;
                    }
                    if(Math.abs(ClientEventHandler.mouseDX)>0) {
                        RenderGunEnhanced.postSmokeAlpha-=0.004*Math.abs(ClientEventHandler.mouseDX)*Minecraft.getMinecraft().gameSettings.mouseSensitivity*stepTick;
                        POST_SMOKE-=0.004*Math.abs(ClientEventHandler.mouseDX)*Minecraft.getMinecraft().gameSettings.mouseSensitivity*stepTick;
                    }
                    double a=-0.15f*player.moveForward*speedFactor*stepTick;
                    double b=+0.08f*player.moveStrafing*speedFactor*stepTick;
                    a+=0.08f*ClientEventHandler.mouseDY*Minecraft.getMinecraft().gameSettings.mouseSensitivity*stepTick;
                    a-=0.06f*Math.abs(ClientEventHandler.mouseDX)*Minecraft.getMinecraft().gameSettings.mouseSensitivity*stepTick;
                    b-=0.08f*ClientEventHandler.mouseDX*Minecraft.getMinecraft().gameSettings.mouseSensitivity*stepTick;
                    for(int i=0;i<=RenderGunEnhanced.diversion;i++) {
                        RenderGunEnhanced.forward_joint[i]+=0.2*a*i/RenderGunEnhanced.diversion;
                        RenderGunEnhanced.strafing_joint[i]+=0.2*b*Math.sin(i/RenderGunEnhanced.diversion*2.9/2);
                    }
                }
                POST_SMOKE-=0.006*stepTick;
                POST_SMOKE-=0.003*Math.cos(RenderGunEnhanced.postSmokeTp*3.14/2)*stepTick;
                if(POST_SMOKE<=0) {
                    RenderGunEnhanced.postSmokeAlpha=0;
                }
            }
            if(RenderGunEnhanced.postSmokeAlpha<=0) {
                RenderGunEnhanced.postSmokeAlpha=0;
                POST_SMOKE=0;
            }
            if(POST_SMOKE<=0) {
                POST_SMOKE=0;
                RenderGunEnhanced.postSmokeTp=0;
            }
            if(EJECTION_SMOKE>0) {
                EJECTION_SMOKE-=0.1*stepTick;
            }
            if(EJECTION_SMOKE<=0) {
                EJECTION_SMOKE=0;
            }
            RenderGunEnhanced.ejectionTp=(float)(1-EJECTION_SMOKE);
        }
        FIRE_FLASH-=0.6*stepTick;
        if(FIRE_FLASH<=0) {
            anim.flashCount++;
            if(anim.flashCount>1000) {
                anim.flashCount=0;
            }
            FIRE_FLASH=1;
        }
        
        SHELL_UPDATE-=stepTick;
        if(SHELL_UPDATE<=0) {
            for(int i=0;i<RenderGunEnhanced.shellEffects.length;i++) {
                if(RenderGunEnhanced.shellEffects[i]==null) {
                    continue;
                }
                RenderGunEnhanced.shellEffects[i].pos.x+=RenderGunEnhanced.shellEffects[i].vec.x;
                RenderGunEnhanced.shellEffects[i].pos.y+=RenderGunEnhanced.shellEffects[i].vec.y;
                RenderGunEnhanced.shellEffects[i].pos.z+=RenderGunEnhanced.shellEffects[i].vec.z;
                RenderGunEnhanced.shellEffects[i].vec.y-=0.08;
                RenderGunEnhanced.shellEffects[i].rot.x+=2;
                RenderGunEnhanced.shellEffects[i].rot.z+=5;
                RenderGunEnhanced.shellEffects[i].rot.y+=2;
            }
            SHELL_UPDATE=1;
        }
        if(config instanceof GunEnhancedRenderConfig) {
            GunEnhancedRenderConfig guncfg=(GunEnhancedRenderConfig)config;
            if(guncfg.extra.panelLogo!=null) {
                PANEL_LOGO+=(1d/(guncfg.extra.panelLogo.frameCount/(double)(guncfg.extra.panelLogo.FPS/60d)))*stepTick;
                if(PANEL_LOGO>1) {
                    PANEL_LOGO=1;
                }
            }else {
                PANEL_LOGO=1;
            }
            if(guncfg.extra.panelReload!=null) {
                PANEL_RELOAD+=(1d/(guncfg.extra.panelReload.frameCount/(double)(guncfg.extra.panelReload.FPS/60d)))*stepTick;
                if(PANEL_RELOAD>1) {
                    PANEL_RELOAD=0;
                }
            }else {
                PANEL_RELOAD=1;
            }
            if(guncfg.extra.panelInspect!=null) {
                PANEL_INSPECT+=(1d/(guncfg.extra.panelInspect.frameCount/(double)(guncfg.extra.panelInspect.FPS/60d)))*stepTick;
                if(PANEL_INSPECT>1) {
                    PANEL_INSPECT=1;
                }
            }else {
                PANEL_INSPECT=1;
            }
            if(lastAmmoCfg!=null) {
                PANEL_AMMO+=(1d/(lastAmmoCfg.frameCount/(double)(lastAmmoCfg.FPS/60d)))*stepTick;
                if(PANEL_AMMO>1) {
                    PANEL_AMMO=0;
                }
            }else {
                PANEL_AMMO=1;
            }  
        }
//        System.out.println(customAnimationSpeed);
        if(config instanceof GunEnhancedRenderConfig) {
            /** ADS **/
            boolean aimChargeMisc = ClientRenderHooks.getEnhancedAnimMachine(player).reloading;
            double adsSpeed = config.animations.get(AnimationType.AIM).getSpeed(config.FPS) * stepTick;
            if (player.getHeldItemMainhand().getItem() instanceof ItemGun && player instanceof EntityPlayer) {
                if (GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND),
                    AttachmentPresetEnum.Stock) != null) {
                    ItemAttachment stockAttachment =
                        (ItemAttachment)GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND),
                            AttachmentPresetEnum.Stock).getItem();
                    adsSpeed*=stockAttachment.type.stock.aimSpeedFactor;
                }
                if (GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND),
                    AttachmentPresetEnum.Laser) != null) {
                    ItemAttachment laserAttachment =
                        (ItemAttachment)GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND),
                            AttachmentPresetEnum.Laser).getItem();
                    adsSpeed*=laserAttachment.type.laser.aimSpeedFactor;
                }
                if (GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND),
                    AttachmentPresetEnum.Sight) != null) {
                    ItemAttachment sightAttachment =
                        (ItemAttachment)GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND),
                            AttachmentPresetEnum.Sight).getItem();
                    adsSpeed*=sightAttachment.type.sight.aimSpeedFactor;
                }
                if (GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND),
                    AttachmentPresetEnum.Pistolgrip) != null) {
                    ItemAttachment pistolgripAttachment =
                        (ItemAttachment)GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND),
                            AttachmentPresetEnum.Pistolgrip).getItem();
                    adsSpeed*=pistolgripAttachment.type.pistolgrip.aimSpeedFactor;
                }
                if (GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND),
                    AttachmentPresetEnum.Handguard) != null) {
                    ItemAttachment handguardAttachment =
                        (ItemAttachment)GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND),
                            AttachmentPresetEnum.Handguard).getItem();
                    adsSpeed*=handguardAttachment.type.handguard.aimSpeedFactor;
                }
            }
            double val = 0;
            if (RenderParameters.collideFrontDistance == 0 && Minecraft.getMinecraft().inGameHasFocus
                && !com.modularwarfare.api.ClientWeaponVisualAPI.isSkillAimBlocked()
                && (Mouse.isButtonDown(1)||AutoSwitchToFirstView.getAutoAimLock()) && !aimChargeMisc && INSPECT == 1F) {
                val = ADS + adsSpeed * (2 - ADS);
            } else {
                val = ADS - adsSpeed * (1 + ADS);
            }
            if(player==Minecraft.getMinecraft().player) {
                RenderParameters.adsSwitch = (float)ADS;  
            }
            
            if(!isDrawing() && !isTakedown()) {
                ADS = Math.max(0, Math.min(1, val));
            }else {
                ADS = 0;
            }
        }else {
            ADS=0;
        }
        
        if(!anim.shooting) {
            FIRE=0;
        }
        
        if(!anim.reloading) {
            RELOAD=0;
        }

        if(!anim.throwing) {
            GRENADE_THROW=0;
        }
        /**
         * Sprinting
         */
        if(player instanceof EntityPlayerSP) {
            if(((EntityPlayerSP)player).movementInput.jump) {
                isJumping=true;
            }else if(player.onGround) {
                isJumping=false;
            }  
        }

        boolean flag=(player.onGround||player.fallDistance<2f)&&!isJumping;

        EnhancedRenderConfig.Animation sprintClip = config.animations.get(AnimationType.SPRINT);
        GunEnhancedRenderConfig.Sprint layer = config instanceof GunEnhancedRenderConfig
                ? ((GunEnhancedRenderConfig)config).sprint : null;
        boolean timedSprint = layer != null && sprintClip != null && config.FPS > 0
                && (sprintClip.fadeFrames(true) >= 0 || sprintClip.fadeFrames(false) >= 0);
        if (timedSprint) {
            boolean firing = anim.shooting || FIRE > 0 || anim.gunRecoil > 0.1F;
            boolean aiming = ADS > 0;
            boolean enter = player.isSprinting() && moveDistance > 0.05 && flag
                    && !aiming && !firing && !anim.reloading && RELOAD <= 0 && INSPECT >= 1
                    && TAKEDOWN <= 0 && TRANSFORM >= 1 && DRAW >= 1 && CUSTOM >= 1;
            double frames = sprintClip.fadeFrames(enter);
            if (frames < 0) frames = sprintClip.fadeFrames(!enter);
            if (!enter) {
                double override = firing ? layer.fadeOutToFire : aiming ? layer.fadeOutToAim
                        : !flag ? layer.fadeOutToJump : -1;
                if (override >= 0 && Double.isFinite(override)) frames = override;
            }
            sprintProgress = PoseTransition.slide(sprintProgress, enter, elapsedSeconds, frames / config.FPS);
            SPRINT = PoseTransition.ease(sprintProgress);
        } else {
            double sprintSpeed = Math.sin(SPRINT * 3.14) * 0.09f;
            if (sprintSpeed < 0.03f) {
                sprintSpeed = 0.03f;
            }
            sprintSpeed *= stepTick;
            double sprintValue = 0;
            if (player.isSprinting() && moveDistance > 0.05 && flag) {
                if (time > sprintCoolTime) {
                    sprintValue = SPRINT + sprintSpeed;
                }
            } else {
                sprintCoolTime = time + 100;
                sprintValue = SPRINT - sprintSpeed;
            }
            if (anim.gunRecoil > 0.1F || ADS > 0.8 || RELOAD > 0 || INSPECT < 1 || TAKEDOWN > 0 || TRANSFORM < 1) {
                sprintValue = SPRINT - sprintSpeed * 2.5f;
            }
            SPRINT = Math.max(0, Math.min(1, sprintValue));
        }

        /** SPRINT_LOOP **/
        if (!config.animations.containsKey(AnimationType.SPRINT)) {
            SPRINT_LOOP = 0;
            SPRINT_RANDOM = 0;
        } else {
            double sprintLoopSpeed = config.animations.get(AnimationType.SPRINT).getSpeed(config.FPS) * stepTick
                    * (moveDistance / 0.15f);
            boolean flagSprintRand = false;
            if (flag) {
                if (time > sprintLoopCoolTime) {
                    if (player.isSprinting()) {
                        SPRINT_LOOP += sprintLoopSpeed;
                        SPRINT_RANDOM += sprintLoopSpeed;
                        flagSprintRand = true;
                    }
                }
            } else {
                sprintLoopCoolTime = time + 100;
            }
            if (!flagSprintRand) {
                SPRINT_RANDOM -= config.animations.get(AnimationType.SPRINT).getSpeed(config.FPS) * 3 * stepTick;
            }
            if (SPRINT_LOOP > 1) {
                SPRINT_LOOP = timedSprint ? SPRINT_LOOP % 1 : 0;
            }
            if (SPRINT_RANDOM > 1) {
                SPRINT_RANDOM = 0;
            }
            if (SPRINT_RANDOM < 0) {
                SPRINT_RANDOM = 0;
            }
            if (Double.isNaN(SPRINT_RANDOM)) {
                SPRINT_RANDOM = 0;
            }
        }
        /** MODE CHANGE **/
        if(!config.animations.containsKey (AnimationType.MODE_CHANGE)) {
            MODE_CHANGE=1;
        }else {
            double modeChangeVal = config.animations.get(AnimationType.MODE_CHANGE).getSpeed(config.FPS) * stepTick;
            MODE_CHANGE+=modeChangeVal;
            if(MODE_CHANGE>=1) {
                MODE_CHANGE=1;
            }
        }
        
        ClientRenderHooks.getEnhancedAnimMachine(player).onRenderTickUpdate(stepTick);  

        updateActionAndTime();
    }
    
    public AnimationType getPlayingAnimation() {
        return this.playback.action;
    }
    
    public void updateCurrentItem() {
        if(config==null) {
            return;
        }
        if(!(player instanceof EntityPlayer)) {
            return;
        }
        ItemStack stack = player.getHeldItemMainhand();
        int currentItem=((EntityPlayer)player).inventory.currentItem;
        Item item = stack.getItem();
        if (item instanceof ItemGun) {
            final GunType type = ((ItemGun) item).type;
            final boolean shouldDisableSprint = (
                !type.allowAimingSprint && ADS > 0.2F
                || !type.allowReloadingSprint && RELOAD > 0.0F
                || !type.allowFiringSprint && FIRE > 0.0F
            );
            KeyBindingUtil.disableSprinting(shouldDisableSprint);
            if (shouldDisableSprint) {
                player.setSprinting(false);
            }
            if (ADS == 1) {
                if (!ClientRenderHooks.isAiming) {
                    ClientRenderHooks.isAiming = true;
                }
            } else {
                if (ClientRenderHooks.isAiming) {
                    ClientRenderHooks.isAiming = false;
                }
                if (ClientRenderHooks.isAimingScope) {
                    ClientRenderHooks.isAimingScope = false;
                }
            }
        }
        boolean resetFlag=false;
        //切换格子要重置
        if(oldCurrentItem != currentItem){
            resetFlag=true;
            oldCurrentItem = currentItem;
        }
        //之前是空手要重置
        if(oldItemstack != stack) {
            if(oldItemstack==null||oldItemstack.isEmpty()) {
                resetFlag=true;
            }
            oldItemstack=stack;
        }
        if(player==Minecraft.getMinecraft().player) {
            if(ClientRenderHooks.currentGun!=-1) {
                if(currentItem!=ClientRenderHooks.wannaSlot&&ClientRenderHooks.wannaSlot!=-1) {
                    if(TAKEDOWN==0) {
                        TAKEDOWN=1;
                    }
                }  
            }
        }
        if(resetFlag) {
            reset(true);
        }
    }
    
    public void updateAction() {
        EnhancedStateMachine anim = ClientRenderHooks.getEnhancedAnimMachine(player);
        boolean flag=nextResetDefault;
        nextResetDefault=false;
        if (CUSTOM < 1F) {
            resetView();
            this.playback.action = AnimationType.CUSTOM;
        }else if(keepTransformAnimation) {
            this.playback.action = AnimationType.valueOf("TRANSFORM_" + keepTransformTargetState);
        } else if (TRANSFORM < 1F) {
            //ModularWarfare.LOGGER.debug("[Transform] Updating transform action");
            if(!hasPlayedTransformSound) {
                Item item = player.getHeldItemMainhand().getItem();
                if (item instanceof ItemGun) {
                    if(player == Minecraft.getMinecraft().player) {
                        if(transformSound != null) {
                            Minecraft.getMinecraft().getSoundHandler().stopSound(transformSound);
                            transformSound = null;
                        }
                        GunType type = ((ItemGun)item).type;
                        if(type.animationType == WeaponAnimationType.ENHANCED && config == type.enhancedModel.config) {
                            int targetState = 0;
                            String pendingGun = pendingTransformGun;
                            if(pendingGun != null) {
                                ItemGun targetGun = ModularWarfare.gunTypes.get(pendingGun);
                                if(targetGun != null) {
                                    for(Map.Entry<Integer, String> entry : targetGun.type.transformations.entrySet()) {
                                        if(entry.getValue().equals(pendingGun)) {
                                            targetState = entry.getKey();
                                            break;
                                        }
                                    }
                                }
                            }
                            //ModularWarfare.LOGGER.debug("[Transform] Playing sound for target state: " + targetState);
                            
                            WeaponSoundType transformSoundType = null;
                            switch(targetState) {
                                case 0:
                                    transformSoundType = WeaponSoundType.Transform0;
                                    break;
                                case 1:
                                    transformSoundType = WeaponSoundType.Transform1;
                                    break;
                                case 2:
                                    transformSoundType = WeaponSoundType.Transform2;
                                    break;
                                case 3:
                                    transformSoundType = WeaponSoundType.Transform3;
                                    break;
                                case 4:
                                    transformSoundType = WeaponSoundType.Transform4;
                                    break;
                            }
                            
                            if(transformSoundType != null) {
                                SoundEvent se = type.getSound((EntityPlayer)player, transformSoundType);
                                if(se != null) {
                                    //ModularWarfare.LOGGER.debug("[Transform] Found sound event for type: " + transformSoundType);
                                    transformSound = PositionedSoundRecord.getRecord(se, 1, 1);
                                    Minecraft.getMinecraft().getSoundHandler().playSound(transformSound);
                                } else {
                                    //ModularWarfare.LOGGER.debug("[Transform] No sound event found for type: " + transformSoundType);
                                }
                            }
                        }
                    }
                    hasPlayedTransformSound = true;
                }
            }
            
            int targetState = 0;
            String pendingGun = pendingTransformGun;
            if(pendingGun != null) {
                ItemGun targetGun = ModularWarfare.gunTypes.get(pendingGun);
                if(targetGun != null) {
                    for(Map.Entry<Integer, String> entry : targetGun.type.transformations.entrySet()) {
                        if(entry.getValue().equals(pendingGun)) {
                            targetState = entry.getKey();
                            break;
                        }
                    }
                }
            }
            
            this.playback.action = AnimationType.valueOf("TRANSFORM_" + targetState);
            //ModularWarfare.LOGGER.debug("[Transform] Set playback action to: " + this.playback.action);
        } else if (TRANSFORM >= 1F && pendingTransformGun != null) {

            //ModularWarfare.LOGGER.debug("[Transform] Transform complete, switching to: " + pendingTransformGun);
            
            if(player != null && player instanceof EntityPlayer && !player.getHeldItemMainhand().isEmpty() 
               && player.getHeldItemMainhand().getItem() instanceof ItemGun) {
                
                //ModularWarfare.LOGGER.debug("[Transform] Player holding valid gun, executing transform");

                if(player.world.isRemote) {
                    transformVersionUUID=UUID.randomUUID();
                    ModularWarfare.NETWORK.sendToServer(new PacketGunTransform(pendingTransformGun,transformVersionUUID));
                    //ModularWarfare.LOGGER.debug("[Transform] Sent transform packet to server: " + pendingTransformGun);
                }
            } else {
                //ModularWarfare.LOGGER.warn("[Transform] Cannot execute transform - invalid item in hand");
            }
            
            int targetState = 0;
            String pendingGun = pendingTransformGun;
            if(pendingGun != null) {
                ItemGun targetGun = ModularWarfare.gunTypes.get(pendingGun);
                if(targetGun != null) {
                    for(Map.Entry<Integer, String> entry : targetGun.type.transformations.entrySet()) {
                        if(entry.getValue().equals(pendingGun)) {
                            targetState = entry.getKey();
                            break;
                        }
                    }
                }
            }
            
            this.playback.action = AnimationType.valueOf("TRANSFORM_" + targetState);
            keepTransformAnimation = true;
            keepTransformTargetState = targetState;
            pendingTransformGun = null;
            hasPlayedTransformSound = false;
            TRANSFORM = 1F;
        } else if (DRAW < 1F) {
            if (avoidDrawAnimation || (player.getHeldItemMainhand().hasTagCompound() && player.getHeldItemMainhand().getTagCompound().hasUniqueId(GunTransformManager.TRANSFORM_DRAW_SKIP) && player.getHeldItemMainhand().getTagCompound().getUniqueId(GunTransformManager.TRANSFORM_DRAW_SKIP).equals(transformVersionUUID))) {
                DRAW = 1F;
                avoidDrawAnimation = true;
                hasPlayedDrawSound = true;
                drawSoundSkipFlag = true;
                if(drawSound != null) {
                    Minecraft.getMinecraft().getSoundHandler().stopSound(drawSound);
                    drawSound = null;
                }
                transformVersionUUID=null;
                if(!ItemGun.hasNextShot(player.getHeldItemMainhand())) {
                    if(((EnhancedRenderConfig)config).animations.containsKey(AnimationType.DEFAULT_EMPTY)) {
                        this.playback.action = AnimationType.DEFAULT_EMPTY;  
                    }
                }else {
                    this.playback.action = AnimationType.DEFAULT;  
                }
            }else {
                if(!hasPlayedDrawSound && !drawSoundSkipFlag){
                    Item item = player.getHeldItemMainhand().getItem();

                    
                    if (item instanceof ItemGun) {
                        if((!(Minecraft.getMinecraft().currentScreen instanceof GuiGunModify))&&player==Minecraft.getMinecraft().player) {
                            if(drawSound!=null) {
                                Minecraft.getMinecraft().getSoundHandler().stopSound(drawSound);
                                drawSound=null;
                            }
                            GunType type = ((ItemGun)player.getHeldItemMainhand().getItem()).type;
                            if(type.animationType==WeaponAnimationType.ENHANCED&&config==type.enhancedModel.config) {
                                SoundEvent se = type.getSound((EntityPlayer)player, WeaponSoundType.Draw);
                                if (!ItemGun.hasNextShot(player.getHeldItemMainhand())
                                    && ((ItemGun)player.getHeldItemMainhand().getItem()).type
                                        .hasWeaponSound(WeaponSoundType.DrawEmpty)) {
                                    se = type.getSound((EntityPlayer)player, WeaponSoundType.DrawEmpty);
                                }
                                if(se!=null) {
                                    drawSound=PositionedSoundRecord.getRecord(se, 1, 1);
                                    Minecraft.getMinecraft().getSoundHandler().playSound(drawSound);  
                                }  
                            }
                        }
                        hasPlayedDrawSound = true;
                    } else if (item instanceof ItemGrenade) {
                        if(player==Minecraft.getMinecraft().player) {
                            if(drawSound!=null) {
                                Minecraft.getMinecraft().getSoundHandler().stopSound(drawSound);
                                drawSound=null;
                            }
                            GrenadeType type = ((ItemGrenade)item).type;
                            if(type.animationType==WeaponAnimationType.ENHANCED&&config==type.enhancedModel.config) {
                                SoundEvent se = type.getSound((EntityPlayer)player, WeaponSoundType.GrenadeDraw);
                                if(se!=null) {
                                    drawSound=PositionedSoundRecord.getRecord(se, 1, 1);
                                    Minecraft.getMinecraft().getSoundHandler().playSound(drawSound);  
                                }
                            }
                        }
                        hasPlayedDrawSound = true;
                    }
                }
                this.playback.action = AnimationType.DRAW;
                if(player.getHeldItemMainhand().getItem() instanceof ItemGun && !ItemGun.hasNextShot(player.getHeldItemMainhand())) {
                    if(((EnhancedRenderConfig)config).animations.containsKey(AnimationType.DRAW_EMPTY)) {
                        this.playback.action = AnimationType.DRAW_EMPTY;  
                    }
                }
            }
        }else if(TAKEDOWN>0) {
            if(inspectSound!=null) {
                Minecraft.getMinecraft().getSoundHandler().stopSound(inspectSound);
                inspectSound=null;
            }
            this.playback.action = AnimationType.TAKEDOWN;
            if(player.getHeldItemMainhand().getItem() instanceof ItemGun && !ItemGun.hasNextShot(player.getHeldItemMainhand())) {
                if(((EnhancedRenderConfig)config).animations.containsKey(AnimationType.TAKEDOWN_EMPTY)) {
                    this.playback.action = AnimationType.TAKEDOWN_EMPTY;  
                }
            }
            Item item = player.getHeldItemMainhand().getItem();
            if(!hasPlayedTakedownSound) {
                hasPlayedTakedownSound=true;
                if (item instanceof ItemGun) {
                    GunType type = ((ItemGun)player.getHeldItemMainhand().getItem()).type;
                    if (!ItemGun.hasNextShot(player.getHeldItemMainhand())
                        && ((ItemGun)player.getHeldItemMainhand().getItem()).type
                            .hasWeaponSound(WeaponSoundType.TakedownEmpty)) {
                        type.playClientSound((EntityPlayer)player, WeaponSoundType.TakedownEmpty);
                    }else {
                        type.playClientSound((EntityPlayer)player, WeaponSoundType.Takedown);
                    }
                }
            }
        }else if (RELOAD > 0F) {
            resetView();
            this.playback.action = anim.getReloadAnimationType();
        }else if(FIRE>0F) {
            resetView();
            this.playback.action = anim.getShootingAnimationType();
        }else if(GRENADE_THROW>0F) {
            resetView();
            this.playback.action = anim.getGrenadeThrowAnimationType();
        } else if (INSPECT  < 1) {
            this.playback.action = AnimationType.INSPECT;
            if(!ItemGun.hasNextShot(player.getHeldItemMainhand())) {
                if(((EnhancedRenderConfig)config).animations.containsKey(AnimationType.INSPECT_EMPTY)) {
                    this.playback.action = AnimationType.INSPECT_EMPTY;  
                }
            }
        } else if (MODE_CHANGE  < 1) {
            this.playback.action = AnimationType.MODE_CHANGE;
        } else if (this.playback.hasPlayed||(this.playback.action != AnimationType.DEFAULT&&this.playback.action !=AnimationType.DEFAULT_EMPTY)) {
            if(flag) {
                this.playback.action = AnimationType.DEFAULT;
            }
            nextResetDefault=true;
        }
        if(this.playback.action==AnimationType.DEFAULT) {
            if(!ItemGun.hasNextShot(player.getHeldItemMainhand())) {
                if(((EnhancedRenderConfig)config).animations.containsKey(AnimationType.DEFAULT_EMPTY)) {
                    this.playback.action = AnimationType.DEFAULT_EMPTY;  
                }
            }
        }
    }


    public void updateTime() {
        EnhancedStateMachine anim = ClientRenderHooks.getEnhancedAnimMachine(player);
        if(this.playback.action==null) {
            return;
        }
        switch (this.playback.action){
            case CUSTOM:
                this.playback.updateTime(CUSTOM);
                break;
            case DEFAULT:
                this.playback.updateTime(DEFAULT);
                break;
            case DEFAULT_EMPTY:
                this.playback.updateTime(DEFAULT);
                break;
            case DRAW:
                this.playback.updateTime(DRAW);
                break;
            case DRAW_EMPTY:
                this.playback.updateTime(DRAW);
                break;
            case TAKEDOWN:
                this.playback.updateTime(1-TAKEDOWN);
                break;
            case TAKEDOWN_EMPTY:
                this.playback.updateTime(1-TAKEDOWN);
                break;
            case INSPECT:
                this.playback.updateTime(INSPECT);
                break;
            case INSPECT_EMPTY:
                this.playback.updateTime(INSPECT);
                break;
            case MODE_CHANGE:
                this.playback.updateTime(MODE_CHANGE);
                break;
        default:
            break;
        }
        for(AnimationType reloadType:RELOAD_TYPE) {
            if(this.playback.action==reloadType) {
                this.playback.updateTime(RELOAD);
                break;
            }  
        }
        for(AnimationType fireType:FIRE_TYPE) {
            if(this.playback.action==fireType) {
                this.playback.updateTime(FIRE);
                break;
            }  
        }
        for(AnimationType throwType:GRENADE_THROW_TYPE) {
            if(this.playback.action==throwType) {
                this.playback.updateTime(GRENADE_THROW);
                break;
            }  
        }
        for(AnimationType transformType:TRANSFORM_TYPE) {
            if(this.playback.action==transformType) {
                this.playback.updateTime(TRANSFORM);
                break;
            }  
        }
    }
    
    public void updateActionAndTime() {
        AnimationType previous = playback.action;
        updateAction();
        updateTime();
        if (baseTransition != null && previous != playback.action) {
            EnhancedRenderConfig.Animation next = config.animations.get(playback.action);
            EnhancedRenderConfig.Animation last = config.animations.get(previous);
            double frames = next == null ? -1 : next.fadeFrames(true);
            if (frames < 0 && last != null) frames = last.fadeFrames(false);
            baseTransition.start(config.FPS > 0 ? frames / config.FPS : 0);
        }
    }

    public float getTime(){
        //return (280+(330-280)*(System.currentTimeMillis()%5000/5000f))/24f;
        return (float)playback.time;
    }
    
    public float getSprintTime(){
        if(config.animations.get(AnimationType.SPRINT)==null) {
            return 0;
        }
        double startTime = config.animations.get(AnimationType.SPRINT).getStartTime(config.FPS);
        double endTime = config.animations.get(AnimationType.SPRINT).getEndTime(config.FPS);
        double result=Interpolation.LINEAR.interpolate(startTime, endTime, SPRINT_LOOP);
        if(Double.isNaN(result)) {
            return 0;
        }
        return(float) result;
    }

    public float getAimTime(){
        if(config.animations.get(AnimationType.AIM)==null) {
            return 0;
        }
        return (float) config.animations.get(AnimationType.AIM).getStartTime(config.FPS);
    }

    public void setConfig(EnhancedRenderConfig config){
        this.config = config;
        configureTransitions();
    }

    public EnhancedRenderConfig getConfig(){
        return this.config;
    }
    
    public boolean isDrawing() {
        if(player==null) {
            return false;
        }
        Item item = player.getHeldItemMainhand().getItem();
        if (item instanceof ItemGun) {
            if (((ItemGun) item).type.animationType.equals(WeaponAnimationType.ENHANCED)) {
                return this.playback.action == AnimationType.DRAW||this.playback.action == AnimationType.DRAW_EMPTY;
            }
        }
        return false;
    }

    public boolean isTakedown() {
        if(player==null) {
            return false;
        }
        Item item = player.getHeldItemMainhand().getItem();
        if (item instanceof ItemGun) {
            return this.playback.action == AnimationType.TAKEDOWN;
        }
        return false;
    }
    
    public boolean isCouldReload() {
        if(player==null) {
            return true;
        }
        Item item = player.getHeldItemMainhand().getItem();
        if (item instanceof ItemGun) {
            if (((ItemGun) item).type.animationType.equals(WeaponAnimationType.ENHANCED)) {
                if (isDrawing() && !isTakedown()) {
                    return false;
                }
                if(ClientRenderHooks.getEnhancedAnimMachine(player).reloading) {
                    return false;
                }
                if (((ItemGun)item).type.restrictingFireAnimation || ((ItemGun)item).type.firingReload
                    || !ItemGun.hasNextShot(player.getHeldItemMainhand())) {
                    for (AnimationType fireType : FIRE_TYPE) {
                        if (this.playback.action == fireType) {
                            return false;
                        }
                    }
                }
            }
        }
        return customAnimationReload || CUSTOM >= 1;
    }
    
    public boolean isCouldShoot() {
        if(player==null) {
            return true;
        }
        Item item = player.getHeldItemMainhand().getItem();
        if (item instanceof ItemGun) {
            if (((ItemGun) item).type.animationType.equals(WeaponAnimationType.ENHANCED)) {
                if (isDrawing() || isTakedown()) {
                    return false;
                }
                if(ClientRenderHooks.getEnhancedAnimMachine(player).reloading) {
                    return false;
                }
                if (((ItemGun)item).type.restrictingFireAnimation
                    || !ItemGun.hasNextShot(player.getHeldItemMainhand())) {
                    for (AnimationType fireType : FIRE_TYPE) {
                        if (this.playback.action == fireType) {
                            return false;
                        }
                    }
                }
            }
        }
        return customAnimationFire || CUSTOM >= 1;
    }
    
    // The incoming box can arrive one render frame before the load clip.
    // Do not show it, its links or its cartridges in the old idle pose.
    private boolean useInstalledBelt() {
        if (!(config instanceof GunEnhancedRenderConfig) || ((GunEnhancedRenderConfig)config).feedBelt == null)
            return false;
        for (AnimationType clip : RELOAD_TYPE) if (clip == playback.action) return false;
        return true;
    }

    public ItemStack getRenderAmmo(ItemStack ammo) {
        if (useInstalledBelt()) return ammo;
        EnhancedStateMachine anim = ClientRenderHooks.getEnhancedAnimMachine(player);
        if(anim.reloading) {
            AnimationType reloadAni=anim.getReloadAnimationType();
            if (anim.getReloadType() == ReloadType.Full && (reloadAni == AnimationType.PRE_RELOAD
                    || reloadAni == AnimationType.RELOAD_FIRST || reloadAni == AnimationType.RELOAD_FIRST_QUICKLY
            || reloadAni == AnimationType.RELOAD_FIRST_EMPTY || reloadAni == AnimationType.PRE_RELOAD_EMPTY)) {
                return ammo;
            }
            if (reloadAni == AnimationType.PRE_UNLOAD || reloadAni == AnimationType.UNLOAD|| reloadAni == AnimationType.POST_UNLOAD) {
                return ammo;
            }  
        }
        if (ClientTickHandler.reloadEnhancedPrognosisAmmoRendering != null
                && !ClientTickHandler.reloadEnhancedPrognosisAmmoRendering.isEmpty()) {
            return ClientTickHandler.reloadEnhancedPrognosisAmmoRendering;
        }
        return ammo;
    }
    
    public boolean shouldRenderAmmo() {
        if (useInstalledBelt()) return ItemGun.hasAmmoLoaded(player.getHeldItemMainhand());
        EnhancedStateMachine anim = ClientRenderHooks.getEnhancedAnimMachine(player);
        if(anim.reloading) {
            if(anim.getReloadAnimationType()==AnimationType.POST_UNLOAD) {
                return false;
            }
            return true;
        }
        if (ClientTickHandler.reloadEnhancedPrognosisAmmoRendering != null
                && !ClientTickHandler.reloadEnhancedPrognosisAmmoRendering.isEmpty()) {
            return true;
        }
        return ItemGun.hasAmmoLoaded(player.getHeldItemMainhand());
    }
    
    public ResourceLocation getPanelTexture(ItemStack item, GunType gunType, int ammo, boolean reloading) {
        int frame;
        ResourceLocation loc=null;
        if(config instanceof GunEnhancedRenderConfig) {
            GunEnhancedRenderConfig guncfg=(GunEnhancedRenderConfig)config;
            if(guncfg!=null) {
                if(guncfg.extra.panelLogo!=null) {
                    if(PANEL_LOGO<1) { 
                        frame=(int)(guncfg.extra.panelLogo.frameCount*PANEL_LOGO);
                        loc=new ResourceLocation(ModularWarfare.MOD_ID, "panel/"+guncfg.extra.panelLogo.texhead+frame+".png");
                        return loc;
                    }
                }
            } 
            if(guncfg!=null) {
                if(guncfg.extra.panelReload!=null) {
                    if(reloading) { 
                        frame=(int)(guncfg.extra.panelReload.frameCount*PANEL_RELOAD);
                        loc=new ResourceLocation(ModularWarfare.MOD_ID, "panel/"+guncfg.extra.panelReload.texhead+frame+".png");
                        return loc;
                    }
                }
            }
            if(guncfg!=null) {
                if(guncfg.extra.panelInspect!=null) {
                    if(PANEL_INSPECT<1) { 
                        frame=(int)(guncfg.extra.panelInspect.frameCount*PANEL_INSPECT);
                        loc=new ResourceLocation(ModularWarfare.MOD_ID, "panel/"+guncfg.extra.panelInspect.texhead+frame+".png");
                        return loc;
                    }
                }
            } 
            if(guncfg.extra.panelSpecialAmmo!=null) {
                DynamicTextureConfig cfg=guncfg.extra.panelSpecialAmmo.get(ammo);
                if(lastAmmoCfg!=cfg) {
                    PANEL_AMMO=0;
                }
                lastAmmoCfg=cfg;
                if(cfg!=null) {
                    frame=(int)(cfg.frameCount*PANEL_AMMO);
                    if(frame<0) {
                        frame=0;
                    }
                    if(frame>=cfg.frameCount) {
                        frame=cfg.frameCount-1;
                    }
                    loc=new ResourceLocation(ModularWarfare.MOD_ID, "panel/"+cfg.texhead+(frame)+".png");
                    return loc;
                }
            }
            if(guncfg!=null) {
                if(guncfg.extra.panelAmmo!=null) {
                    loc=new ResourceLocation(ModularWarfare.MOD_ID, "panel/"+guncfg.extra.panelAmmo.texhead+(ammo%guncfg.extra.panelAmmo.frameCount)+".png");
                    return loc;
                }
            } 
        }
        return loc;
    }
    
    /**
     * 动画控制器包装器
     * */
    
    private static AnimationController controller = new AnimationController(null, null);

    private static HashMap<String, AnimationController> otherControllers = new HashMap<String, AnimationController>();
    
    public static void resetClientController() {
        controller = new AnimationController(null, null);
    }

    public static AnimationController getClientController() {
        return controller;
    }
    
    public static void setClientController(AnimationController controller) {
        AnimationController.controller=controller;
    }

    public static HashMap<String, AnimationController> getOtherControllers() {
        return otherControllers;
    }

    public static AnimationController getController(EntityLivingBase player, EnhancedRenderConfig config) {
        if (player == null) return null;
        if (player == Minecraft.getMinecraft().player) {
            if (controller == null || controller.player != player || (config != null && controller.getConfig() != config)) {
                controller = new AnimationController(player, config);
            }
            return controller;
        }
        String name = player.getUniqueID().toString();
        if (config == null && !otherControllers.containsKey(name)) {
            return null;
        }
        if (!otherControllers.containsKey(name) || otherControllers.get(name).player != player) {
            otherControllers.put(name, new AnimationController(player, config));
        }
        if (config != null && otherControllers.get(name).getConfig() != config) {
            otherControllers.put(name, new AnimationController(player, config));
        }
        return otherControllers.get(name);
    }

}
