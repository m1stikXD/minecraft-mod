package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Визуальный эффект: убитое существо хватает хук, подтягивается к игроку и взрывается. Только на твоём экране. */
public final class PudgeHook {
    private static final int THROW = 4, PULL = 10;

    private static final class Hook {
        final LivingEntity target;
        final Vec3 start;
        int age;

        Hook(LivingEntity target) {
            this.target = target;
            this.start = target.position();
        }
    }

    private static final List<Hook> HOOKS = new ArrayList<>();
    private static LivingEntity lastTarget;
    private static long lastHit;

    public static void onAttack(Entity target) {
        if (target instanceof LivingEntity living) {
            lastTarget = living;
            lastHit = System.currentTimeMillis();
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null
                || !(Feature.PUDGE_HOOK.enabled || KillEffects.anyEnabled())) {
            HOOKS.clear();
            lastTarget = null;
            return;
        }
        // Запасной способ: цель берём из прицела в момент, когда зажата кнопка атаки.
        if (mc.options.keyAttack.isDown() && mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit) {
            onAttack(hit.getEntity());
        }
        if (lastTarget != null) {
            if (System.currentTimeMillis() - lastHit > 5000 || lastTarget.isRemoved()) {
                lastTarget = null;
            } else if (lastTarget.isDeadOrDying()) {
                if (Feature.PUDGE_HOOK.enabled) HOOKS.add(new Hook(lastTarget));
                KillEffects.onKill(mc, lastTarget);
                lastTarget = null;
            }
        }

        Iterator<Hook> it = HOOKS.iterator();
        while (it.hasNext()) {
            Hook h = it.next();
            if (h.target.isRemoved()) {
                it.remove();
                continue;
            }
            h.age++;
            Vec3 hand = mc.player.getEyePosition().add(0, -0.35, 0).add(mc.player.getLookAngle().scale(0.5));
            Vec3 mid = new Vec3(0, h.target.getBbHeight() / 2, 0);
            Vec3 head;
            if (h.age <= THROW) {
                head = hand.lerp(h.start.add(mid), h.age / (double) THROW);
            } else {
                double t = Math.min(1, (h.age - THROW) / (double) PULL);
                Vec3 dest = mc.player.position().add(mc.player.getLookAngle().multiply(1.6, 0, 1.6));
                Vec3 pos = h.start.lerp(dest, t);
                h.target.setPos(pos.x, pos.y, pos.z);
                head = pos.add(mid);
            }
            for (int i = 0; i <= 10; i++) {
                Vec3 p = hand.lerp(head, i / 10.0);
                mc.level.addAlwaysVisibleParticle(ParticleTypes.CRIT, p.x, p.y, p.z, 0, 0, 0);
            }
            mc.level.addAlwaysVisibleParticle(ParticleTypes.ENCHANTED_HIT, head.x, head.y, head.z, 0, 0, 0);

            if (h.age >= THROW + PULL) {
                Vec3 e = h.target.position().add(mid);
                mc.level.addAlwaysVisibleParticle(ParticleTypes.EXPLOSION_EMITTER, e.x, e.y, e.z, 0, 0, 0);
                mc.level.playLocalSound(e.x, e.y, e.z, SoundEvents.GENERIC_EXPLODE.value(),
                        SoundSource.PLAYERS, 1.0f, 1.0f, false);
                h.target.discard();
                it.remove();
            }
        }
    }
}
