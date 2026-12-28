package com.modularwarfare.client.fpp.enhanced.models;

import com.modularwarfare.client.fpp.enhanced.configs.GunEnhancedRenderConfig;
import com.modularwarfare.client.fpp.enhanced.belt.BeltLayer;
import com.modularwarfare.common.type.BaseType;

public class ModelEnhancedGun extends EnhancedModel {
    public BeltLayer beltLayer;

    public ModelEnhancedGun(GunEnhancedRenderConfig config, BaseType baseType) {
        super(config, baseType);
    }
}
