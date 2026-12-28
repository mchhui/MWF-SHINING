package com.modularwarfare.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.modularwarfare.ModConfig;
import com.modularwarfare.ModularWarfare;
import com.modularwarfare.api.GenerateJsonModelsEvent;
import com.modularwarfare.api.WeaponAnimations;
import com.modularwarfare.client.commands.CommandMWClient;
import com.modularwarfare.client.compat.AtomicShaderCompat;
import com.modularwarfare.client.compat.MwfAtomicDrawBridge;
import com.modularwarfare.client.compat.TextureSamplingRegistry;
import com.modularwarfare.client.export.ItemModelExport;
import com.modularwarfare.client.fpp.basic.animations.ReloadType;
import com.modularwarfare.client.fpp.basic.animations.anims.*;
import com.modularwarfare.client.fpp.basic.configs.GunRenderConfig;
import com.modularwarfare.client.fpp.basic.configs.AttachmentRenderConfig;
import com.modularwarfare.client.fpp.basic.renderers.*;
import com.modularwarfare.client.fpp.enhanced.animation.AnimationController;
import com.modularwarfare.client.fpp.enhanced.configs.GunEnhancedRenderConfig;
import com.modularwarfare.client.fpp.enhanced.configs.MeleeRenderConfig;
import com.modularwarfare.client.fpp.enhanced.models.EnhancedModel;
import com.modularwarfare.client.fpp.enhanced.models.ModelEnhancedGun;
import com.modularwarfare.client.fpp.enhanced.renderers.RenderGrenadeEnhanced;
import com.modularwarfare.client.fpp.enhanced.renderers.RenderGunEnhanced;
import com.modularwarfare.client.fpp.enhanced.renderers.RenderMelee;
import com.modularwarfare.client.gui.hud.AttachmentUI;
import com.modularwarfare.client.gui.hud.FlashSystem;
import com.modularwarfare.client.gui.hud.GunTransformHUD;
import com.modularwarfare.client.gui.hud.GunUI;
import com.modularwarfare.client.handler.ClientTickHandler;
import com.modularwarfare.client.handler.DecalDrawer;
import com.modularwarfare.client.handler.KeyInputHandler;
import com.modularwarfare.client.handler.RenderGuiHandler;
import com.modularwarfare.client.handler.SensitivityHandler;
import com.modularwarfare.client.handler.SmoothSwingTicker;
import com.modularwarfare.client.handler.StunPotionClientHandler;
import com.modularwarfare.client.input.HudHoldUtil;
import com.modularwarfare.client.killchat.KillFeedManager;
import com.modularwarfare.client.killchat.KillFeedRender;
import com.modularwarfare.client.model.FakeRenderPlayer;
import com.modularwarfare.client.model.ModelGun;
import com.modularwarfare.client.patch.customnpc.CustomNPCListener;
import com.modularwarfare.client.patch.galacticraft.GCCompatInterop;
import com.modularwarfare.client.patch.galacticraft.GCDummyInterop;
import com.modularwarfare.client.patch.obfuscate.ObfuscateCompatInterop;
import com.modularwarfare.client.patch.obfuscate.ObfuscateDummyInterop;
import com.modularwarfare.client.renderers.RenderCustomFire;
import com.modularwarfare.client.renderers.RenderItemLoot;
import com.modularwarfare.client.renderers.RenderProjectile;
import com.modularwarfare.client.renderers.RenderShell;
import com.modularwarfare.client.scope.ScopeUtils;
import com.modularwarfare.client.shader.Programs;
import com.modularwarfare.client.view.AutoSwitchToFirstView;
import com.modularwarfare.common.CommonProxy;
import com.modularwarfare.common.armor.ArmorType;
import com.modularwarfare.common.armor.ArmorType.ArmorInfo;
import com.modularwarfare.common.armor.ItemMWArmor;
import com.modularwarfare.common.armor.ItemSpecialArmor;
import com.modularwarfare.common.backpacks.ItemBackpack;
import com.modularwarfare.common.entity.EntityBulletClient;
import com.modularwarfare.common.entity.EntityExplosiveProjectile;
import com.modularwarfare.common.entity.EntityThrowerProjectile;
import com.modularwarfare.common.entity.environment.EntityShell;
import com.modularwarfare.common.entity.grenades.EntityGrenade;
import com.modularwarfare.common.entity.grenades.EntitySmokeGrenade;
import com.modularwarfare.common.entity.grenades.EntityStunGrenade;
import com.modularwarfare.common.entity.grenades.EntityGasGrenade;
import com.modularwarfare.common.entity.item.EntityItemLoot;
import com.modularwarfare.common.extra.ItemLight;
import com.modularwarfare.common.grenades.GrenadeType;
import com.modularwarfare.common.grenades.ItemGrenade;
import com.modularwarfare.common.guns.*;
import com.modularwarfare.common.init.ModSounds;
import com.modularwarfare.common.melee.ItemMelee;
import com.modularwarfare.common.melee.MeleeType;
import com.modularwarfare.common.particle.EntityBloodFX;
import com.modularwarfare.common.particle.ParticleExplosion;
import com.modularwarfare.common.particle.ParticleRocket;
import com.modularwarfare.common.type.BaseType;
import com.modularwarfare.utility.MWResourcePack;
import com.modularwarfare.utility.MWSound;
import com.modularwarfare.utility.ModUtil;
import com.modularwarfare.utility.SoundEntry;
import com.modularwarfare.utility.raycast.obb.OBBPlayerManager;

import moe.komi.mwprotect.IZip;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.texture.PngSizeInfo;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.client.resource.IResourceType;
import net.minecraftforge.client.resource.ISelectiveResourceReloadListener;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.FMLModContainer;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.MetadataCollection;
import net.minecraftforge.fml.common.discovery.ContainerType;
import net.minecraftforge.fml.common.discovery.ModCandidate;
import net.minecraftforge.fml.common.event.FMLConstructionEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.registries.IForgeRegistry;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

import static com.modularwarfare.ModularWarfare.contentPacks;
import com.modularwarfare.common.entity.EntityCustomFire;
import com.modularwarfare.client.sound.DSSoundSystem;
import safx.client.particle.SAFX;

public class ClientProxy extends CommonProxy {

    public static String modelDir = "com.modularwarfare.client.model.";

    public static RenderGunStatic gunStaticRenderer;
    public static RenderGunEnhanced gunEnhancedRenderer;

    public static RenderAmmo ammoRenderer;
    public static RenderAttachment attachmentRenderer;
    public static RenderGrenade grenadeStaticRenderer;
    public static RenderGrenadeEnhanced grenadeEnhancedRenderer;
    public static RenderMelee meleeRenderer;

    public static HashMap<String, SoundEvent> modSounds = new HashMap<String, SoundEvent>();

    public static ScopeUtils scopeUtils;
    public static FlashSystem flashImage;

    private final StunPotionClientHandler stunPotionClientHandler = new StunPotionClientHandler();

    public static ItemLight itemLight = new ItemLight("light");

    public static ClientRenderHooks renderHooks;

    public static AttachmentUI attachmentUI;
    public static GunUI gunUI;

    public static KillFeedManager killFeedManager;

    public static AutoSwitchToFirstView autoSwitchToFirstView;

    public static boolean customNpcLoaded=false;
    public static boolean galacticraftcoreLoaded=false;
    public static boolean shoulderSurfingLoaded=false;
    public static boolean SGFXloaded=false;
    public static boolean dsSurroundLoaded=false;
    public static boolean modularPropsLoaded = false;
    
    /**
     * Patches
     */
    public static GCCompatInterop galacticraftInterop;
    public static ObfuscateCompatInterop obfuscateInterop;
    
    private static int lastBobbingParm = 1;

    @Override
    public void construction(FMLConstructionEvent event) {
        super.construction(event);

        for (File file : ModularWarfare.CONTENT_DIR.listFiles()) {
            if (!file.getName().contains("cache") && !file.getName().contains("officialmw") && !file.getName().contains("highres")) {
                if (zipJar.matcher(file.getName()).matches()) {
                    try {
                        IZip izip;
                        izip = ModularWarfare.getiZip(file);

                        HashMap<String, Object> map = new HashMap<String, Object>();
                        map.put("modid", ModularWarfare.MOD_ID);
                        map.put("name", ModularWarfare.MOD_NAME + " : " + file.getName());
                        map.put("version", "1");

                        FMLModContainer container = new MWResourcePack.Container("com.modularwarfare.ModularWarfare", new ModCandidate(file, file, ContainerType.JAR), map, izip, ModularWarfare.MOD_NAME + " : " + file.getName());
                        container.bindMetadata(MetadataCollection.from(null, ""));
                        FMLClientHandler.instance().addModAsResource(container);
                        contentPacks.add(file);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                } else if (file.isDirectory()) {
                    try {
                        HashMap<String, Object> map = new HashMap<String, Object>();
                        map.put("modid", ModularWarfare.MOD_ID);
                        map.put("name", ModularWarfare.MOD_NAME + " : " + file.getName());
                        map.put("version", "1");
                        FMLModContainer container = new FMLModContainer("com.modularwarfare.ModularWarfare", new ModCandidate(file, file, file.isDirectory() ? ContainerType.DIR : ContainerType.JAR), map);
                        container.bindMetadata(MetadataCollection.from(null, ""));
                        FMLClientHandler.instance().addModAsResource(container);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                    contentPacks.add(file);
                }
            }
        }
    }


    @Override
    public void preload() {
        customNpcLoaded = Loader.isModLoaded("customnpcs");
        galacticraftcoreLoaded = Loader.isModLoaded("galacticraftcore");
        shoulderSurfingLoaded = Loader.isModLoaded("shouldersurfing");
        SGFXloaded = Loader.isModLoaded("sgfx");
        dsSurroundLoaded = Loader.isModLoaded("dsurround");  // 检测DS模组是否加载
        modularPropsLoaded = Loader.isModLoaded("modularprops");
        
        if(shoulderSurfingLoaded) {
            ModularWarfare.LOGGER.info("ShoulderSurfing detected!");
        }
        if(SGFXloaded) {
            ModularWarfare.LOGGER.info("SGFX detected!");
        }
        if(dsSurroundLoaded) {
            ModularWarfare.LOGGER.info("Dynamic Surroundings detected! Using DS sound system.");
        }
        if (modularPropsLoaded) {
            ModularWarfare.LOGGER.info("ModularProps detected! Custom item/block integrations enabled.");
        }
        
        //Smooth Swing Ticker Runnable
        SmoothSwingTicker.startSmoothSwingTimer();

        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new DecalDrawer());
        startPatches();
        Minecraft.getMinecraft().gameSettings.useVbo = false;
        
        //melee
        MinecraftForge.EVENT_BUS.register(new ClientEventsMelee());
    }

    public void startPatches() {
        if (customNpcLoaded) {
            CustomNPCListener customNPCListener = new CustomNPCListener();
            MinecraftForge.EVENT_BUS.register(customNPCListener);
        }
        if (galacticraftcoreLoaded) {
            try {
                ClientProxy.galacticraftInterop = Class.forName("com.modularwarfare.client.patch.galacticraft.GCInteropImpl").asSubclass(GCCompatInterop.class).newInstance();
                ModularWarfare.LOGGER.info("Galatic Craft has been detected! Will attempt to patch.");
                ClientProxy.galacticraftInterop.applyFix();
            } catch (Exception e) {
                e.printStackTrace();
                ClientProxy.galacticraftInterop = new GCDummyInterop();
            }
        } else {
            ClientProxy.galacticraftInterop = new GCDummyInterop();
        }
        if (ModularWarfare.isLoadedObfuscate) {
            try {
                ClientProxy.obfuscateInterop = Class.forName("com.modularwarfare.client.patch.obfuscate.ObfuscateInteropImpl").asSubclass(ObfuscateCompatInterop.class).newInstance();
                ModularWarfare.LOGGER.info("Obfuscate has been detected! Will attempt to patch.");
                ClientProxy.obfuscateInterop.applyFix();
            } catch (Exception e) {
                e.printStackTrace();
                ClientProxy.obfuscateInterop = new ObfuscateDummyInterop();
            }
        } else {
            ClientProxy.obfuscateInterop = new ObfuscateDummyInterop();
        }
        if (dsSurroundLoaded) {
            try {
                Class<?> modInfoClass = Class.forName("org.orecruncher.dsurround.ModInfo");
                java.lang.reflect.Field field = modInfoClass.getDeclaredField("IS_DISTANCE_VERSION");
                String isDistanceVersion = (String) field.get(null);
                
                if (isDistanceVersion != null && "true".equals(isDistanceVersion)) {
                    ModularWarfare.LOGGER.info("Dynamic Surroundings distance version detected - remote gun sounds will work properly!");
                } else {
                    ModularWarfare.LOGGER.warn("Dynamic Surroundings standard version detected - please use the distance-modified version for proper remote gun sound effects!");
                }
            } catch (ClassNotFoundException e) {
                ModularWarfare.LOGGER.warn("Could not find Dynamic Surroundings ModInfo class - remote gun sounds may not work properly!");
            } catch (NoSuchFieldException e) {
                ModularWarfare.LOGGER.warn("Dynamic Surroundings standard version detected - please use the distance-modified version for proper remote gun sound effects!");
            } catch (Exception e) {
                ModularWarfare.LOGGER.warn("Error checking Dynamic Surroundings version - remote gun sounds may not work properly: " + e.getMessage());
            }
        }
    }

    @Override
    public void load() {
        super.load();
        // Only claim the vanilla right-hand fallback when the optional HE bridge is installed.
        if (ModularWarfare.aniPlayer != null) {
            try {
                Class<?> elm = Class.forName("mchhui.he.feature.entitydisplay.EasyLivingModelHandler");
                java.util.function.Predicate<EntityLivingBase> ownsHand = living -> {
                    if (living.isDead || living.getHealth() <= 0) return false;
                    net.minecraft.item.Item item = living.getHeldItemMainhand().getItem();
                    if (!(item instanceof com.modularwarfare.common.guns.ItemGun)) return false;
                    com.modularwarfare.common.guns.GunType type = ((com.modularwarfare.common.guns.ItemGun) item).type;
                    return type != null && type.animationType == com.modularwarfare.common.guns.WeaponAnimationType.ENHANCED
                            && type.enhancedModel != null && type.enhancedModel.isAnimReady();
                };
                @SuppressWarnings("unchecked")
                java.util.function.BiConsumer<int[], net.minecraft.util.ResourceLocation> sink =
                        (java.util.function.BiConsumer<int[], net.minecraft.util.ResourceLocation>)
                        elm.getField("captureMwfMesh").get(null);
                elm.getField("rendersMwfMainHand").set(null, ownsHand);
                mchhui.hegltf.DataMesh.elmDrawCallback = sink;
                @SuppressWarnings("unchecked")
                java.util.function.Predicate<net.minecraft.item.ItemStack> idle =
                        (java.util.function.Predicate<net.minecraft.item.ItemStack>) elm.getField("reuseMwfIdle").get(null);
                com.modularwarfare.client.fpp.enhanced.renderers.RenderGunEnhanced.elmIdleDraw = idle;
            } catch (NoSuchFieldException oldEngine) {
                // Older HE builds draw both attachments.
            } catch (ReflectiveOperationException e) {
                ModularWarfare.LOGGER.warn("Could not install HE hand renderer hook", e);
            }
        }

        renderHooks = new ClientRenderHooks();
        MinecraftForge.EVENT_BUS.register(renderHooks);

        scopeUtils = new ScopeUtils();
        MinecraftForge.EVENT_BUS.register(scopeUtils);

        flashImage = new FlashSystem();
        MinecraftForge.EVENT_BUS.register(flashImage);

        attachmentUI = new AttachmentUI();
        MinecraftForge.EVENT_BUS.register(attachmentUI);

        gunUI = new GunUI();
        MinecraftForge.EVENT_BUS.register(gunUI);

        killFeedManager = new KillFeedManager();
        MinecraftForge.EVENT_BUS.register(new KillFeedRender(killFeedManager));

        autoSwitchToFirstView = new AutoSwitchToFirstView();
        MinecraftForge.EVENT_BUS.register(autoSwitchToFirstView);

        WeaponAnimations.registerAnimation("rifle", new AnimationRifle());
        WeaponAnimations.registerAnimation("rifle2", new AnimationRifle2());
        WeaponAnimations.registerAnimation("rifle3", new AnimationRifle3());
        WeaponAnimations.registerAnimation("rifle4", new AnimationRifle4());
        WeaponAnimations.registerAnimation("pistol", new AnimationPistol());
        WeaponAnimations.registerAnimation("revolver", new AnimationRevolver());
        WeaponAnimations.registerAnimation("shotgun", new AnimationShotgun());
        WeaponAnimations.registerAnimation("sniper", new AnimationSniperBottom());
        WeaponAnimations.registerAnimation("sniper_top", new AnimationSniperTop());
        WeaponAnimations.registerAnimation("sideclip", new AnimationSideClip());
        WeaponAnimations.registerAnimation("toprifle", new AnimationTopRifle());
        WeaponAnimations.registerAnimation("rocket_launcher", new AnimationRocketLauncher());

//        final Map<String, RenderPlayer> skinMap = Minecraft.getMinecraft().getRenderManager().getSkinMap();
//        for (final RenderPlayer renderer : skinMap.values()) {
//            setupLayers(renderer);
//        }
        Field field = ReflectionHelper.findField(RenderManager.class, "skinMap", "field_178636_l");
        try {
            Map<String, RenderPlayer> skinMap =
                (Map<String, RenderPlayer>)field.get(Minecraft.getMinecraft().getRenderManager());
            skinMap.clear();
            skinMap.put("default", new FakeRenderPlayer(Minecraft.getMinecraft().getRenderManager()));
            skinMap.put("slim", new FakeRenderPlayer(Minecraft.getMinecraft().getRenderManager(), true));
        } catch (IllegalArgumentException | IllegalAccessException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
        }
    }

    @Deprecated
    public void setupLayers(RenderPlayer renderer) {
//        MWFRenderHelper helper = new MWFRenderHelper(renderer);
//        helper.getLayerRenderers().add(0, new ResetHiddenModelLayer(renderer));
//        renderer.addLayer(new RenderLayerBackpack(renderer, renderer.getMainModel().bipedBodyWear));
//        renderer.addLayer(new RenderLayerBody(renderer, renderer.getMainModel().bipedBodyWear));
//        renderer.addLayer(new RenderLayerHeldGun(renderer));
    }

    @Override
    public void init() {
        super.init();
        SAFX.loadFXFromContentPacks();
        HudHoldUtil.disableHideGui(ModConfig.INSTANCE.general.disableHideGui);
        MinecraftForge.EVENT_BUS.register(HudHoldUtil.class);

        //Disable VAO on Mac computer (not compatibility)
        if (ModUtil.isMac()) {
            ModConfig.INSTANCE.model_optimization = false;
        }

        ((IReloadableResourceManager) Minecraft.getMinecraft().getResourceManager()).registerReloadListener(new ISelectiveResourceReloadListener() {
            @Override
            public void onResourceManagerReload(IResourceManager resourceManager,
                                                Predicate<IResourceType> resourcePredicate) {
                loadTextures();
            }
        });
        
        ModularWarfare.preloadTasklist.forEach((task)->{
            task.run();
        });
        ModularWarfare.preloadTasklist.clear();

        ClientCommandHandler.instance.registerCommand(new CommandMWClient());
        
        Programs.init();

        MwfAtomicDrawBridge.init();

        // 初始化灵敏度处理系统
        SensitivityHandler.getInstance();
    }

    public void loadTextures() {
        long totalTime = System.currentTimeMillis();
        AtomicShaderCompat.clearGlowMapCache();
        IResourceManager resources = Minecraft.getMinecraft().getResourceManager();
        Set<String> weaponSkins = new TreeSet<>();

        // These shared textures are bound directly, outside the content pack texture lists.
        // Start them before the skin queue so the first shot never waits for a PNG decode.
        registerLazyTexture(GunUI.SNAP_SHADOW, false);
        for (String name : new String[] {"smoke_effect", "smoke_es", "muzzleflash2x2",
                "anim_dirt_dying", "hitsdirt2x2", "smallstone"}) {
            registerLazyTexture(new ResourceLocation(ModularWarfare.MOD_ID, "textures/particles/" + name + ".png"), false);
        }

        // Skins: lazy placeholder + async upload (same path as effects/masks).
        long skinTime = System.currentTimeMillis();
        int lazySkin = 0;
        for (java.util.Map.Entry<SkinType, BaseType> entry : preloadSkinTypes.entrySet()) {
            SkinType skin = entry.getKey();
            BaseType type = entry.getValue();
            if (skin == null || type == null || skin.textures == null) {
                continue;
            }
            boolean linear = skin.sampling.equals(SkinType.Sampling.LINEAR);
            ResourceLocation albedo = null;
            for (int i = 0; i < skin.textures.length; i++) {
                ResourceLocation resource = new ResourceLocation(ModularWarfare.MOD_ID,
                        String.format(skin.textures[i].format, type.getAssetDir(), skin.getSkin()));
                registerLazyTexture(resource, linear);
                lazySkin++;
                if (skin.textures[i] == SkinType.Texture.BASIC) {
                    albedo = resource;
                }
            }
            if (albedo != null && AtomicShaderCompat.isAtomicLoaded()) {
                if (type instanceof GunType || type instanceof BulletType) {
                    weaponSkins.add(albedo.getPath());
                }
                // Glow: register lazy only when the file exists (avoid MISSING cache).
                ResourceLocation glow = new ResourceLocation(ModularWarfare.MOD_ID,
                        String.format("skins/%s/%s_glow.png", type.getAssetDir(), skin.getSkin()));
                try (IResource ignoredGlow = resources.getResource(glow)) {
                    registerLazyTexture(glow, linear);
                    lazySkin++;
                } catch (Throwable ignored) {
                }
            }
        }
        ModularWarfare.LOGGER.info(String.format("Registered %d skin textures as lazy (%dms)", lazySkin,
                System.currentTimeMillis() - skinTime));

        // Effects / flash / trail / overlay / hands: register lazy placeholders (no full decode at startup).
        long textureTime = System.currentTimeMillis();
        int lazyEffect = 0;
        for (com.modularwarfare.common.textures.TextureType type : preloadTextureTypes) {
            if (type == null || type.resourceLocations == null) {
                continue;
            }
            boolean linear = type.sampling.equals(SkinType.Sampling.LINEAR);
            for (ResourceLocation loc : type.resourceLocations) {
                registerLazyTexture(loc, linear);
                lazyEffect++;
            }
        }
        ModularWarfare.LOGGER.info(String.format("Registered %d effect textures as lazy (%dms)", lazyEffect,
                System.currentTimeMillis() - textureTime));

        long maskTime = System.currentTimeMillis();
        int lazyMask = 0;
        for (ResourceLocation loc : preloadMaskResource) {
            boolean useLinearSampling = false;
            for (ItemAttachment attachment : ModularWarfare.attachmentTypes.values()) {
                if (attachment.type.attachmentType == AttachmentPresetEnum.Sight) {
                    AttachmentRenderConfig config =
                            ModularWarfare.getRenderConfig(attachment.type, AttachmentRenderConfig.class);
                    if (config != null && config.sight != null
                            && loc.toString().contains(config.sight.maskTexture)) {
                        useLinearSampling = config.sight.maskLinearSampling;
                        break;
                    }
                }
            }
            registerLazyTexture(loc, useLinearSampling);
            lazyMask++;
        }
        ModularWarfare.LOGGER.info(String.format("Registered %d mask textures as lazy (%dms)", lazyMask,
                System.currentTimeMillis() - maskTime));
        if (AtomicShaderCompat.isPipelineEnabled()) {
            warmWeaponMaterials(resources, weaponSkins);
        }
        ModularWarfare.LOGGER.info(String.format("Texture setup done (total: %dms)", System.currentTimeMillis() - totalTime));
    }

    // Atomic owns a separate decoded normal/material cache. Even BASIC-only skins can have
    // sibling maps. Only warm real pairs during resource loading, never during a draw.
    private static void warmWeaponMaterials(IResourceManager resources, Set<String> albedos) {
        // Bound both GPU storage (RGBA8) and the share of Atomic's entity LRU used by large packs.
        long remainingPixels = 40L * 1024 * 1024;
        int remainingEntries = 64;
        for (String path : albedos) {
            if (remainingEntries == 0 || remainingPixels == 0) {
                break;
            }
            String stem = path.substring(0, path.length() - ".png".length());
            long pixels = mapPixels(resources, stem + "_n.png") + mapPixels(resources, stem + "_s.png");
            if (pixels <= 0 || pixels > remainingPixels) {
                continue;
            }
            AtomicShaderCompat.warmStandalonePbrMaps(new ResourceLocation(ModularWarfare.MOD_ID, path));
            remainingPixels -= pixels;
            remainingEntries--;
        }
    }

    private static long mapPixels(IResourceManager resources, String path) {
        try {
            PngSizeInfo size = PngSizeInfo.makeFromResource(
                    resources.getResource(new ResourceLocation(ModularWarfare.MOD_ID, path)));
            return (long) size.pngWidth * size.pngHeight;
        } catch (IOException | RuntimeException missing) {
            return 0L;
        }
    }

    private void registerLazyTexture(ResourceLocation loc, boolean linear) {
        if (loc == null) {
            return;
        }
        net.minecraft.client.renderer.texture.ITextureObject existing =
                Minecraft.getMinecraft().getTextureManager().getTexture(loc);
        if (existing instanceof com.modularwarfare.client.texture.LazyLoadTexture) {
            TextureSamplingRegistry.register(loc, linear);
            return;
        }
        try {
            Minecraft.getMinecraft().getTextureManager().loadTexture(loc,
                    new com.modularwarfare.client.texture.LazyLoadTexture(loc, linear));
        } catch (Throwable t) {
            ModularWarfare.LOGGER.warn("Failed to register lazy texture " + loc + ": " + t.getMessage());
        }
    }

    @SubscribeEvent
    public void onModelRegistry(ModelRegistryEvent event) {

        for (ItemGun itemGun : ModularWarfare.gunTypes.values()) {
            ModelLoader.setCustomModelResourceLocation(itemGun, 0, new ModelResourceLocation(ModularWarfare.MOD_ID + ":" + itemGun.type.internalName));
        }

        for (ItemMelee itemMelee : ModularWarfare.meleeTypes.values()) {
            ModelLoader.setCustomModelResourceLocation(itemMelee, 0,
                    new ModelResourceLocation(ModularWarfare.MOD_ID + ":" + itemMelee.type.internalName));
        }
        
        for (ItemAmmo itemAmmo : ModularWarfare.ammoTypes.values()) {
            ModelLoader.setCustomModelResourceLocation(itemAmmo, 0, new ModelResourceLocation(ModularWarfare.MOD_ID + ":" + itemAmmo.type.internalName));
        }

        for (ItemAttachment itemAttachment : ModularWarfare.attachmentTypes.values()) {
            ModelLoader.setCustomModelResourceLocation(itemAttachment, 0, new ModelResourceLocation(ModularWarfare.MOD_ID + ":" + itemAttachment.type.internalName));
        }

        for (ItemBullet itemBullet : ModularWarfare.bulletTypes.values()) {
            ModelLoader.setCustomModelResourceLocation(itemBullet, 0, new ModelResourceLocation(ModularWarfare.MOD_ID + ":" + itemBullet.type.internalName));
        }

        for (ItemMWArmor itemArmor : ModularWarfare.armorTypes.values()) {
            ModelLoader.setCustomModelResourceLocation(itemArmor, 0, new ModelResourceLocation(ModularWarfare.MOD_ID + ":" + itemArmor.internalName));
        }

        for (ItemSpecialArmor itemArmor : ModularWarfare.specialArmorTypes.values()) {
            ModelLoader.setCustomModelResourceLocation(itemArmor, 0, new ModelResourceLocation(ModularWarfare.MOD_ID + ":" + itemArmor.type.internalName));
        }

        for (ItemSpray itemSpray : ModularWarfare.sprayTypes.values()) {
            ModelLoader.setCustomModelResourceLocation(itemSpray, 0, new ModelResourceLocation(ModularWarfare.MOD_ID + ":" + itemSpray.type.internalName));
        }

        for (ItemBackpack itemBackpack : ModularWarfare.backpackTypes.values()) {
            ModelLoader.setCustomModelResourceLocation(itemBackpack, 0, new ModelResourceLocation(ModularWarfare.MOD_ID + ":" + itemBackpack.type.internalName));
        }

        for (ItemGrenade itemGrenade : ModularWarfare.grenadeTypes.values()) {
            ModelLoader.setCustomModelResourceLocation(itemGrenade, 0, new ModelResourceLocation(ModularWarfare.MOD_ID + ":" + itemGrenade.type.internalName));
        }

        ModelLoader.setCustomModelResourceLocation(itemLight, 0, new ModelResourceLocation(itemLight.getRegistryName(), "inventory"));

    }

    @Override
    public void forceReload() {
        FMLClientHandler.instance().refreshResources(new IResourceType[0]);
    }

    /**
     * Helper method that sorts out packages with staticModel name input
     * For example, the staticModel class "com.modularwarfare.client.staticModel.mw.ModelMP5"
     * is referenced in the type file by the string "mw.MP5"
     */
    private String getModelName(String in) {
        //Split about dots
        String[] split = in.split("\\.");
        //If there is no dot, our staticModel class is in the default staticModel package
        if (split.length == 1)
            return in;
            //Otherwise, we need to slightly rearrange the wording of the string for it to make sense
        else if (split.length > 1) {
            String out = split[split.length - 1];
            for (int i = split.length - 2; i >= 0; i--) {
                out = split[i] + "." + out;
            }
            return out;
        }
        return in;
    }

    /**
     * Generic staticModel loader method for getting staticModel classes and casting them to the required class type
     */
    @Override
    public <T> T loadModel(String s, String shortName, Class<T> typeClass) {
        if (s == null || shortName == null)
            return null;
        try {
            return typeClass.cast(Class.forName(modelDir + getModelName(s)).getConstructor().newInstance());
        } catch (Exception e) {
            ModularWarfare.LOGGER.error("Failed to load staticModel : " + shortName + " (" + s + ")");
            e.printStackTrace();
        }
        return null;
    }

    @Override
    public void reloadModels(boolean reloadSkins) {
        // Drop shared GLTF geometry + cancel GPU queue; type.reloadModel only rebuilds metadata.
        mchhui.hegltf.GltfGpuUploadScheduler.clear();
        EnhancedModel.clearCache();
        if (gunEnhancedRenderer != null) {
            gunEnhancedRenderer.resetModels();
        }
        if (grenadeEnhancedRenderer != null) {
            grenadeEnhancedRenderer.resetModels();
        }
        for (BaseType baseType : ModularWarfare.baseTypes) {
            // Always rebuild enhanced/basic model wrappers after cache clear (lazy — no sync GLTF parse).
            baseType.reloadModel();
        }
        if (reloadSkins) {
            forceReload();  
        }
        System.gc();
    }

    @Override
    public void reloadFX() {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            SAFX.FXList.clear();
            SAFX.loadFXList();
            ModularWarfare.LOGGER.info("Reloaded SAFX. You need use Sneak + F3 to reload textures.");
        });
    }

    @Override
    public void generateJsonModels(ArrayList<BaseType> types) {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();

        GenerateJsonModelsEvent event = new GenerateJsonModelsEvent();
        MinecraftForge.EVENT_BUS.post(event);

        for (BaseType type : types) {
            if (type.contentPack == null)
                continue;

            File contentPackDir = new File(ModularWarfare.CONTENT_DIR, type.contentPack);

            if (zipJar.matcher(contentPackDir.getName()).matches())
                continue;

            if (contentPackDir.exists() && contentPackDir.isDirectory()) {

                File itemModelsDir = new File(contentPackDir, "/assets/modularwarfare/models/item");
                if (!itemModelsDir.exists())
                    itemModelsDir.mkdirs();

                File typeModel = new File(itemModelsDir, type.internalName + ".json");
                if (!typeModel.exists()) {
                    if (type instanceof ArmorType) {
                        ArmorType armorType = (ArmorType) type;
                        for (ArmorInfo armorInfo : armorType.armorTypes.values()) {
                            String internalName = armorInfo.internalName != null ? armorInfo.internalName : armorType.internalName;
                            typeModel = new File(itemModelsDir, internalName + ".json");
                            try {
                                FileWriter fileWriter = new FileWriter(typeModel, false);
                                gson.toJson(createJson(type, internalName), fileWriter);
                                fileWriter.flush();
                                fileWriter.close();
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                        }
                    } else {
                        try {
                            FileWriter fileWriter = new FileWriter(typeModel, false);
                            gson.toJson(createJson(type), fileWriter);
                            fileWriter.flush();
                            fileWriter.close();
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    }
                }
            }

            /**
             * Create directories & files for .render.json if they don't exist
             */
            if (ModularWarfare.DEV_ENV) {
                final File dir = new File(contentPackDir, "/" + type.getAssetDir() + "/render");
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                final File renderFile = new File(dir, type.internalName + ".render.json");
                if (!renderFile.exists()) {
                    try {
                        FileWriter fileWriter = new FileWriter(renderFile, true);
                        if (type instanceof GunType) {
                            if (((GunType) type).animationType.equals(WeaponAnimationType.ENHANCED)) {
                                GunEnhancedRenderConfig renderConfig = new GunEnhancedRenderConfig();
                                renderConfig.modelFileName = type.internalName.replaceAll(type.contentPack + ".", "");
                                renderConfig.modelFileName = renderConfig.modelFileName + ".glb";
                                gson.toJson(renderConfig, fileWriter);
                            } else {
                                GunRenderConfig renderConfig = new GunRenderConfig();
                                renderConfig.modelFileName = type.internalName.replaceAll(type.contentPack + ".", "");
                                renderConfig.modelFileName = renderConfig.modelFileName + ".obj";
                                gson.toJson(renderConfig, fileWriter);
                            }
                            fileWriter.flush();
                            fileWriter.close();
                        }else if(type instanceof GrenadeType){
                            
                        } if(type instanceof MeleeType) {
                            MeleeRenderConfig renderConfig = new MeleeRenderConfig();
                            renderConfig.modelFileName = type.internalName.replaceAll(type.contentPack + ".", "");
                            renderConfig.modelFileName = renderConfig.modelFileName + ".glb";
                            gson.toJson(renderConfig, fileWriter);

                            fileWriter.flush();
                            fileWriter.close();
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        }
    }

    @Override
    public void generateJsonSounds(Collection<BaseType> types, boolean replace) {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        HashMap<String, ArrayList<String>> cpSounds = new HashMap<String, ArrayList<String>>();

        for (BaseType baseType : types) {
            if (baseType.contentPack == null)
                continue;

            String contentPack = baseType.contentPack;

            if (!cpSounds.containsKey(contentPack))
                cpSounds.put(contentPack, new ArrayList<String>());

            for (String soundEventKey : baseType.weaponSoundMap.keySet()) {
                ArrayList<SoundEntry> soundEntries = baseType.weaponSoundMap.get(soundEventKey);
                for (SoundEntry soundEntry : soundEntries) {
                    if (soundEntry.soundName != null && !cpSounds.get(contentPack).contains(soundEntry.soundName))
                        cpSounds.get(contentPack).add(soundEntry.soundName);

                    if (soundEntry.soundNameDistant != null && !cpSounds.get(contentPack).contains(soundEntry.soundNameDistant))
                        cpSounds.get(contentPack).add(soundEntry.soundNameDistant);
                }
            }
        }

        for (String contentPack : cpSounds.keySet()) {
            try {
                File contentPackDir = new File(ModularWarfare.CONTENT_DIR, contentPack);
                if (contentPackDir.exists() && contentPackDir.isDirectory()) {
                    ArrayList<String> soundEntries = cpSounds.get(contentPack);
                    if (soundEntries != null && !soundEntries.isEmpty()) {
                        Path assetsDir = Paths.get(ModularWarfare.CONTENT_DIR.getAbsolutePath() + "/" + contentPack + "/assets/modularwarfare/");
                        if (!Files.exists(assetsDir))
                            Files.createDirectories(assetsDir);
                        Path soundsFile = Paths.get(assetsDir + "/sounds.json");

                        boolean soundsExists = Files.exists(soundsFile);
                        boolean shouldCreate = soundsExists ? replace : true;
                        if (shouldCreate) {
                            if (!soundsExists)
                                Files.createFile(soundsFile);

                            ArrayList<String> jsonEntries = new ArrayList<String>();
                            String format = "\"%s\":{\"category\": \"player\",\"subtitle\": \"MW Sound\",\"sounds\": [\"modularwarfare:%s\"]}";
                            jsonEntries.add("{");
                            for (int i = 0; i < soundEntries.size(); i++) {
                                if (i + 1 < soundEntries.size()) {
                                    // add comma
                                    jsonEntries.add(format.replaceAll("%s", soundEntries.get(i)) + ",");
                                } else {
                                    // no comma
                                    jsonEntries.add(format.replaceAll("%s", soundEntries.get(i)));
                                }
                            }
                            jsonEntries.add("}");
                            Files.write(soundsFile, jsonEntries, StandardCharsets.UTF_8);
                        }
                    }
                }
            } catch (Exception exception) {
                if (ModularWarfare.DEV_ENV) {
                    exception.printStackTrace();
                } else {
                    ModularWarfare.LOGGER.error(String.format("Failed to create sounds.json for content pack '%s'", contentPack));
                }
            }
        }
    }

    @Override
    public void generateLangFiles(ArrayList<BaseType> types, boolean replace) {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        HashMap<String, ArrayList<BaseType>> langEntryMap = new HashMap<String, ArrayList<BaseType>>();

        for (BaseType baseType : types) {
            if (baseType.contentPack == null)
                continue;

            String contentPack = baseType.contentPack;

            if (!langEntryMap.containsKey(contentPack))
                langEntryMap.put(contentPack, new ArrayList<BaseType>());

            if (baseType.displayName != null && !langEntryMap.get(contentPack).contains(baseType))
                langEntryMap.get(contentPack).add(baseType);

            if (baseType instanceof ArmorType)
                langEntryMap.get(contentPack).add(baseType);
        }

        for (String contentPack : langEntryMap.keySet()) {
            try {
                File contentPackDir = new File(ModularWarfare.CONTENT_DIR, contentPack);
                if (contentPackDir.exists() && contentPackDir.isDirectory()) {
                    ArrayList<BaseType> langEntries = langEntryMap.get(contentPack);
                    if (langEntries != null && !langEntries.isEmpty()) {
                        Path langDir = Paths.get(ModularWarfare.CONTENT_DIR.getAbsolutePath() + "/" + contentPack + "/assets/modularwarfare/lang/");
                        if (!Files.exists(langDir))
                            Files.createDirectories(langDir);
                        Path langPath = Paths.get(langDir + "/en_US.lang");

                        boolean soundsExists = Files.exists(langPath);
                        boolean shouldCreate = soundsExists ? replace : true;
                        if (shouldCreate) {
                            if (!soundsExists)
                                Files.createFile(langPath);

                            ArrayList<String> jsonEntries = new ArrayList<String>();
                            String format = "item.%s.name=%s";
                            for (int i = 0; i < langEntries.size(); i++) {
                                BaseType type = langEntries.get(i);
                                if (type instanceof ArmorType) {
                                    ArmorType armorType = (ArmorType) type;
                                    for (ArmorInfo armorInfo : armorType.armorTypes.values()) {
                                        String internalName = armorInfo.internalName != null ? armorInfo.internalName : armorType.internalName;
                                        jsonEntries.add(String.format(format, internalName, armorInfo.displayName));
                                    }
                                } else {
                                    jsonEntries.add(String.format(format, type.internalName, type.displayName));
                                }
                            }
                            Files.write(langPath, jsonEntries, StandardCharsets.UTF_8);
                        }
                    }
                }
            } catch (Exception exception) {
                if (ModularWarfare.DEV_ENV) {
                    exception.printStackTrace();
                } else {
                    ModularWarfare.LOGGER.error(String.format("Failed to create sounds.json for content pack '%s'", contentPack));
                }
            }
        }
    }

    private ItemModelExport createJson(BaseType type) {
        ItemModelExport exportedModel = new ItemModelExport();

        if (!(type instanceof GunType) && !(type instanceof GrenadeType) && !(type instanceof MeleeType)) {
            exportedModel.display.thirdperson_lefthand.scale[0] = 0.4f;
            exportedModel.display.thirdperson_lefthand.scale[1] = 0.4f;
            exportedModel.display.thirdperson_lefthand.scale[2] = 0.4f;

            exportedModel.display.thirdperson_righthand.scale[0] = 0.4f;
            exportedModel.display.thirdperson_righthand.scale[1] = 0.4f;
            exportedModel.display.thirdperson_righthand.scale[2] = 0.4f;
        } else {
            exportedModel.display.thirdperson_lefthand.scale[0] = 0.0f;
            exportedModel.display.thirdperson_lefthand.scale[1] = 0.0f;
            exportedModel.display.thirdperson_lefthand.scale[2] = 0.0f;

            exportedModel.display.thirdperson_righthand.scale[0] = 0.0f;
            exportedModel.display.thirdperson_righthand.scale[1] = 0.0f;
            exportedModel.display.thirdperson_righthand.scale[2] = 0.0f;
        }
        exportedModel.setBaseLayer(type.getAssetDir() + "/" + (type.iconName != null ? type.iconName : type.internalName));
        return exportedModel;
    }

    private ItemModelExport createJson(BaseType type, String iconName) {
        ItemModelExport exportedModel = new ItemModelExport();

        exportedModel.display.thirdperson_lefthand.scale[0] = 0.4f;
        exportedModel.display.thirdperson_lefthand.scale[1] = 0.4f;
        exportedModel.display.thirdperson_lefthand.scale[2] = 0.4f;

        exportedModel.display.thirdperson_righthand.scale[0] = 0.4f;
        exportedModel.display.thirdperson_righthand.scale[1] = 0.4f;
        exportedModel.display.thirdperson_righthand.scale[2] = 0.4f;

        exportedModel.setBaseLayer(type.getAssetDir() + "/" + iconName);
        return exportedModel;
    }

    @Override
    public void playSound(MWSound sound) {
        SoundEvent soundEvent = modSounds.get(sound.soundName);
        if (soundEvent == null) {
            ModularWarfare.LOGGER.error(String.format("The sound named '%s' does not exist. Skipping playSound", sound.soundName));
            return;
        }
        
        if(dsSurroundLoaded) {
            DSSoundSystem.playSound(sound.blockPos, soundEvent, sound.volume, sound.pitch);
        } else {
            Minecraft.getMinecraft().world.playSound(Minecraft.getMinecraft().player, sound.blockPos, soundEvent, SoundCategory.PLAYERS, sound.volume, sound.pitch);
        }
    }

    public void playSoundLinear(MWSound sound) {
        SoundEvent soundEvent = modSounds.get(sound.soundName);
        if (soundEvent == null) {
            ModularWarfare.LOGGER.error(String.format("The sound named '%s' does not exist. Skipping playSound", sound.soundName));
            return;
        }
        
        if(dsSurroundLoaded) {
            DSSoundSystem.playSoundLinear(sound.blockPos, soundEvent, sound.volume, sound.pitch);
        } else {
            Minecraft.getMinecraft().world.playSound(Minecraft.getMinecraft().player, sound.blockPos, soundEvent, SoundCategory.PLAYERS, sound.volume, sound.pitch);
        }
    }

    @Override
    public void registerSound(String soundName) {
        ResourceLocation resourceLocation = new ResourceLocation(ModularWarfare.MOD_ID, soundName);
        modSounds.put(soundName, new SoundEvent(resourceLocation).setRegistryName(resourceLocation));
    }

    @SubscribeEvent
    public void registerSounds(RegistryEvent.Register<SoundEvent> event) {
        IForgeRegistry<SoundEvent> registry = event.getRegistry();
        for (WeaponSoundType weaponSoundType : WeaponSoundType.values()) {
            if (weaponSoundType.defaultSound != null) {
                registerSound(weaponSoundType.defaultSound);
                //registry.register(modSounds.get(weaponSoundType.defaultSound));
            }
        }
        
        for (SoundEvent soundEvent : modSounds.values()) {
            if(!registry.containsKey(soundEvent.getRegistryName())) {
                registry.register(soundEvent);  
            }
        }
    }

    @SubscribeEvent
    public void registerEntities(RegistryEvent.Register<EntityEntry> event) {

        if (FMLCommonHandler.instance().getEffectiveSide() == Side.CLIENT) {

            //RENDER SHELL EJECTION
            RenderingRegistry.registerEntityRenderingHandler(EntityShell.class, RenderShell.FACTORY);

            //RENDER GRENADES
            RenderingRegistry.registerEntityRenderingHandler(EntityGrenade.class, RenderGrenadeEntity.FACTORY);
            RenderingRegistry.registerEntityRenderingHandler(EntitySmokeGrenade.class, RenderGrenadeEntity.FACTORY);
            RenderingRegistry.registerEntityRenderingHandler(EntityStunGrenade.class, RenderGrenadeEntity.FACTORY);
            RenderingRegistry.registerEntityRenderingHandler(EntityGasGrenade.class, RenderGrenadeEntity.FACTORY);

            RenderingRegistry.registerEntityRenderingHandler(EntityItemLoot.class, RenderItemLoot.FACTORY);

            RenderingRegistry.registerEntityRenderingHandler(EntityBulletClient.class, RenderBullet.FACTORY);
            
            //RENDER PROJECTILES
            RenderingRegistry.registerEntityRenderingHandler(EntityExplosiveProjectile.class, RenderProjectile.FACTORY);
            RenderingRegistry.registerEntityRenderingHandler(EntityThrowerProjectile.class, RenderProjectile.FACTORY);

            RenderingRegistry.registerEntityRenderingHandler(EntityCustomFire.class, RenderCustomFire.FACTORY);
        }

    }

    @Override
    public void onShootAnimation(EntityPlayer player, String wepType, int fireTickDelay, float recoilPitch, float recoilYaw) {
        GunType gunType = ModularWarfare.gunTypes.get(wepType).type;
        if (gunType != null) {
            if (gunType.animationType == WeaponAnimationType.BASIC) {
                ClientRenderHooks.getAnimMachine(player).triggerShoot((ModelGun) gunType.model, gunType, fireTickDelay);
            } else {
                float recoilYawFactor = (float) (gunType.recoilYaw * 0.5);
                float recoilRandomYawFactor = (float) (gunType.randomRecoilYaw * 0.5);
                float rand=(float) Math.random();
                float newBobTarget = lastBobbingParm*(recoilRandomYawFactor + recoilYawFactor*Math.abs(rand))*((GunEnhancedRenderConfig)gunType.enhancedModel.config).extra.bobbingFactor;
                
                // 平滑过渡到新的目标值
                float blendFactor = 0.6f; // 新旧值的混合系数
                ClientEventHandler.cemeraBobTarget = ClientEventHandler.cemeraBobTarget * (1 - blendFactor) + newBobTarget * blendFactor;
                
                // 给一个与当前运动方向相关的初始速度
                float velocityFactor = Math.signum(newBobTarget - ClientEventHandler.cemeraBobbing) * 0.15f;
                ClientEventHandler.cemeraBobVelocity += newBobTarget * velocityFactor;
                
                lastBobbingParm=-lastBobbingParm;
                AnimationController controller=AnimationController.getController(player,(GunEnhancedRenderConfig) gunType.enhancedModel.config);
                ClientRenderHooks.getEnhancedAnimMachine(player).triggerShoot(controller,(ModelEnhancedGun) gunType.enhancedModel,
                        gunType, fireTickDelay);
            }
        }
    }

    @Override
    public void onReloadAnimation(EntityPlayer player, String wepType, int reloadTime, int reloadCount, int reloadType) {
        ClientTickHandler.playerReloadCooldown.put(player.getUniqueID(), reloadTime);
        ItemGun gunType = ModularWarfare.gunTypes.get(wepType);
        if (gunType != null) {
            if (gunType.type.animationType == WeaponAnimationType.BASIC) {
                ClientRenderHooks.getAnimMachine(player).triggerReload(reloadTime, reloadCount, (ModelGun) gunType.type.model, ReloadType.getTypeFromInt(reloadType), player.isSprinting());
            } else {
                AnimationController controller=AnimationController.getController(player,(GunEnhancedRenderConfig) gunType.type.enhancedModel.config);
                ClientRenderHooks.getEnhancedAnimMachine(player).triggerReload(controller,player,reloadTime, reloadCount, (ModelEnhancedGun) gunType.type.enhancedModel, ReloadType.getTypeFromInt(reloadType));
            }
        }
    }
    
    @Override
    public void onShootFailedAnimation(EntityPlayer player, String wepType) {
        ItemGun gunType = ModularWarfare.gunTypes.get(wepType);
        if (gunType != null) {
            if (gunType.type.animationType == WeaponAnimationType.ENHANCED) {
                AnimationController controller=AnimationController.getController(player,(GunEnhancedRenderConfig) gunType.type.enhancedModel.config);
                ClientRenderHooks.getEnhancedAnimMachine(player).triggerShoot(controller,(ModelEnhancedGun)gunType.type.enhancedModel, gunType.type, 0,true);
            }
        }
    }
    
    @Override
    public void onModeChangeAnimation(EntityPlayer player, String wepType) {
        ItemGun gunType = ModularWarfare.gunTypes.get(wepType);
        if (gunType != null) {
            if (gunType.type.animationType == WeaponAnimationType.ENHANCED) {
                if(AnimationController.getController(player, null)!=null) {
                    AnimationController.getController(player, null).MODE_CHANGE=0;
                }
            }
        }
    }

    @Override
    public World getClientWorld() {
        return FMLClientHandler.instance().getClient().world;
    }

    @Override
    public void registerEventHandlers() {
        super.registerEventHandlers();
        MinecraftForge.EVENT_BUS.register(new ClientEventHandler());
        MinecraftForge.EVENT_BUS.register(new OBBPlayerManager());
        MinecraftForge.EVENT_BUS.register(new GunTransformHUD());
        MinecraftForge.EVENT_BUS.register(new RenderGuiHandler());
        MinecraftForge.EVENT_BUS.register(stunPotionClientHandler);
        KeyInputHandler.registerKeys();
    }

    @Override
    public void applyStunClientEffect(EntityLivingBase entity, int amplifier) {
        stunPotionClientHandler.applyEffect(entity, amplifier);
    }

    @Override
    public void removeStunClientEffect(EntityLivingBase entity) {
        stunPotionClientHandler.removeEffect(entity);
    }


    @Override
    public void addBlood(final EntityLivingBase living, final int amount, final boolean onhit) {
        if (onhit) {
            this.addBlood(living, amount);
        }
    }

    @Override
    public void playHitmarker(boolean headshot) {
        if (ModConfig.INSTANCE.hud.hitmarkers) {
            if(dsSurroundLoaded) {
                DSSoundSystem.playSelfSound(
                    ClientProxy.modSounds.get("hitmarker"), 
                    1.0f,  // 音量
                    headshot ? 4.0f : 1.0f  // 爆头时音调更高
                );
            } else {
                // 原版音效播放逻辑
                Minecraft.getMinecraft().getSoundHandler().playSound(
                    PositionedSoundRecord.getRecord(
                        ClientProxy.modSounds.get("hitmarker"), 
                        1f, 
                        headshot ? 4f : 1f
                    )
                );
            }
            ClientProxy.gunUI.addHitMarker(headshot);
        }
    }

    @Override
    public void addBlood(final EntityLivingBase living, final int amount) {
        if (!ModConfig.INSTANCE.client.enableBloodParticle) {
            return;
        }
        for (int k = 0; k < amount; ++k) {
            float attenuator = 0.3f;
            double mX = -MathHelper.sin(living.rotationYaw / 180.0f * 3.1415927f) * MathHelper.cos(living.rotationPitch / 180.0f * 3.1415927f) * attenuator;
            double mZ = MathHelper.cos(living.rotationYaw / 180.0f * 3.1415927f) * MathHelper.cos(living.rotationPitch / 180.0f * 3.1415927f) * attenuator;
            double mY = -MathHelper.sin(living.rotationPitch / 180.0f * 3.1415927f) * attenuator + 0.1f;
            attenuator = 0.02f;
            final float var5 = living.getRNG().nextFloat() * 3.1415927f * 2.0f;
            attenuator *= living.getRNG().nextFloat();
            mX += Math.cos(var5) * attenuator;
            mY += (living.getRNG().nextFloat() - living.getRNG().nextFloat()) * 0.1f;
            mZ += Math.sin(var5) * attenuator;
            final Particle blood = new EntityBloodFX(living.getEntityWorld(), living.posX, living.posY + 0.5 + living.getRNG().nextDouble() * 0.7, living.posZ, living.motionX * 2.0 + mX, living.motionY + mY, living.motionZ * 2.0 + mZ, 0.0);
            Minecraft.getMinecraft().effectRenderer.addEffect(blood);
        }
    }

    @Override
    public void resetSens() {
        ClientRenderHooks.isAimingScope = false;
        ClientRenderHooks.isAiming = false;
    }

    @Override
    public void spawnExplosionParticle(World world, double x, double y, double z) {
        if(!world.isRemote) {
            super.spawnExplosionParticle(world, x, y, z);
            return;
        }
        final Particle explosionParticle = new ParticleExplosion(world, x, y, z);
        Minecraft.getMinecraft().effectRenderer.addEffect(explosionParticle);
    }

    @Override
    public void spawnExplosionParticle(World world, double x, double y, double z, String modelPath, String texturePath) {
        if(!world.isRemote) {
            super.spawnExplosionParticle(world, x, y, z, modelPath, texturePath);
            return;
        }
        final Particle explosionParticle = new ParticleExplosion(world, x, y, z, modelPath, texturePath);
        Minecraft.getMinecraft().effectRenderer.addEffect(explosionParticle);
    }

    @Override
    public void spawnExplosionParticle(World world, double x, double y, double z, String modelPath, String texturePath, boolean causesFire) {
        if(!world.isRemote) {
            super.spawnExplosionParticle(world, x, y, z, modelPath, texturePath, causesFire);
            return;
        }
        final Particle explosionParticle = new ParticleExplosion(world, x, y, z, modelPath, texturePath, null, causesFire);
        Minecraft.getMinecraft().effectRenderer.addEffect(explosionParticle);
    }

    public void spawnRocketParticle(World world, double x, double y, double z) {
        if(!world.isRemote) {
            super.spawnRocketParticle(world, x, y, z);
            return;
        }
        final Particle rocketParticle = new ParticleRocket(world, x, y, z);
        Minecraft.getMinecraft().effectRenderer.addEffect(rocketParticle);
    }
    
    @Override
    public void playFlashSound(EntityPlayer entityPlayer) {
        Minecraft.getMinecraft().getSoundHandler().playSound(new PositionedSoundRecord(ModSounds.FLASHED, SoundCategory.PLAYERS, (float) FlashSystem.flashValue / 1000, 1, (float) entityPlayer.posX, (float) entityPlayer.posY, (float) entityPlayer.posZ));
        Minecraft.getMinecraft().getSoundHandler().playSound(new PositionedSoundRecord(ModSounds.FLASHED, SoundCategory.PLAYERS, 5.0f, 0.2f, (float) entityPlayer.posX, (float) entityPlayer.posY, (float) entityPlayer.posZ));
        Minecraft.getMinecraft().getSoundHandler().playSound(new PositionedSoundRecord(ModSounds.FLASHED, SoundCategory.PLAYERS, 5.0f, 0.1f, (float) entityPlayer.posX, (float) entityPlayer.posY, (float) entityPlayer.posZ));
    }
}
