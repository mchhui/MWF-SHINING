package com.modularwarfare.client.model;

import com.modularwarfare.ModularWarfare;
import com.modularwarfare.client.fpp.basic.configs.AmmoRenderConfig;
import com.modularwarfare.client.fpp.basic.models.objects.RenderVariables;
import com.modularwarfare.client.objloader.MWModelBase;
import com.modularwarfare.client.objloader.api.ObjModelLoader;
import com.modularwarfare.common.type.BaseType;

import org.lwjgl.util.vector.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import com.modularwarfare.client.fpp.enhanced.configs.EnhancedRenderConfig;
import com.modularwarfare.client.fpp.enhanced.models.EnhancedModel;
import mchhui.hegltf.GltfLoadPriority;

public class ModelAmmo extends MWModelBase {

    public AmmoRenderConfig config;
    private EnhancedModel gltf;
    private final HashSet<String> visibleParts = new HashSet<>();
    private final java.util.ArrayList<String> roundNodes = new java.util.ArrayList<>();

    public Vector3f thirdPersonOffset = new Vector3f();

    public HashMap<Integer, RenderVariables> magCountOffset = new HashMap<Integer, RenderVariables>();

    public ModelAmmo(AmmoRenderConfig config, BaseType type) {
        this.config = config;
        String file = config.modelFileName;
        String lower = file.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".glb") || lower.endsWith(".gltf")) {
            gltf = new EnhancedModel(new EnhancedRenderConfig(file, 24), type);
        } else if (lower.endsWith(".obj")) {
            if (type.isInDirectory) {
                this.staticModel = ObjModelLoader.load(type.contentPack + "/obj/" + type.getAssetDir() + "/" + this.config.modelFileName);
            } else {
                this.staticModel = ObjModelLoader.load(type, "obj/" + type.getAssetDir() + "/" + this.config.modelFileName);
            }
        } else {
            ModularWarfare.LOGGER.info("Internal error: " + this.config.modelFileName + " is not a valid format.");
        }
    }

    public boolean isGltf() {
        return gltf != null;
    }

    public boolean prepareGltf() {
        if (gltf == null) return false;
        gltf.ensureRequested(GltfLoadPriority.HIGH);
        if (!gltf.isAnimReady()) return false;
        if (!gltf.initCal) gltf.updateAnimation(0f, true);
        return gltf.initCal && gltf.existPart("ammoModel");
    }

    // All slots share the same local node names. Only the gun's mounting
    // transform and the magazine stack's own round count vary between slots.
    public void renderGltfMagazine(int rounds) {
        visibleParts.clear();
        visibleParts.add("ammoModel");
        for (int i = 0; i < rounds; ++i) {
            if (i == roundNodes.size()) roundNodes.add("bulletModel_" + i);
            String name = roundNodes.get(i);
            if (!gltf.existPart(name)) break;
            visibleParts.add(name);
        }
        gltf.renderOnly(visibleParts);
    }

    @Override
    public void renderPart(String part, float scale) {
        if (gltf == null) super.renderPart(part, scale);
        else if (prepareGltf() && gltf.existPart(part)) gltf.renderPart(part);
    }

    public void renderAmmo(float f) {
        renderPart("ammoModel", f);
    }


}
