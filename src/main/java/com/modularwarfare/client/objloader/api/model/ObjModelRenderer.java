package com.modularwarfare.client.objloader.api.model;


import com.modularwarfare.ModConfig;
import com.modularwarfare.client.compat.AtomicShaderCompat;
import com.modularwarfare.client.compat.TextureSamplingRegistry;
import com.modularwarfare.client.fpp.basic.models.objects.CustomItemRenderer;
import com.modularwarfare.client.objloader.ObjModel;
import com.modularwarfare.client.objloader.part.ModelObject;
import com.modularwarfare.client.objloader.part.Vertex;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

public class ObjModelRenderer {
    public static CustomItemRenderer customItemRenderer = new CustomItemRenderer();
    public static boolean glowTxtureMode = false;
    public static String glowType;
    public static String glowPath;
    public float rotationPointX;
    public float rotationPointY;
    public float rotationPointZ;
    public float rotateAngleX;
    public float rotateAngleY;
    public float rotateAngleZ;
    public boolean isHidden;
    public List<ObjModelRenderer> childModels = new ArrayList<>();
    private ModelObject model;
    private AbstractObjModel parent;
    private boolean glow = false;
    private int vertexCount = 0;
    private boolean compiled;
    /**
     * The GL display list rendered by the Tessellator for this model
     */
    private int displayList;

    private static int fillLightmapVbo = -1;
    private static FloatBuffer fillLightmapScratch;
    private static int fillLightmapScratchVerts;

    public ObjModelRenderer(ObjModel parent, ModelObject modelForRender) {
        this.model = modelForRender;
        this.parent = parent;
        if (model.name.endsWith("_glow")) {
            glow = true;
        }
    }

    /** Accumulate object-space bounds without uploading geometry or exposing mutable faces. */
    public void includeBounds(float[] min, float[] max) {
        for (com.modularwarfare.client.objloader.part.Face face : model.faces) {
            for (Vertex v : face.vertices) {
                min[0] = Math.min(min[0], v.x);
                min[1] = Math.min(min[1], v.y);
                min[2] = Math.min(min[2], v.z);
                max[0] = Math.max(max[0], v.x);
                max[1] = Math.max(max[1], v.y);
                max[2] = Math.max(max[2], v.z);
            }
        }
    }

    public String getName() {
        return model.name;
    }

    public void setRotationPoint(float rotationPointXIn, float rotationPointYIn, float rotationPointZIn) {
        this.rotationPointX = rotationPointXIn;
        this.rotationPointY = rotationPointYIn;
        this.rotationPointZ = rotationPointZIn;
    }

    public void setRotationPoint(Vertex vertex) {
        this.rotationPointX = vertex.x;
        this.rotationPointY = vertex.y;
        this.rotationPointZ = vertex.z;
    }

    /**
     * Adds child to Renderer.
     * After using this method you must call {@link ObjModel#clearDuplications()} method to delete all generated duplicates in {@link #parent}.
     * You MUST do this after adding all children to the renderer.
     */
    public void addChild(ObjModelRenderer child) {
        childModels.add(child);
        parent.addDuplication(child);
    }

    /**
     * Renders part with given {@code scale}.
     *
     * @param scale scaleFactor, that determines your part size.
     */
    @SideOnly(Side.CLIENT)
    public void render(float scale) {
        float x = OpenGlHelper.lastBrightnessX;
        float y = OpenGlHelper.lastBrightnessY;
        boolean atomicFill = AtomicShaderCompat.isGBufferFillActive()
                && !AtomicShaderCompat.isShadowDepthActive();
        boolean atomicFlat = AtomicShaderCompat.applyMeshFlatEmissiveIfActive();
        boolean atomicGlowMap = !atomicFlat && glowTxtureMode
                && AtomicShaderCompat.prepareGlowMapEmissive(glowType, glowPath);
        if (this.glow) {
            if (atomicFill) {
                AtomicShaderCompat.setEmissiveFlat(1f);
            } else {
                GlStateManager.disableLighting();
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            }
        }
        if (!this.isHidden) {
            if (!this.compiled) {
                if(ModConfig.INSTANCE.model_optimization){
                    this.compileVAO(scale);
                } else {
                    this.compileDisplayList(scale);
                }
            }

            if (this.rotateAngleX == 0.0F && this.rotateAngleY == 0.0F && this.rotateAngleZ == 0.0F) {
                if(ModConfig.INSTANCE.model_optimization) {
                    drawCompiledMesh(true);
                } else {
                    drawCompiledMesh(false);
                }
                if (this.childModels != null) {
                    for (ObjModelRenderer childModel : this.childModels) {
                        childModel.render(scale);
                    }
                }
            } else {
                GlStateManager.pushMatrix();

                GlStateManager.translate(this.rotationPointX * scale, this.rotationPointY * scale,
                        this.rotationPointZ * scale);

                if (this.rotateAngleZ != 0.0F) {

                    GlStateManager.rotate(this.rotateAngleZ * (180F / (float) Math.PI), 0.0F, 0.0F, 1.0F);
                }

                if (this.rotateAngleY != 0.0F) {
                    GlStateManager.rotate(-this.rotateAngleY * (180F / (float) Math.PI), 0.0F, 1.0F, 0.0F);
                }

                if (this.rotateAngleX != 0.0F) {
                    GlStateManager.rotate(this.rotateAngleX * (180F / (float) Math.PI), 1.0F, 0.0F, 0.0F);
                }

                GlStateManager.translate(-this.rotationPointX * scale, -this.rotationPointY * scale,
                        -this.rotationPointZ * scale);

                if(ModConfig.INSTANCE.model_optimization) {
                    drawCompiledMesh(true);
                } else {
                    drawCompiledMesh(false);
                }

                if (this.childModels != null) {
                    for (ObjModelRenderer childModel : this.childModels) {
                        childModel.render(scale);
                    }
                }

                GlStateManager.popMatrix();
            }
        }
        if (!atomicFlat && (atomicGlowMap || (this.glow && atomicFill))) {
            AtomicShaderCompat.clearEmissive();
        }
        if (this.glow && !atomicFill) {
            GlStateManager.disableLighting();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, x, y);
        }
        if (glowTxtureMode && !atomicGlowMap && !atomicFill
                && !AtomicShaderCompat.isShadowDepthActive()) {
            if(!customItemRenderer.bindTextureGlow(glowType, glowPath)) {
                return;
            }
            glowTxtureMode=false;
            GlStateManager.depthMask(false);
            //GlStateManager.enableBlend();
            GlStateManager.depthFunc(GL11.GL_EQUAL);
            GlStateManager.disableLighting();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            render(scale);
            GlStateManager.enableLighting();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, x, y);
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            //GlStateManager.disableBlend();
            GlStateManager.depthMask(true);
            glowTxtureMode=true;
            customItemRenderer.bindTexture(glowType, glowPath);
        }
    }

    /**
     * Renders part with given {@code scale} and rotation.
     *
     * @param scale scaleFactor, that determines your part size.
     */
    @SideOnly(Side.CLIENT)
    public void renderWithRotation(float scale) {
        if (!this.isHidden) {
            if (!this.compiled) {
                if(ModConfig.INSTANCE.model_optimization){
                    this.compileVAO(scale);
                } else {
                    this.compileDisplayList(scale);
                }
            }

            GlStateManager.pushMatrix();
            GlStateManager.translate(this.rotationPointX * scale, this.rotationPointY * scale,
                    this.rotationPointZ * scale);

            if (this.rotateAngleY != 0.0F) {
                GlStateManager.rotate(this.rotateAngleY * (180F / (float) Math.PI), 0.0F, 1.0F, 0.0F);
            }

            if (this.rotateAngleX != 0.0F) {
                GlStateManager.rotate(this.rotateAngleX * (180F / (float) Math.PI), 1.0F, 0.0F, 0.0F);
            }

            if (this.rotateAngleZ != 0.0F) {
                GlStateManager.rotate(this.rotateAngleZ * (180F / (float) Math.PI), 0.0F, 0.0F, 1.0F);
            }

            GlStateManager.translate(-this.rotationPointX * scale, -this.rotationPointY * scale,
                    -this.rotationPointZ * scale);

            if(ModConfig.INSTANCE.model_optimization) {
                drawCompiledMesh(true);
            } else {
                drawCompiledMesh(false);
            }

            if (this.childModels != null) {
                for (ObjModelRenderer childModel : this.childModels) {
                    childModel.render(scale);
                }
            }
            GlStateManager.popMatrix();
        }
    }

    /**
     * Allows the changing of Angles after a box has been rendered
     */
    @SideOnly(Side.CLIENT)
    public void postRender(float scale) {
        if (!this.isHidden) {
            if (!this.compiled) {
                if(ModConfig.INSTANCE.model_optimization){
                    this.compileVAO(scale);
                } else {
                    this.compileDisplayList(scale);
                }
            }

            if (this.rotateAngleX == 0.0F && this.rotateAngleY == 0.0F && this.rotateAngleZ == 0.0F) {
                if (this.rotationPointX != 0.0F || this.rotationPointY != 0.0F || this.rotationPointZ != 0.0F) {
                    GlStateManager.translate(this.rotationPointX * scale, this.rotationPointY * scale,
                            this.rotationPointZ * scale);
                }
            } else {
                GlStateManager.translate(this.rotationPointX * scale, this.rotationPointY * scale,
                        this.rotationPointZ * scale);

                if (this.rotateAngleZ != 0.0F) {
                    GlStateManager.rotate(this.rotateAngleZ * (180F / (float) Math.PI), 0.0F, 0.0F, 1.0F);
                }

                if (this.rotateAngleY != 0.0F) {
                    GlStateManager.rotate(this.rotateAngleY * (180F / (float) Math.PI), 0.0F, 1.0F, 0.0F);
                }

                if (this.rotateAngleX != 0.0F) {
                    GlStateManager.rotate(this.rotateAngleX * (180F / (float) Math.PI), 1.0F, 0.0F, 0.0F);
                }
            }
        }
    }

    /**
     * Compiles a GL display list for this model
     */
    @SideOnly(Side.CLIENT)
    private void compileDisplayList(float scale) {
        this.displayList = GLAllocation.generateDisplayLists(1);
        GlStateManager.glNewList(this.displayList, GL11.GL_COMPILE);
        BufferBuilder bufferbuilder = Tessellator.getInstance().getBuffer();

        model.render(bufferbuilder, scale);

        GlStateManager.glEndList();
        this.compiled = true;
    }

    @SideOnly(Side.CLIENT)
    private void compileVAO(float scale) {
        BufferBuilder bufferbuilder = Tessellator.getInstance().getBuffer();
        List<Float> list = new ArrayList<Float>();
        int flag = model.renderByVAO(list, scale);
        this.displayList = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(displayList);
        vertexCount = list.size() / flag;
        FloatBuffer pos_floatBuffer = BufferUtils.createFloatBuffer(vertexCount * 3);
        FloatBuffer tex_floatBuffer = BufferUtils.createFloatBuffer(vertexCount * 2);
        FloatBuffer normal_floatBuffer = BufferUtils.createFloatBuffer(vertexCount * 3);
        int count = 0;
        for (int i = 0; i < list.size(); i++) {
            if (count == 8) {
                count = 0;
            }
            if (count < 3) {
                pos_floatBuffer.put(list.get(i));
            } else if (count < 5) {
                tex_floatBuffer.put(list.get(i));
            } else if (count < 8) {
                normal_floatBuffer.put(list.get(i));
            }
            count++;
        }
        pos_floatBuffer.flip();
        tex_floatBuffer.flip();
        normal_floatBuffer.flip();
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        int pos_vbo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, pos_vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, pos_floatBuffer, GL15.GL_STATIC_DRAW);
        GL11.glVertexPointer(3, GL11.GL_FLOAT, 0, 0);

        GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        int tex_vbo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, tex_vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, tex_floatBuffer, GL15.GL_STATIC_DRAW);
        GL11.glTexCoordPointer(2, GL11.GL_FLOAT, 0, 0);

        GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY);
        int normal_vbo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, normal_vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, normal_floatBuffer, GL15.GL_STATIC_DRAW);
        GL11.glNormalPointer(GL11.GL_FLOAT, 0, 0);

        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GL30.glBindVertexArray(0);
        GL15.glDeleteBuffers(pos_vbo);
        GL15.glDeleteBuffers(tex_vbo);
        GL15.glDeleteBuffers(normal_vbo);
        this.compiled = true;
    }

    private void drawCompiledMesh(boolean useVao) {
        boolean atomicFill = AtomicShaderCompat.isGBufferFillActive()
                && !AtomicShaderCompat.isShadowDepthActive();
        if (atomicFill) {
            AtomicShaderCompat.ensureFillLightmapState();
        }
        if (useVao) {
            GL30.glBindVertexArray(displayList);
        }
        AtomicShaderCompat.reapplyMeshTintGlIfActive();
        if (atomicFill && vertexCount > 0) {
            attachFillLightmapClientArray(vertexCount);
        }
        if (useVao) {
            GL11.glDrawArrays(model.glDrawingMode, 0, vertexCount);
        } else {
            GlStateManager.callList(this.displayList);
        }
        if (atomicFill && vertexCount > 0) {
            detachFillLightmapClientArray();
        }
        if (useVao) {
            GL30.glBindVertexArray(0);
        }
    }

    private static void attachFillLightmapClientArray(int verts) {
        float lmU = OpenGlHelper.lastBrightnessX;
        float lmV = OpenGlHelper.lastBrightnessY;
        if (fillLightmapScratch == null || fillLightmapScratchVerts < verts) {
            fillLightmapScratchVerts = Math.max(verts, 64);
            fillLightmapScratch = BufferUtils.createFloatBuffer(fillLightmapScratchVerts * 2);
        }
        fillLightmapScratch.clear();
        for (int i = 0; i < verts; i++) {
            fillLightmapScratch.put(lmU).put(lmV);
        }
        fillLightmapScratch.flip();
        if (fillLightmapVbo <= 0) {
            fillLightmapVbo = GL15.glGenBuffers();
        }
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
        GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, fillLightmapVbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, fillLightmapScratch, GL15.GL_DYNAMIC_DRAW);
        GL11.glTexCoordPointer(2, GL11.GL_FLOAT, 0, 0);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    private static void detachFillLightmapClientArray() {
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
        GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
    }
}