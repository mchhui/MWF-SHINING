package com.modularwarfare.common.effect;

import com.modularwarfare.ModularWarfare;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Stun potion: server disables AI; client sensitivity is handled via {@link ModularWarfare#PROXY}
 * and a client-only event handler so dedicated servers never load {@code Minecraft}.
 */
public class StunPotion extends Potion {

    private static final Map<EntityLiving, Map<Integer, Boolean>> disabledAITasks = new HashMap<>();
    private static final Map<EntityLiving, Map<Integer, Boolean>> disabledTargetTasks = new HashMap<>();

    public StunPotion() {
        super(true, 0xE0E0E0);
        setPotionName("effect.stun");
        setRegistryName(ModularWarfare.MOD_ID, "stun");
        setIconIndex(0, 0);
    }

    @Override
    public boolean isReady(int duration, int amplifier) {
        return true;
    }

    @Override
    public void performEffect(EntityLivingBase entity, int amplifier) {
        if (entity.world.isRemote) {
            ModularWarfare.PROXY.applyStunClientEffect(entity, amplifier);
        } else {
            serverSidePerformEffect(entity, amplifier);
        }
    }

    private void serverSidePerformEffect(EntityLivingBase entity, int amplifier) {
        if (entity instanceof EntityLiving) {
            disableAITasks((EntityLiving) entity);
        }
    }

    @Override
    public void removeAttributesModifiersFromEntity(EntityLivingBase entity,
            net.minecraft.entity.ai.attributes.AbstractAttributeMap attributeMap, int amplifier) {
        super.removeAttributesModifiersFromEntity(entity, attributeMap, amplifier);

        if (entity.world.isRemote) {
            ModularWarfare.PROXY.removeStunClientEffect(entity);
        } else {
            removeServerSideEffect(entity);
        }
    }

    private void removeServerSideEffect(EntityLivingBase entity) {
        if (entity instanceof EntityLiving) {
            restoreAITasks((EntityLiving) entity);
        }
    }

    private void disableAITasks(EntityLiving entity) {
        if (!disabledAITasks.containsKey(entity)) {
            Map<Integer, Boolean> aiTasksMap = new HashMap<>();
            Map<Integer, Boolean> targetTasksMap = new HashMap<>();

            for (int i = 0; i < entity.tasks.taskEntries.size(); i++) {
                net.minecraft.entity.ai.EntityAITasks.EntityAITaskEntry task =
                        (net.minecraft.entity.ai.EntityAITasks.EntityAITaskEntry) entity.tasks.taskEntries.toArray()[i];
                aiTasksMap.put(i, task.using);
                task.using = false;
            }

            for (int i = 0; i < entity.targetTasks.taskEntries.size(); i++) {
                net.minecraft.entity.ai.EntityAITasks.EntityAITaskEntry task =
                        (net.minecraft.entity.ai.EntityAITasks.EntityAITaskEntry) entity.targetTasks.taskEntries.toArray()[i];
                targetTasksMap.put(i, task.using);
                task.using = false;
            }

            disabledAITasks.put(entity, aiTasksMap);
            disabledTargetTasks.put(entity, targetTasksMap);
        }
    }

    private void restoreAITasks(EntityLiving entity) {
        if (disabledAITasks.containsKey(entity)) {
            Map<Integer, Boolean> aiTasksMap = disabledAITasks.get(entity);

            for (int i = 0; i < entity.tasks.taskEntries.size() && i < aiTasksMap.size(); i++) {
                net.minecraft.entity.ai.EntityAITasks.EntityAITaskEntry task =
                        (net.minecraft.entity.ai.EntityAITasks.EntityAITaskEntry) entity.tasks.taskEntries.toArray()[i];
                task.using = aiTasksMap.getOrDefault(i, true);
            }

            disabledAITasks.remove(entity);
        }

        if (disabledTargetTasks.containsKey(entity)) {
            Map<Integer, Boolean> targetTasksMap = disabledTargetTasks.get(entity);

            for (int i = 0; i < entity.targetTasks.taskEntries.size() && i < targetTasksMap.size(); i++) {
                net.minecraft.entity.ai.EntityAITasks.EntityAITaskEntry task =
                        (net.minecraft.entity.ai.EntityAITasks.EntityAITaskEntry) entity.targetTasks.taskEntries.toArray()[i];
                task.using = targetTasksMap.getOrDefault(i, true);
            }

            disabledTargetTasks.remove(entity);
        }
    }

    /**
     * Drop dead-entity AI maps. Client sensitivity cleanup lives in the client handler.
     */
    public static void cleanupDeadEntities() {
        Iterator<EntityLiving> aiIterator = disabledAITasks.keySet().iterator();
        while (aiIterator.hasNext()) {
            EntityLiving entity = aiIterator.next();
            if (entity == null || entity.isDead) {
                aiIterator.remove();
            }
        }

        Iterator<EntityLiving> targetIterator = disabledTargetTasks.keySet().iterator();
        while (targetIterator.hasNext()) {
            EntityLiving entity = targetIterator.next();
            if (entity == null || entity.isDead) {
                targetIterator.remove();
            }
        }
    }
}
