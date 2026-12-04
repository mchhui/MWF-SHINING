package com.modularwarfare.client.handler;

import com.modularwarfare.common.effect.ModPotions;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.HashMap;
import java.util.Map;

/**
 * Client-only stun sensitivity handling. Kept out of common {@code StunPotion}
 * so dedicated servers never load {@link Minecraft}.
 */
@SideOnly(Side.CLIENT)
public class StunPotionClientHandler {

    private static final Map<EntityPlayer, Integer> playerStunLevels = new HashMap<>();

    public void applyEffect(EntityLivingBase entity, int amplifier) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!(entity instanceof EntityPlayer) || entity != mc.player) {
            return;
        }

        EntityPlayer player = (EntityPlayer) entity;
        playerStunLevels.put(player, amplifier);

        float reductionFactor = Math.min(0.9f, 0.5f + (amplifier * 0.2f));
        float multiplier = 1.0f - reductionFactor;
        SensitivityHandler.getInstance().setSensitivityMultiplier(SensitivityHandler.STUN_EFFECT, multiplier);
    }

    public void removeEffect(EntityLivingBase entity) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!(entity instanceof EntityPlayer) || entity != mc.player) {
            return;
        }

        EntityPlayer player = (EntityPlayer) entity;
        SensitivityHandler.getInstance().removeSensitivityMultiplier(SensitivityHandler.STUN_EFFECT);
        playerStunLevels.remove(player);
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || event.player != mc.player) {
            return;
        }

        SensitivityHandler.getInstance().removeSensitivityMultiplier(SensitivityHandler.STUN_EFFECT);
        playerStunLevels.clear();
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        EntityPlayer player = Minecraft.getMinecraft().player;
        if (player == null) {
            return;
        }

        boolean hasStunEffect = ModPotions.STUN_POTION != null
                && player.getActivePotionEffect(ModPotions.STUN_POTION) != null;

        if (!hasStunEffect && playerStunLevels.containsKey(player)) {
            SensitivityHandler.getInstance().removeSensitivityMultiplier(SensitivityHandler.STUN_EFFECT);
            playerStunLevels.remove(player);
        }
    }
}
