package com.novavisuals.mixin;

import com.novavisuals.Emotes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Анимации эмоций (танцы, жесты) — только на модели самого игрока и только на его экране. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V",
            at = @At("RETURN"), require = 0)
    private void nova$emote(AvatarRenderState st, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        float[] cp = Emotes.customPose(st.ageInTicks);
        if (cp != null) {
            if (mc.player == null || st.id != mc.player.getId()) return;
            float cw = Emotes.customWeight();
            boolean mv = !Emotes.previewing() && mc.player.getDeltaMovement().horizontalDistanceSqr() > 0.0004;
            PlayerModel pm = (PlayerModel) (Object) this;
            ModelPart[] parts = {pm.head, pm.body, pm.rightArm, pm.leftArm, pm.rightLeg, pm.leftLeg};
            for (int i = 0; i < 6; i++) {
                if (mv && i >= 4) continue;
                blend(parts[i], cp[i * 3], cp[i * 3 + 1], cp[i * 3 + 2], cw, false);
            }
            sync(pm.head, pm.hat, "hat");
            sync(pm.body, pm.jacket, "jacket");
            sync(pm.rightArm, pm.rightSleeve, "right_sleeve");
            sync(pm.leftArm, pm.leftSleeve, "left_sleeve");
            sync(pm.rightLeg, pm.rightPants, "right_pants");
            sync(pm.leftLeg, pm.leftPants, "left_pants");
            return;
        }
        var e = Emotes.active();
        float w = Emotes.weight();
        if (e == null || w <= 0 || mc.player == null || st.id != mc.player.getId()) return;
        PlayerModel m = (PlayerModel) (Object) this;
        float t = Emotes.time(st.ageInTicks);
        boolean moving = mc.player.getDeltaMovement().horizontalDistanceSqr() > 0.0004;

        float hx = 0, hy = 0, bx = 0, bz = 0;
        float[] ra = null, la = null, rl = null, ll = null; // x, y, z
        switch (e.pose) {
            case 1 -> { // танец
                float s = t * 0.55f;
                float sw = (float) Math.sin(s);
                ra = new float[]{-2.4f + 0.7f * sw, 0, 0.35f + 0.25f * sw};
                la = new float[]{-2.4f - 0.7f * sw, 0, -0.35f + 0.25f * sw};
                hy = 0.35f * sw;
                hx = 0.12f * (float) Math.sin(s * 2);
                bz = 0.12f * sw;
                if (!moving) {
                    rl = new float[]{Math.max(0, sw) * -0.7f, 0, 0.06f};
                    ll = new float[]{Math.max(0, -sw) * -0.7f, 0, -0.06f};
                }
            }
            case 2 -> { // помахать
                float sw = (float) Math.sin(t * 0.55f);
                ra = new float[]{-3.0f, 0, 0.25f + 0.45f * sw};
                hy = -0.2f;
            }
            case 3 -> { // ура
                float sw = (float) Math.sin(t * 0.7f);
                ra = new float[]{-3.0f, 0, 0.35f + 0.2f * sw};
                la = new float[]{-3.0f, 0, -0.35f - 0.2f * sw};
                hx = -0.3f;
                if (!moving) {
                    float j = Math.max(0, sw) * -0.5f;
                    rl = new float[]{j, 0, 0.05f};
                    ll = new float[]{j, 0, -0.05f};
                }
            }
            case 4 -> { // аплодисменты
                float c = 0.5f + 0.5f * (float) Math.cos(t * 1.0f);
                ra = new float[]{-1.35f, -0.65f * c, 0};
                la = new float[]{-1.35f, 0.65f * c, 0};
                hx = 0.1f;
            }
            case 5 -> { // поклон
                float b = (float) Math.sin(Math.min(1f, t / 50f) * Math.PI);
                bx = 0.9f * b;
                hx = 0.5f * b;
                ra = new float[]{0.9f * b, 0, 0.05f};
                la = new float[]{0.9f * b, 0, -0.05f};
            }
            case 6 -> { // диско
                boolean side = Math.sin(t * 0.4f) > 0;
                float pump = (float) Math.sin(t * 1.6f) * 0.12f;
                if (side) {
                    ra = new float[]{-2.7f + pump, 0, 0.5f};
                    la = new float[]{0.2f, 0, -0.15f};
                } else {
                    la = new float[]{-2.7f + pump, 0, -0.5f};
                    ra = new float[]{0.2f, 0, 0.15f};
                }
                hy = side ? -0.35f : 0.35f;
                bz = side ? 0.15f : -0.15f;
                if (!moving) {
                    rl = new float[]{side ? 0 : -0.5f, 0, 0.05f};
                    ll = new float[]{side ? -0.5f : 0, 0, -0.05f};
                }
            }
            default -> { return; }
        }
        blend(m.head, hx, hy, 0, w, true);
        blend(m.body, bx, 0, bz, w, true);
        if (ra != null) blend(m.rightArm, ra[0], ra[1], ra[2], w, false);
        if (la != null) blend(m.leftArm, la[0], la[1], la[2], w, false);
        if (rl != null) blend(m.rightLeg, rl[0], rl[1], rl[2], w, false);
        if (ll != null) blend(m.leftLeg, ll[0], ll[1], ll[2], w, false);
        // оверлеи (рукава, штаны, куртка, шляпа), если они не дочерние части
        sync(m.head, m.hat, "hat");
        sync(m.body, m.jacket, "jacket");
        sync(m.rightArm, m.rightSleeve, "right_sleeve");
        sync(m.leftArm, m.leftSleeve, "left_sleeve");
        sync(m.rightLeg, m.rightPants, "right_pants");
        sync(m.leftLeg, m.leftPants, "left_pants");
    }

    /** add=true: прибавить к ванильному повороту, иначе — заменить (плавно). */
    private static void blend(ModelPart p, float x, float y, float z, float w, boolean add) {
        if (add) {
            p.xRot += x * w;
            p.yRot += y * w;
            p.zRot += z * w;
        } else {
            p.xRot += (x - p.xRot) * w;
            p.yRot += (y - p.yRot) * w;
            p.zRot += (z - p.zRot) * w;
        }
    }

    private static void sync(ModelPart from, ModelPart to, String child) {
        if (from.hasChild(child)) return;
        to.x = from.x;
        to.y = from.y;
        to.z = from.z;
        to.xRot = from.xRot;
        to.yRot = from.yRot;
        to.zRot = from.zRot;
    }
}
