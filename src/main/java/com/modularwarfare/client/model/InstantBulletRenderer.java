package com.modularwarfare.client.model;


import com.modularwarfare.ModularWarfare;
import com.modularwarfare.client.objloader.ObjModel;
import com.modularwarfare.client.objloader.ObjModelBuilder;
import com.modularwarfare.client.objloader.api.ObjModelLoader;
import com.modularwarfare.common.guns.BulletType;
import com.modularwarfare.common.guns.GunType;
import com.modularwarfare.utility.RayUtil;
import com.modularwarfare.utility.vector.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.optifine.shaders.MWFOptifineShadesHelper;
import net.optifine.shaders.Shaders;
import safx.SagerFX;

import com.modularwarfare.utility.OptifineHelper;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

public class InstantBulletRenderer {
    private static TextureManager textureManager;
    private static ArrayList<InstantShotTrail> trails = new ArrayList<>();
    // 添加静态模型缓存
    private static final HashMap<String, ObjModel> MODEL_CACHE = new HashMap<>();

    private static final HashMap<ObjModel, TrailShape> SHAPES = new HashMap<>();

    private static final class TrailShape {
        final float tail, span;

        TrailShape(ObjModel obj) {
            float[] lo = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
            float[] hi = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            obj.getParts().forEach(part -> part.includeBounds(lo, hi));
            boolean valid = hi[2] > lo[2] && Float.isFinite(hi[2] - lo[2]);
            tail = valid ? lo[2] : 0f;
            span = valid ? hi[2] - lo[2] : 1f;
        }
    }

    public static void AddTrail(InstantShotTrail trail) {
        trails.add(trail);
    }

    public static void RenderAllTrails(float partialTicks) {
        for (InstantShotTrail trail : trails) {
            trail.Render(partialTicks);
        }
    }

    public static void UpdateAllTrails() {
        for (int i = trails.size() - 1; i >= 0; i--) {
            if (trails.get(i).Update()) {
                trails.remove(i);
            }
        }
    }

    public static class InstantShotTrail {
        private Vector3f origin;
        private Vector3f hitPos;
        private float width;
        private float length;
        private float distanceToTarget;
        private float bulletSpeed;
        private final boolean anchored;
        private float firstDraw = -1f;
        private int ticksExisted;

        private ResourceLocation texture;
        private String model;
        private boolean glow=false;

        public InstantShotTrail(GunType gunType,String model,String tex,boolean glowArg,Vector3f origin, Vector3f hitPos, float bulletSpeed) {
            this(gunType, model, tex, glowArg, origin, hitPos, bulletSpeed, false);
        }

        public InstantShotTrail(GunType gunType, String model, String tex, boolean glowArg, Vector3f origin,
                                Vector3f hitPos, float bulletSpeed, boolean anchored) {
            this.anchored = anchored;
            this.ticksExisted = 0;
            this.bulletSpeed = bulletSpeed;
            this.origin = origin;
            this.hitPos = hitPos;
            this.length = anchored ? 1.5f : 15.0f * new Random().nextFloat();
            this.texture = new ResourceLocation(ModularWarfare.MOD_ID, "textures/skins/" + "defaultbullettrail.png");
            this.width = 0.3f;
            if(gunType.customTrailTexture!=null) {
                this.texture = new ResourceLocation(ModularWarfare.MOD_ID, "trail/textures/" + gunType.customTrailTexture);
                glow=gunType.customTrailGlow;
            }
            if(gunType.customTrailModel!=null) {
                this.model= "modularwarfare:trail/obj/" + gunType.customTrailModel;
                glow=gunType.customTrailGlow;
            }
            if(model!=null&&!model.isEmpty()) {
                this.model="modularwarfare:trail/obj/" + model;
                glow=glowArg;
            }
            if(tex!=null&&!tex.isEmpty()) {
                this.texture=new ResourceLocation(ModularWarfare.MOD_ID, "trail/textures/" + tex);
                glow=glowArg;
            }
            

            Vector3f dPos = Vector3f.sub(hitPos, origin, null);

            List<RayTraceResult> result = ModularWarfare.INSTANCE.RAY_CASTING.rayTraceBlocks(Minecraft.getMinecraft().world, origin.toVec3(), hitPos.toVec3(), gunType.gunMaxPenetrateBlockResistance, gunType.gunPenetrateBlocksResistance, true, true, false);
            if (result != null && !result.isEmpty()) {
                int lastIndex = result.size() - 1;
                RayTraceResult lastResult = result.get(lastIndex);
                if (lastResult.hitVec != null) {
                    dPos = Vector3f.sub(new Vector3f(lastResult.hitVec), origin, null);
                }
            }
            this.distanceToTarget = dPos.length();

            if (Math.abs(distanceToTarget) > 300.0f) {
                distanceToTarget = 300.0f;
            }
            
        }

        // Return true if this needs deleting
        public boolean Update() {
            ticksExisted++;
            if (!anchored && length > 0F) {
                length -= 0.05F;
            }
            if (anchored) {
                if (firstDraw < 0f) return ticksExisted > 3;
                return (ticksExisted - firstDraw) * bulletSpeed >= distanceToTarget;
            }
            return (ticksExisted) * bulletSpeed >= distanceToTarget - length / 4;
        }

        public void Render(float partialTicks) {
            // A queued shot can first be drawn at any sub-tick. Start its visible tail at the socket.
            float clock = ticksExisted + partialTicks;
            if (anchored && firstDraw < 0f) firstDraw = clock;
            float travel = anchored ? Math.max(0f, clock - firstDraw) * bulletSpeed : clock * bulletSpeed;
            if (anchored && travel >= distanceToTarget) return;
            float x_ = OpenGlHelper.lastBrightnessX;
            float y_ = OpenGlHelper.lastBrightnessY;

            boolean shadersEnabled = OptifineHelper.isShadersEnabled();
            int prevProgram = -1;
            if(shadersEnabled) {
                prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            }


            //Make sure we actually have the renderEngine
            if (textureManager == null)
                textureManager = Minecraft.getMinecraft().renderEngine;

            textureManager.bindTexture(texture);

            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

            GlStateManager.pushMatrix();

            //Get the camera frustrum for clipping
            Entity camera = Minecraft.getMinecraft().getRenderViewEntity();
            double x = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * partialTicks;
            double y = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * partialTicks;
            double z = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * partialTicks;

            GL11.glTranslatef(-(float) x, -(float) y + (anchored ? 0F : 0.1F), -(float) z);

            float parametric = anchored ? travel + length * 0.5f : travel;

            Vector3f dPos = Vector3f.sub(hitPos, origin, null);
            dPos.normalise();

            float startParametric = parametric - length * 0.5f;
            if (anchored) startParametric = Math.max(0f, Math.min(distanceToTarget, startParametric));
            Vector3f startPos = new Vector3f(origin.x + dPos.x * startParametric, origin.y + dPos.y * startParametric, origin.z + dPos.z * startParametric);
            float endParametric = parametric + length * 0.5f;
            if (anchored) endParametric = Math.min(distanceToTarget, endParametric);
            Vector3f endPos = new Vector3f(origin.x + dPos.x * endParametric, origin.y + dPos.y * endParametric, origin.z + dPos.z * endParametric);

            dPos.normalise();

            EntityPlayer player = Minecraft.getMinecraft().player;
            Vector3f vectorToPlayer = new Vector3f(player.posX - hitPos.x, player.posY - hitPos.y, player.posZ - hitPos.z);

            vectorToPlayer.normalise();

            Vector3f trailTangent = Vector3f.cross(dPos, vectorToPlayer, null);
            if (trailTangent.lengthSquared() < 1.e-10f) {
                Vector3f axis = Math.abs(dPos.y) < 0.95f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0);
                trailTangent = Vector3f.cross(dPos, axis, null);
            }
            trailTangent.normalise();
            trailTangent.scale(-width * 0.5f);

            Vector3f normal = Vector3f.cross(trailTangent, dPos, null);
            normal.normalise();

            GlStateManager.enableRescaleNormal();
            GL11.glNormal3f(normal.x, normal.y, normal.z);

            GL11.glEnable(3042);
            GL11.glEnable(2832);
            GL11.glHint(3153, 4353);
            GlStateManager.enableLighting();
            if(model==null) {
                Tessellator tessellator = Tessellator.getInstance();
                tessellator.getBuffer().begin(7, DefaultVertexFormats.POSITION_TEX);

                float yOffset = anchored ? 0f : -0.5f;
                tessellator.getBuffer().pos(startPos.x + trailTangent.x, startPos.y + trailTangent.y + yOffset, startPos.z + trailTangent.z).tex(0.0f, 0.0f).endVertex();
                tessellator.getBuffer().pos(startPos.x - trailTangent.x, startPos.y - trailTangent.y + yOffset, startPos.z - trailTangent.z).tex(0.0f, 1.0f).endVertex();
                tessellator.getBuffer().pos(endPos.x - trailTangent.x, endPos.y - trailTangent.y + yOffset, endPos.z - trailTangent.z).tex(1.0f, 1.0f).endVertex();
                tessellator.getBuffer().pos(endPos.x + trailTangent.x, endPos.y + trailTangent.y + yOffset, endPos.z + trailTangent.z).tex(1.0f, 0.0f).endVertex();

                tessellator.draw();
            }else {
                if(glow) {
                    GlStateManager.disableLighting();
                    OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                }
                GlStateManager.pushMatrix();
                
                Vector3f position = anchored ? startPos : endPos;
                GlStateManager.translate(position.x, position.y, position.z);
                float yaw = (float) Math.toDegrees(Math.atan2(dPos.x, dPos.z));
                float pitch = (float) Math.toDegrees(Math.asin(Math.max(-1f, Math.min(1f, dPos.y))));
                GlStateManager.rotate(yaw, 0, 1, 0);
                GlStateManager.rotate(pitch, -1, 0, 0);
                
                ObjModel obj = MODEL_CACHE.get(model);
                if(obj == null) {
                    obj = ObjModelLoader.load(new ResourceLocation(model));
                    MODEL_CACHE.put(model, obj);
                }
                if (anchored) {
                    // OBJ pivots can sit anywhere along the tracer. Fit the actual tail and clip at the visual hit.
                    TrailShape shape = SHAPES.computeIfAbsent(obj, TrailShape::new);
                    float remaining = distanceToTarget - travel;
                    GlStateManager.scale(1f, 1f, Math.min(1f, remaining / shape.span));
                    GlStateManager.translate(0f, 0f, -shape.tail);
                }
                obj.renderAll(1);
                GlStateManager.popMatrix();
                if(glow) {
                    OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, x_, y_);
                }
            }
            GlStateManager.disableLighting();

            GL11.glDisable(3042);
            GL11.glDisable(2832);

            GlStateManager.disableRescaleNormal();

            if(shadersEnabled) {
                GL20.glUseProgram(prevProgram);
                
                if(OptifineHelper.isRenderingDfb()) {
                    OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, MWFOptifineShadesHelper.getDFB());
                    Shaders.setDrawBuffers(MWFOptifineShadesHelper.getDFBDrawBuffers());
                }
            }

            GlStateManager.popMatrix();
        }
    }
}