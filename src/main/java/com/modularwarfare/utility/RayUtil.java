package com.modularwarfare.utility;

import com.modularwarfare.ModConfig;
import com.modularwarfare.ModularWarfare;
import com.modularwarfare.api.EntityShootingAPI;
import com.modularwarfare.api.ballistics.GetLivingAABBEvent;
import com.modularwarfare.client.ClientProxy;
import com.modularwarfare.client.ClientRenderHooks;
import com.modularwarfare.common.entity.grenades.EntityGrenade;
import com.modularwarfare.common.guns.*;
import com.modularwarfare.common.handler.ServerTickHandler;
import com.modularwarfare.common.playerstate.PlayerStateManager;
import com.modularwarfare.utility.raycast.hits.BulletHit;
import com.modularwarfare.utility.raycast.obb.EntityOBBManager;
import com.modularwarfare.utility.raycast.obb.OBBModelBox;
import com.modularwarfare.utility.raycast.obb.OBBModelBox.RayCastResult;
import com.modularwarfare.utility.raycast.obb.OBBModelObject;
import com.modularwarfare.utility.raycast.obb.OBBPlayerManager;
import com.modularwarfare.client.fpp.basic.renderers.RenderParameters;
import com.modularwarfare.utility.vector.Vector3f;
import com.teamderpy.shouldersurfing.client.ShoulderHelper;
import com.teamderpy.shouldersurfing.client.ShoulderInstance;
import mchhui.modularmovements.coremod.ModularMovementsHooks;
import mchhui.modularmovements.tactical.client.ClientListener;
import mchhui.modularmovements.tactical.server.ServerListener;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntitySelectors;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.ArrayList;

public class RayUtil {

    private static class AimingPoint {
        double currentX = 0;
        double currentY = 0;
        double targetX = 0;
        double targetY = 0;
        double startX = 0;
        double startY = 0;
        float lastAccuracy = 0;
        long accuracyChangeTime = 0;
    }
    
    private static AimingPoint mainAimPoint = new AimingPoint();
    private static AimingPoint[] subAimPoints = new AimingPoint[32]; // 支持最多32颗子弹
    private static int currentBulletIndex = 0;
    
    public static void resetBulletIndex() {
        currentBulletIndex = 0;
    }
    
    /** The deterministic centre of the enhanced client ray. Zero spread has no RNG or aim-state side effects. */
    public static Vec3d enhancedAimDirection(float pitch, float yaw, double spreadX, double spreadY) {
        return enhancedAimDirection(pitch, yaw, spreadX, spreadY,
                RenderParameters.playerRecoilYaw, RenderParameters.playerRecoilPitch);
    }

    public static Vec3d enhancedAimDirection(float pitch, float yaw, double spreadX, double spreadY,
            float recoilYaw, float recoilPitch) {
        double x = spreadX + recoilYaw * 0.5f;
        double y = spreadY + recoilPitch * 0.5f;
        return new Vec3d(x, y, 100).normalize()
                .rotatePitch((float) (-pitch * Math.PI / 180))
                .rotateYaw((float) (-yaw * Math.PI / 180));
    }

    public static Vec3d getGunAccuracy(float pitch, float yaw, final float accuracy, final Random rand, EntityLivingBase entity) {
        if(Minecraft.getMinecraft() != null && Minecraft.getMinecraft().world != null && Minecraft.getMinecraft().world.isRemote && entity instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) entity;
                    
            ItemStack heldItem = player.getHeldItemMainhand();
            if(!heldItem.isEmpty() && heldItem.getItem() instanceof ItemGun) {
                ItemGun itemGun = (ItemGun)heldItem.getItem();
                if(itemGun.type != null && itemGun.type.useEnhancedAiming) {
                    
                    ItemBullet bulletItem = ItemGun.getUsedBullet(heldItem, itemGun.type);
                    boolean isSlug = bulletItem != null && bulletItem.type != null && bulletItem.type.isSlug;
                    
                    AimingPoint aimPoint;
                    if(itemGun.type.numBullets > 1 && !isSlug) {
                        if(subAimPoints[currentBulletIndex] == null) {
                            subAimPoints[currentBulletIndex] = new AimingPoint();
                        }
                        aimPoint = subAimPoints[currentBulletIndex];
                        currentBulletIndex = (currentBulletIndex + 1) % itemGun.type.numBullets;
                    } else {
                        aimPoint = mainAimPoint;
                    }
                    
                    long seed = (long)(pitch * 10000) + (long)(yaw * 10000) + (long)(accuracy * 10000);
                    
                    if(itemGun.type.numBullets > 1) {
                        long time = System.nanoTime();
                        seed = seed * 31 + currentBulletIndex * 17 + (time & 0xFFFF);
                        seed = seed * 31 + (time >>> 16) & 0xFFFF;
                        seed = seed * 31 + (long)(Math.sin(currentBulletIndex * Math.PI / itemGun.type.numBullets) * 10000);
                    }
                    rand.setSeed(seed);
                    
                    long currentTime = System.currentTimeMillis();
                            
                    if(Math.abs(aimPoint.lastAccuracy - accuracy) > 0.0001f || currentTime - aimPoint.accuracyChangeTime > 200) {
                        aimPoint.accuracyChangeTime = currentTime;
                        aimPoint.lastAccuracy = accuracy;
                                
                        aimPoint.startX = aimPoint.currentX;
                        aimPoint.startY = aimPoint.currentY;
                                
                        double angleRange = itemGun.type.numBullets > 1 ? Math.PI * 2.0 : Math.PI * 1.5;
                        double angle = Math.atan2(aimPoint.currentY, aimPoint.currentX) + (rand.nextDouble() - 0.5) * angleRange;
                        double currentRadius = Math.sqrt(aimPoint.currentX * aimPoint.currentX + aimPoint.currentY * aimPoint.currentY);
                                
                        double radiusChange = itemGun.type.numBullets > 1 ? 1.2 : 0.8;
                        double newRadius = Math.min(accuracy, currentRadius + (rand.nextDouble() - 0.3) * accuracy * radiusChange);
                                
                        aimPoint.targetX = Math.cos(angle) * newRadius;
                        aimPoint.targetY = Math.sin(angle) * newRadius;
                    }
                            
                    float moveProgress = (currentTime - aimPoint.accuracyChangeTime) / 150.0f;
                    moveProgress = Math.min(1.0f, moveProgress);
                            
                    moveProgress = moveProgress < 0.5f ? 
                        2.0f * moveProgress * moveProgress : 
                        -1.0f + (4.0f - 2.0f * moveProgress) * moveProgress;
                            
                    aimPoint.currentX = aimPoint.startX + (aimPoint.targetX - aimPoint.startX) * moveProgress;
                    aimPoint.currentY = aimPoint.startY + (aimPoint.targetY - aimPoint.startY) * moveProgress;
                            
                    return enhancedAimDirection(pitch, yaw, aimPoint.currentX, aimPoint.currentY);
                }
            }
        }
        return getDefaultAccuracy(pitch, yaw, accuracy, rand);
    }


    private static Vec3d getDefaultAccuracy(float pitch, float yaw, final float accuracy, final Random rand) {
        final float randAccPitch = rand.nextFloat() * accuracy;
        final float randAccYaw = rand.nextFloat() * accuracy;
        Vec3d vec3d = new Vec3d(rand.nextBoolean() ? randAccYaw : (-randAccYaw), 
                               rand.nextBoolean() ? randAccPitch : (-randAccPitch), 
                               100).normalize();
        return vec3d.rotatePitch((float)(-pitch * Math.PI / 180))
                   .rotateYaw((float)(-yaw * Math.PI / 180));
    }

    public static float calculateAccuracy(final ItemGun item, final EntityLivingBase player) {
        
        final GunType gun = item.type;
        //新增枪管散射影响
        float accuracyBarrelFactor = 1.0f;
        if (GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND), AttachmentPresetEnum.Barrel) != null) {
            ItemAttachment barrelAttachment = (ItemAttachment) GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND), AttachmentPresetEnum.Barrel).getItem();
            accuracyBarrelFactor = barrelAttachment.type.barrel.accuracyFactor;
        };
        //新增激光散射影响
        float accuracyLaserFactor = 1.0f;
        if (GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND), AttachmentPresetEnum.Laser) != null) {
            ItemAttachment laserAttachment = (ItemAttachment) GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND), AttachmentPresetEnum.Laser).getItem();
            accuracyLaserFactor = laserAttachment.type.laser.accuracyFactor;
        };
        float acc = gun.bulletSpread * accuracyBarrelFactor * accuracyLaserFactor;
            
        if (player.posX != player.lastTickPosX || player.posZ != player.lastTickPosZ) {
            acc += gun.accuracyMoveOffset;
        }
        if (!player.onGround) {
            acc += gun.accuracyHoverOffset;
        }
        if (player.isSprinting()) {
            acc += gun.accuracySprintOffset;
        }
        //潜行处理在下面
//        if (player.isSneaking()) {
//            acc *= gun.accuracySneakFactor;
//        }
        
        //Client side
        if(player.world.isRemote) {
        	if(ClientRenderHooks.isAiming || ClientRenderHooks.isAimingScope) {
                boolean f1=true;
                if(player.world.isRemote) {
                    if(player==Minecraft.getMinecraft().player) {
                        if(Minecraft.getMinecraft().gameSettings.thirdPersonView == 1) {
                            acc *= gun.accuracyThirdAimFactor;
                            f1=false;
                        }
                    }
                }
                if(f1) {
                    acc *= gun.accuracyAimFactor;
                }
            }
        	if (ModularWarfare.isLoadedModularMovements) {
                if (ClientListener.clientPlayerState.isCrawling) {
                    acc *= gun.accuracyCrawlFactor;
                } else if (player.isSneaking() || ClientListener.clientPlayerState.isSitting) {
                    acc *= gun.accuracySneakFactor;
                }
            } else {
                if (player.isSneaking()) {
                    acc *= gun.accuracySneakFactor;
                }
            }
        }else {//Server side
        	Boolean bb=ServerTickHandler.playerAimInstant.get(player.getUniqueID());
            if(bb!=null&&bb) {
                acc *= gun.accuracyAimFactor;
            }
            if (ModularWarfare.isLoadedModularMovements) {
                if (ServerListener.isCrawling(player.getEntityId())) {
                    acc *= gun.accuracyCrawlFactor;
                } else if (player.isSneaking() || ServerListener.isSitting(player.getEntityId())) {
                    acc *= gun.accuracySneakFactor;
                }
            } else {
                if (player.isSneaking()) {
                    acc *= gun.accuracySneakFactor;
                }
            }
        }

        acc*=PlayerStateManager.clientPlayerState.accuracyFactor;
        
        if (acc < 0) {
            acc = 0;
        }
        /** Bullet Accuracy **/
        if (player.getHeldItemMainhand() != null) {
            if (player.getHeldItemMainhand().getItem() instanceof ItemGun) {
                ItemBullet bullet = ItemGun.getUsedBullet(player.getHeldItemMainhand(), ((ItemGun) player.getHeldItemMainhand().getItem()).type);
                if (bullet != null) {
                    if (bullet.type != null) {
                        acc *= bullet.type.bulletAccuracyFactor;
                    }
                }
            }
        }
        return acc;
    }

//    public static float calculateAccuracyClient(final ItemGun item, final EntityPlayer player) {
//        final GunType gun = item.type;
//        //新增枪管散射影响
//        float accuracyBarrelFactor = 1.0f;
//        if (GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND), AttachmentPresetEnum.Barrel) != null) {
//            ItemAttachment barrelAttachment = (ItemAttachment) GunType.getAttachment(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND), AttachmentPresetEnum.Barrel).getItem();
//            accuracyBarrelFactor = barrelAttachment.type.barrel.accuracyFactor;
//        };
//        float acc = gun.bulletSpread * accuracyBarrelFactor;
//        final GameSettings settings = Minecraft.getMinecraft().gameSettings;
//        if (settings.keyBindForward.isKeyDown() || settings.keyBindLeft.isKeyDown() || settings.keyBindBack.isKeyDown() || settings.keyBindRight.isKeyDown()) {
//            acc += 0.75f;
//        }
//        if (!player.onGround) {
//            acc += 1.5f;
//        }
//        if (player.isSprinting()) {
//            acc += 0.25f;
//        }
//        if (player.isSneaking()) {
//            acc *= gun.accuracySneakFactor;
//        }
//        
//      //Client side
//        if(player.world.isRemote) {
//        	if(ClientRenderHooks.isAiming || ClientRenderHooks.isAimingScope) {
//                acc *= gun.accuracyAimFactor;
//            }else {
//                
//            }
//        	if (ModularWarfare.isLoadedModularMovements) {
//                if (ClientListener.clientPlayerState.isCrawling) {
//                    acc *= gun.accuracyCrawlFactor;
//                } else if (player.isSneaking() || ClientListener.clientPlayerState.isSitting) {
//                    acc *= gun.accuracySneakFactor;
//                }
//            } else {
//                if (player.isSneaking()) {
//                    acc *= gun.accuracySneakFactor;
//                }
//            }
//        }else {//Server side
//        	Boolean bb=ServerTickHandler.playerAimInstant.get(player);
//            if(bb!=null&&bb) {
//                acc *= gun.accuracyAimFactor;
//            }else {
//            }
//            if (ModularWarfare.isLoadedModularMovements) {
//                if (ServerListener.isCrawling(player.getEntityId())) {
//                    acc *= gun.accuracyCrawlFactor;
//                } else if (player.isSneaking() || ServerListener.isSitting(player.getEntityId())) {
//                    acc *= gun.accuracySneakFactor;
//                }
//            } else {
//                if (player.isSneaking()) {
//                    acc *= gun.accuracySneakFactor;
//                }
//            }
//        }
//
//        
//        
//        if (acc < 0) {
//            acc = 0;
//        }
//        
//        /** Bullet Accuracy **/
//        if (player.getHeldItemMainhand() != null) {
//            if (player.getHeldItemMainhand().getItem() instanceof ItemGun) {
//                ItemBullet bullet = ItemGun.getUsedBullet(player.getHeldItemMainhand(), ((ItemGun) player.getHeldItemMainhand().getItem()).type);
//                if (bullet != null) {
//                    if (bullet.type != null) {
//                        acc *= bullet.type.bulletAccuracyFactor;
//                    }
//                }
//            }
//        }
//        return acc;
//    }

    @Nullable
    @SideOnly(Side.CLIENT)
    public static RayTraceResult rayTrace(Entity entity, double blockReachDistance, float partialTicks)
    {
        Vec3d vec3d = entity.getPositionEyes(partialTicks);
        Vec3d vec3d1 = entity.getLook(partialTicks);
        Vec3d vec3d2 = vec3d.add(vec3d1.x * blockReachDistance, vec3d1.y * blockReachDistance, vec3d1.z * blockReachDistance);

        if(ModularWarfare.isLoadedModularMovements) {
            if (entity instanceof EntityPlayer) {
                vec3d = ModularMovementsHooks.onGetPositionEyes((EntityPlayer) entity, partialTicks);
            }
        }

        return entity.world.rayTraceBlocks(vec3d, vec3d2, false, true, false);
    }

    @Nullable
    @SideOnly(Side.CLIENT)
    public static RayTraceResult rayTraceColliding(Entity entity, double blockReachDistance, float partialTicks) {
        Vec3d start = entity.getPositionEyes(partialTicks);
        if (ClientProxy.shoulderSurfingLoaded) {
            try {
                if (ShoulderInstance.getInstance().doShoulderSurfing()) {
                    ShoulderHelper.ShoulderLook look = ShoulderHelper.shoulderSurfingLook(
                        entity, partialTicks, blockReachDistance * blockReachDistance);
                    start = start.add(look.headOffset());
                    return traceBlocksToRange(entity.world, start, look.traceEndPos());
                }
            } catch (Throwable ignored) {
            }
        }
        Vec3d look = entity.getLook(partialTicks);
        Vec3d end = start.add(look.x * blockReachDistance, look.y * blockReachDistance, look.z * blockReachDistance);
        return traceBlocksToRange(entity.world, start, end);
    }

    /** Segment long aim rays to avoid vanilla's 200 voxel-step traversal cap. */
    public static RayTraceResult traceBlocksToRange(World world, Vec3d start, Vec3d end) {
        double length = start.distanceTo(end);
        if (!Double.isFinite(length) || length > 4096) return null;
        int segments = Math.max(1, (int) Math.ceil(length / 64.0));
        Vec3d step = end.subtract(start).scale(1.0 / segments);
        Vec3d previous = start;
        for (int i = 1; i <= segments; i++) {
            Vec3d next = i == segments ? end : start.add(step.scale(i));
            RayTraceResult hit = world.rayTraceBlocks(previous, next, false, true, false);
            if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK) return hit;
            previous = next;
        }
        return null;
    }

    @Nullable
    @SideOnly(Side.CLIENT)
    public static RayTraceResult shoulderCrosshairPick(Entity viewer, float partialTicks, double range) {
        if (viewer == null || viewer.world == null) {
            return null;
        }
        RayTraceResult blockHit = rayTraceColliding(viewer, range, partialTicks);
        Vec3d from = shoulderAimOrigin(viewer, partialTicks, range);
        Vec3d end = shoulderAimEnd(viewer, partialTicks, range);
        Vec3d look = end.subtract(from).normalize();
        double maxDist = from.distanceTo(end);
        if (blockHit != null && blockHit.hitVec != null) {
            maxDist = blockHit.hitVec.distanceTo(from);
        }
        end = from.add(look.x * maxDist, look.y * maxDist, look.z * maxDist);

        RayTraceResult best = null;
        double bestDist = maxDist;

        RayTraceResult obbHit = nearestObbHit(viewer, from, end);
        if (obbHit != null && obbHit.hitVec != null) {
            double d = from.distanceTo(obbHit.hitVec);
            if (d < bestDist) {
                best = obbHit;
                bestDist = d;
            }
        }

        AxisAlignedBB search = new AxisAlignedBB(from.x, from.y, from.z, end.x, end.y, end.z).grow(2.0D);
        List<Entity> list = viewer.world.getEntitiesInAABBexcluding(viewer, search, EntitySelectors.NOT_SPECTATING);
        for (Entity ent : list) {
            if (ent == null || !ent.canBeCollidedWith()) {
                continue;
            }
            if (EntityOBBManager.hasEntityOBB(ent.getUniqueID())) {
                continue;
            }
            if (ent instanceof EntityPlayer && OBBPlayerManager.getPlayerOBBObject(ent.getName()) != null) {
                continue;
            }
            if (ent.getLowestRidingEntity() == viewer.getLowestRidingEntity() && !ent.canRiderInteract()) {
                continue;
            }
            AxisAlignedBB aabb = ent.getEntityBoundingBox().grow(ent.getCollisionBorderSize());
            RayTraceResult intercept = aabb.calculateIntercept(from, end);
            if (aabb.contains(from)) {
                if (bestDist >= 0.0D) {
                    best = new RayTraceResult(ent, intercept == null ? from : intercept.hitVec);
                    bestDist = 0.0D;
                }
            } else if (intercept != null) {
                double d = from.distanceTo(intercept.hitVec);
                if (d < bestDist) {
                    best = new RayTraceResult(ent, intercept.hitVec);
                    bestDist = d;
                }
            }
        }

        if (best != null && (bestDist < maxDist || blockHit == null)) {
            return best;
        }
        return blockHit;
    }

    @SideOnly(Side.CLIENT)
    public static Vec3d shoulderAimOrigin(Entity viewer, float partialTicks, double range) {
        if (viewer == null) return Vec3d.ZERO;
        if (ClientProxy.shoulderSurfingLoaded) {
            try {
                if (ShoulderInstance.getInstance().doShoulderSurfing()) {
                    return ShoulderHelper.shoulderSurfingLook(viewer, partialTicks, range * range).cameraPos();
                }
            } catch (Throwable ignored) {
            }
        }
        return viewer.getPositionEyes(partialTicks);
    }

    @SideOnly(Side.CLIENT)
    public static Vec3d shoulderAimEnd(Entity viewer, float partialTicks, double range) {
        if (viewer == null) return Vec3d.ZERO;
        if (ClientProxy.shoulderSurfingLoaded) {
            try {
                if (ShoulderInstance.getInstance().doShoulderSurfing()) {
                    // ShoulderHelper takes squared reach, just like rayTraceColliding above.
                    return ShoulderHelper.shoulderSurfingLook(viewer, partialTicks, range * range).traceEndPos();
                }
            } catch (Throwable ignored) {
            }
        }
        Vec3d origin = viewer.getPositionEyes(partialTicks);
        Vec3d look = viewer.getLook(partialTicks);
        return origin.add(look.x * range, look.y * range, look.z * range);
    }

    @Nullable
    @SideOnly(Side.CLIENT)
    private static RayTraceResult nearestObbHit(Entity viewer, Vec3d origin, Vec3d endVec) {
        Vector3f rayVec = new Vector3f(
            (float) (endVec.x - origin.x),
            (float) (endVec.y - origin.y),
            (float) (endVec.z - origin.z));
        float rayLength = rayVec.length();
        if (rayLength < 1.0E-6F) {
            return null;
        }
        rayVec.scale(1.0F / rayLength);

        OBBModelBox ray = new OBBModelBox();
        ray.center = new Vector3f(
            (float) ((origin.x + endVec.x) * 0.5F),
            (float) ((origin.y + endVec.y) * 0.5F),
            (float) ((origin.z + endVec.z) * 0.5F));
        ray.axis.x = new Vector3f(0, 0, 0);
        ray.axis.y = new Vector3f(0, 0, 0);
        ray.axis.z = new Vector3f(
            rayVec.x * rayLength * 0.5F,
            rayVec.y * rayLength * 0.5F,
            rayVec.z * rayLength * 0.5F);
        Vector3f up = new Vector3f(0, 1, 0);
        Vector3f right = Vector3f.cross(rayVec, up, null);
        if (right.lengthSquared() < 1.0E-6F) {
            right = new Vector3f(1, 0, 0);
        }
        right.normalise();
        Vector3f upCross = Vector3f.cross(right, rayVec, null);
        upCross.normalise();
        ray.axisNormal.x = right;
        ray.axisNormal.y = upCross;
        ray.axisNormal.z = new Vector3f(rayVec);

        RayTraceResult best = null;
        double bestT = Double.MAX_VALUE;
        Vector3f startVector = new Vector3f(origin);

        for (Entity ent : viewer.world.loadedEntityList) {
            if (ent == null || ent == viewer || ent.isDead) {
                continue;
            }
            if (ent instanceof EntityPlayer && ((EntityPlayer) ent).isSpectator()) {
                continue;
            }
            if (ent.getLowestRidingEntity() == viewer.getLowestRidingEntity() && !ent.canRiderInteract()) {
                continue;
            }
            OBBModelObject obbObject = EntityOBBManager.getEntityOBB(ent.getUniqueID());
            if (obbObject == null && ent instanceof EntityPlayer) {
                obbObject = OBBPlayerManager.getPlayerOBBObject(ent.getName());
            }
            if (obbObject == null || obbObject.boxes == null || obbObject.boxes.isEmpty()) {
                continue;
            }
            List<OBBModelBox> boxes = obbObject.calculateIntercept(ray);
            if (boxes.isEmpty()) {
                continue;
            }
            for (OBBModelBox box : boxes) {
                RayCastResult temp = OBBModelBox.testCollisionOBBAndRay(box, startVector, rayVec);
                if (temp.t < bestT && temp.t <= rayLength) {
                    bestT = temp.t;
                    Vec3d hitPoint = new Vec3d(
                        origin.x + rayVec.x * bestT,
                        origin.y + rayVec.y * bestT,
                        origin.z + rayVec.z * bestT);
                    best = new RayTraceResult(ent, hitPoint);
                }
            }
        }
        return best;
    }

    /**
     * Attacks the given entity with the given damage source and amount, but
     * preserving the entity's original velocity instead of applying knockback
     */
    public static boolean attackEntityWithoutKnockback(Entity entity, DamageSource source, float amount) {
        return attackEntityWithoutKnockback(entity, source, amount, true);
    }

    public static boolean attackEntityWithoutKnockback(Entity entity, DamageSource source, float amount,
            boolean restoreMotion) {
        double vx = entity.motionX;
        double vy = entity.motionY;
        double vz = entity.motionZ;
        boolean succeeded = entity.attackEntityFrom(source, amount);
        if (restoreMotion) {
            entity.motionX = vx;
            entity.motionY = vy;
            entity.motionZ = vz;
        }
        return succeeded;
    }

    /**
     * Helper method which does a rayTrace for entities from an entity's eye level in the direction they are looking
     * with a specified range, using the tracePath method. Tidies up the code a bit. Border size defaults to 1.
     *
     * @param world
     * @param range
     * @return
     */
    @Nullable
    public static List<BulletHit> standardEntityRayTrace(Side side, World world, float rotationPitch, float rotationYaw, EntityLivingBase player, double range, ItemGun item) {
        // 基础检查
        if (world == null || player == null || item == null || item.type == null) {
            return null;
        }

        // 检查玩家手持物品
        ItemStack heldItem = player.getHeldItemMainhand();
        if (heldItem.isEmpty() || !(heldItem.getItem() instanceof ItemGun)) {
            return null;
        }

        HashSet<Entity> hashset = new HashSet<Entity>(1);
        hashset.add(player);

        try {
            float accuracy = calculateAccuracy(item, player);
            float penetrate = item.type.gunPenetrateSize;
            float maxPenetrateBlockResistance = item.type.gunMaxPenetrateBlockResistance;
            float penetrateBlocksResistance = item.type.gunPenetrateBlocksResistance;

            ItemBullet usedBullet = ItemAmmo.getUsedBullet(player.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND));
            if (usedBullet != null) {
                penetrate *= usedBullet.type.bulletPenetrateFactor;
                maxPenetrateBlockResistance *= usedBullet.type.bulletBlockPenetrateFactor;
                penetrateBlocksResistance *= usedBullet.type.bulletBlockPenetrateFactor;
            }
            
            Vec3d dir;
            if (side.isServer()) {
                dir = EntityShootingAPI.getServerDefaultAccuracy(rotationPitch, rotationYaw, accuracy, world.rand);
            } else {
                dir = getGunAccuracy(rotationPitch, rotationYaw, accuracy, world.rand, player);
            }

            int ping = 0;
            if (player instanceof EntityPlayerMP) {
                final EntityPlayerMP entityPlayerMP = (EntityPlayerMP) player;
                ping = entityPlayerMP.ping;
            }

            Vec3d origin = player.getPositionEyes(1.0f);
            if(ModularWarfare.isLoadedModularMovements) {
                if (player instanceof EntityPlayer) {
                    origin = ModularMovementsHooks.onGetPositionEyes((EntityPlayer) player, 1.0f);
                }
            }

            if (side.isServer()) {
                return performSimpleAABBRayTrace(world, origin, dir, range, penetrate, maxPenetrateBlockResistance, penetrateBlocksResistance, hashset);
            } else {
                return ModularWarfare.INSTANCE.RAY_CASTING.computeDetection(world, origin, dir, range, 0.001f, penetrate,
                        maxPenetrateBlockResistance, penetrateBlocksResistance, hashset, false, ping);
            }
        } catch (Exception e) {
            // 如果发生任何错误，返回null
            return null;
        }
    }

    /**
     * 为实体设计的射线追踪方法
     * 移除了玩家特定的逻辑，如战术动作、ping值等
     * 
     * @param side 服务端或客户端
     * @param world 世界
     * @param rotationPitch 俯仰角度
     * @param rotationYaw 偏航角度
     * @param entity 实体
     * @param range 射程
     * @param item 武器
     * @param isPunched 是否被击中
     * @param weaponStack 武器堆栈（可为null，如果不使用手中武器）
     * @return 射线追踪结果
     */
    @Nullable
    public static List<BulletHit> standardEntityRayTraceForEntity(Side side, World world, float rotationPitch, float rotationYaw, EntityLivingBase entity, double range, ItemGun item, boolean isPunched, ItemStack weaponStack) {
        return standardEntityRayTraceForEntity(side, world, rotationPitch, rotationYaw, entity, range, item, isPunched, weaponStack, null);
    }

    public static List<BulletHit> standardEntityRayTraceForEntity(Side side, World world, float rotationPitch, float rotationYaw,
            EntityLivingBase entity, double range, ItemGun item, boolean isPunched, ItemStack weaponStack, Vec3d shotOrigin) {
        return standardEntityRayTraceForEntity(side, world, rotationPitch, rotationYaw, entity, range, item, isPunched, weaponStack, shotOrigin, null);
    }

    public static List<BulletHit> standardEntityRayTraceForEntity(Side side, World world, float rotationPitch, float rotationYaw,
            EntityLivingBase entity, double range, ItemGun item, boolean isPunched, ItemStack weaponStack,
            Vec3d shotOrigin, Float spreadOverride) {
        if (world == null || entity == null || item == null || item.type == null) {
            return null;
        }

        if (weaponStack != null && (weaponStack.isEmpty() || !(weaponStack.getItem() instanceof ItemGun))) {
            return null;
        }

        HashSet<Entity> hashset = new HashSet<Entity>(1);
        hashset.add(entity);

        try {
            float accuracy = spreadOverride == null ? EntityShootingAPI.calculateServerAccuracy(item, entity) : spreadOverride;
            if (!Float.isFinite(accuracy) || accuracy < 0) return null;
            float penetrate = item.type.gunPenetrateSize;
            float maxPenetrateBlockResistance = item.type.gunMaxPenetrateBlockResistance;
            float penetrateBlocksResistance = item.type.gunPenetrateBlocksResistance;

            ItemBullet usedBullet = null;
            if (weaponStack != null) {
                usedBullet = ItemGun.getUsedBullet(weaponStack, item.type);
            }
            
            if (usedBullet != null) {
                penetrate *= usedBullet.type.bulletPenetrateFactor;
                maxPenetrateBlockResistance *= usedBullet.type.bulletBlockPenetrateFactor;
                penetrateBlocksResistance *= usedBullet.type.bulletBlockPenetrateFactor;
            }
            
            Vec3d dir;
            if (side.isServer()) {
                dir = EntityShootingAPI.getServerDefaultAccuracy(rotationPitch, rotationYaw, accuracy, world.rand);
            } else {
                dir = getGunAccuracy(rotationPitch, rotationYaw, accuracy, world.rand, entity);
            }

            Vec3d origin = shotOrigin != null ? shotOrigin : entity.getPositionEyes(1.0f);

            int ping = 0;


            if (side.isServer()) {
                List<BulletHit> hits = performSimpleAABBRayTrace(world, origin, dir, range, penetrate,
                        maxPenetrateBlockResistance, penetrateBlocksResistance, hashset);
                if (EntityShootingAPI.isDebugShot()) {
                    Vec3d end = origin.add(dir.scale(range));
                    for (BulletHit hit : hits) {
                        if (hit.rayTraceResult != null && hit.rayTraceResult.typeOfHit == RayTraceResult.Type.BLOCK) {
                            end = hit.rayTraceResult.hitVec; break;
                        }
                    }
                    MinecraftForge.EVENT_BUS.post(new EntityShootingAPI.ShotTraceEvent(entity, origin, end, hits));
                }
                return hits;
            } else {
            return ModularWarfare.INSTANCE.RAY_CASTING.computeDetection(world, origin, dir, range, 0.001f, penetrate,
                    maxPenetrateBlockResistance, penetrateBlocksResistance, hashset, false, ping);
            }
        } catch (Exception e) {
            return null;
        }
    }
    
    /**
     * 执行简单的AABB射线检测（服务器端专用）
     */
    private static List<BulletHit> performSimpleAABBRayTrace(World world, Vec3d origin, Vec3d dir, double range, float penetrate, float maxPenetrateBlockResistance, float penetrateBlocksResistance, HashSet<Entity> excluded) {
        List<BulletHit> hits = new ArrayList<>();
        
        final float originPenetrateSize = penetrate;
        final float originBlockPenetrate = penetrateBlocksResistance;
        
        Vec3d endVec = origin.add(dir.scale(range));
        
        RayTraceResult blockResult = traceBlocksToRange(world, origin, endVec);
        if (blockResult != null && blockResult.typeOfHit == RayTraceResult.Type.BLOCK) {
            double distance = blockResult.hitVec.distanceTo(origin);
            hits.add(new BulletHit(blockResult, distance, 0.0f, 0.0f));
            endVec = blockResult.hitVec;
        }
        
        AxisAlignedBB rayBox = new AxisAlignedBB(origin.x, origin.y, origin.z, endVec.x, endVec.y, endVec.z).grow(1.0);
        List<Entity> entities = world.getEntitiesWithinAABBExcludingEntity(null, rayBox);
        
        for (Entity ent : entities) {
            if (excluded.contains(ent) || !ent.canBeCollidedWith() || ent.isDead) {
                continue;
            }
            
            if (ent instanceof EntityPlayer) {
                EntityPlayer player = (EntityPlayer) ent;
                if (player.getHealth() > 0.0F) {
                    double entBorder = ent.getCollisionBorderSize();
                    if (entBorder == 0) {
                        entBorder = ModConfig.INSTANCE.general.collisionBorderSizeFixNonPlayer;
                    }
                    
                    AxisAlignedBB entityBb = ent.getEntityBoundingBox();
                    if (entityBb != null) {
                        entityBb = entityBb.grow(entBorder);
                        
                        try {
                            GetLivingAABBEvent aabbEvent = new GetLivingAABBEvent(player, entityBb);
                            MinecraftForge.EVENT_BUS.post(aabbEvent);
                            entityBb = aabbEvent.box;
                        } catch (Exception e) {
                        }
                        
                        RayTraceResult intercept = entityBb.calculateIntercept(origin, endVec);
                        if (intercept != null) {
                            double currentHitDistance = intercept.hitVec.distanceTo(origin);
                            if (currentHitDistance < range) {
                                RayTraceResult entityResult = new RayTraceResult(player, intercept.hitVec);
                                float remainingPenetrate = originPenetrateSize == 0 ? 1.0f : penetrate / originPenetrateSize;
                                float remainingBlockPenetrate = originBlockPenetrate == 0 ? 1.0f : penetrateBlocksResistance / originBlockPenetrate;
                                hits.add(new BulletHit(entityResult, currentHitDistance, remainingPenetrate, remainingBlockPenetrate));
                            }
                        }
                    }
                }
            }
            else if (ent instanceof EntityLivingBase && !(ent instanceof EntityPlayer)) {
                EntityLivingBase entityLivingBase = (EntityLivingBase) ent;
                if (entityLivingBase.getHealth() > 0.0F) {
                    double entBorder = ent.getCollisionBorderSize();
                    if (entBorder == 0) {
                        entBorder = ModConfig.INSTANCE.general.collisionBorderSizeFixNonPlayer;
                    }
                    
                    AxisAlignedBB entityBb = ent.getEntityBoundingBox();
                    if (entityBb != null) {
                        entityBb = entityBb.grow(entBorder);
                        
                        try {
                            GetLivingAABBEvent aabbEvent = new GetLivingAABBEvent(entityLivingBase, entityBb);
                            MinecraftForge.EVENT_BUS.post(aabbEvent);
                            entityBb = aabbEvent.box;
                        } catch (Exception e) {
                        }
                        
                        RayTraceResult intercept = entityBb.calculateIntercept(origin, endVec);
                        if (intercept != null) {
                            double currentHitDistance = intercept.hitVec.distanceTo(origin);
                            if (currentHitDistance < range) {
                                RayTraceResult entityResult = new RayTraceResult(entityLivingBase, intercept.hitVec);
                                float remainingPenetrate = originPenetrateSize == 0 ? 1.0f : penetrate / originPenetrateSize;
                                float remainingBlockPenetrate = originBlockPenetrate == 0 ? 1.0f : penetrateBlocksResistance / originBlockPenetrate;
                                hits.add(new BulletHit(entityResult, currentHitDistance, remainingPenetrate, remainingBlockPenetrate));
                            }
                        }
                    }
                }
            } 
            else if (ent instanceof EntityGrenade) {
                float entBorder = ent.getCollisionBorderSize();
                AxisAlignedBB entityBb = ent.getEntityBoundingBox();
                if (entityBb != null) {
                    entityBb = entityBb.grow(entBorder, entBorder, entBorder);
                    RayTraceResult intercept = entityBb.calculateIntercept(origin, endVec);
                    if (intercept != null) {
                        double currentHitDistance = intercept.hitVec.distanceTo(origin);
                        if (currentHitDistance < range) {
                            RayTraceResult entityResult = new RayTraceResult(ent, intercept.hitVec);
                            float remainingPenetrate = originPenetrateSize == 0 ? 1.0f : penetrate / originPenetrateSize;
                            float remainingBlockPenetrate = originBlockPenetrate == 0 ? 1.0f : penetrateBlocksResistance / originBlockPenetrate;
                            hits.add(new BulletHit(entityResult, currentHitDistance, remainingPenetrate, remainingBlockPenetrate));
                        }
                    }
                }
            }
        }
        
        hits.sort((a, b) -> Double.compare(a.distance, b.distance));
        
        return hits;
    }
}
