package com.cosmo.visuals;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.*;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

public class CosmoClient implements ClientModInitializer {

    public static boolean sakuraTheme = false;

    public static boolean watermarkEnabled = true;
    public static boolean targetHudEnabled = true;
    public static boolean trailsEnabled = true;
    public static boolean hitParticlesEnabled = true;
    public static boolean jumpCirclesEnabled = true;
    public static boolean fullbrightEnabled = false;

    public static boolean chinaHatEnabled = false;
    public static boolean saturnRingEnabled = true;
    public static boolean angelHaloEnabled = false;
    public static boolean cosmoWingsEnabled = true;
    public static boolean starCrownEnabled = false;
    public static boolean auraShieldEnabled = false;

    private static KeyBinding menuKey;
    private static LivingEntity lastTarget = null;
    private static int targetTimer = 0;
    private static boolean wasOnGround = true;

    public static int c1R() { return sakuraTheme ? 255 : 138; }
    public static int c1G() { return sakuraTheme ? 105 : 43; }
    public static int c1B() { return sakuraTheme ? 180 : 226; }

    public static int c2R() { return sakuraTheme ? 255 : 20; }
    public static int c2G() { return sakuraTheme ? 183 : 110; }
    public static int c2B() { return sakuraTheme ? 213 : 255; }

    public static int hexColor1() { return sakuraTheme ? 0xFFFF69B4 : 0xFF8A2BE2; }
    public static int hexColor2() { return sakuraTheme ? 0xFFFFB7D5 : 0xFF146EFF; }
    public static int hexBg() { return sakuraTheme ? 0xCC240B18 : 0xCC090A1F; }

    @Override
    public void onInitializeClient() {
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cosmo.menu",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                "category.cosmo.visuals"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.world == null) return;

            while (menuKey.wasPressed()) {
                client.setScreen(new CosmoClickGui());
            }

            if (fullbrightEnabled) {
                client.player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 400, 0, false, false));
            } else if (client.player.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
                StatusEffectInstance effect = client.player.getStatusEffect(StatusEffects.NIGHT_VISION);
                if (effect != null && !effect.shouldShowParticles()) {
                    client.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
                }
            }

            if (trailsEnabled && (client.player.getVelocity().x != 0 || client.player.getVelocity().z != 0)) {
                client.world.addParticle(sakuraTheme ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.END_ROD,
                        client.player.getX(), client.player.getY() + 0.15, client.player.getZ(),
                        0, 0.02, 0);
            }

            boolean onGround = client.player.isOnGround();
            if (jumpCirclesEnabled && wasOnGround && !onGround && client.player.getVelocity().y > 0) {
                for (int i = 0; i < 24; i++) {
                    double angle = (Math.PI * 2 * i) / 24;
                    double vx = Math.cos(angle) * 0.18;
                    double vz = Math.sin(angle) * 0.18;
                    client.world.addParticle(sakuraTheme ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.SOUL_FIRE_FLAME,
                            client.player.getX(), client.player.getY() + 0.05, client.player.getZ(),
                            vx, 0.02, vz);
                }
            }
            wasOnGround = onGround;

            if (client.targetedEntity instanceof LivingEntity living && living.isAlive()) {
                lastTarget = living;
                targetTimer = 60;
            } else if (targetTimer > 0) {
                targetTimer--;
                if (targetTimer == 0) lastTarget = null;
            }

            if (hitParticlesEnabled && client.player.handSwinging && client.targetedEntity instanceof LivingEntity target) {
                for (int i = 0; i < 5; i++) {
                    client.world.addParticle(sakuraTheme ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.HEART,
                            target.getX() + (Math.random() - 0.5),
                            target.getY() + target.getHeight() * 0.7,
                            target.getZ() + (Math.random() - 0.5),
                            0, 0.08, 0);
                }
            }
        });

        WorldRenderEvents.AFTER_ENTITIES.register(this::onWorldRender);
        HudRenderCallback.EVENT.register(this::onHudRender);
    }
    private void onWorldRender(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.getPerspective().isFirstPerson()) return;
        if (!chinaHatEnabled && !saturnRingEnabled && !angelHaloEnabled && !cosmoWingsEnabled && !starCrownEnabled && !auraShieldEnabled) return;

        MatrixStack matrices = context.matrixStack();
        if (matrices == null) return;

        Vec3d cameraPos = context.camera().getPos();
        float tickDelta = context.tickCounter().getTickDelta(true);

        double px = MathHelper.lerp(tickDelta, client.player.prevX, client.player.getX()) - cameraPos.x;
        double py = MathHelper.lerp(tickDelta, client.player.prevY, client.player.getY()) - cameraPos.y;
        double pz = MathHelper.lerp(tickDelta, client.player.prevZ, client.player.getZ()) - cameraPos.z;
        float bodyYaw = MathHelper.lerpAngleDegrees(tickDelta, client.player.prevBodyYaw, client.player.bodyYaw);
        double headTop = client.player.getEyeHeight(client.player.getPose()) + 0.28;
        long now = System.currentTimeMillis();

        int r1 = c1R(), g1 = c1G(), b1 = c1B();
        int r2 = c2R(), g2 = c2G(), b2 = c2B();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(net.minecraft.client.gl.ShaderProgramKeys.POSITION_COLOR);
        Tessellator tessellator = Tessellator.getInstance();

        if (chinaHatEnabled) {
            matrices.push();
            matrices.translate(px, py + headTop, pz);
            BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
            Matrix4f m = matrices.peek().getPositionMatrix();
            buf.vertex(m, 0.0f, 0.34f, 0.0f).color(r1, g1, b1, 215);
            for (int i = 0; i <= 32; i++) {
                double a = (Math.PI * 2 * i) / 32;
                boolean alt = (i % 2 == 0);
                buf.vertex(m, (float) Math.cos(a) * 0.56f, 0.0f, (float) Math.sin(a) * 0.56f)
                        .color(alt ? r2 : r1, alt ? g2 : g1, alt ? b2 : b1, 165);
            }
            BufferRenderer.drawWithGlobalProgram(buf.end());
            matrices.pop();
        }

        if (saturnRingEnabled) {
            matrices.push();
            matrices.translate(px, py + client.player.getHeight() * 0.55, pz);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((now % 6000L) / 6000.0f * 360.0f));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(22.0f));
            BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
            Matrix4f m = matrices.peek().getPositionMatrix();
            for (int i = 0; i <= 48; i++) {
                double a = (Math.PI * 2 * i) / 48;
                float c = (float) Math.cos(a), s = (float) Math.sin(a);
                buf.vertex(m, c * 0.72f, 0.0f, s * 0.72f).color(r2, g2, b2, 45);
                buf.vertex(m, c * 0.96f, 0.0f, s * 0.96f).color(r1, g1, b1, 200);
            }
            BufferRenderer.drawWithGlobalProgram(buf.end());
            matrices.pop();
        }

        if (angelHaloEnabled) {
            matrices.push();
            float bob = (float) Math.sin(now / 400.0) * 0.03f;
            matrices.translate(px, py + headTop + 0.16 + bob, pz);
            BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
            Matrix4f m = matrices.peek().getPositionMatrix();
            for (int i = 0; i <= 36; i++) {
                double a = (Math.PI * 2 * i) / 36;
                float c = (float) Math.cos(a), s = (float) Math.sin(a);
                buf.vertex(m, c * 0.28f, 0.0f, s * 0.28f).color(r2, g2, b2, 130);
                buf.vertex(m, c * 0.36f, 0.02f, s * 0.36f).color(r1, g1, b1, 225);
            }
            BufferRenderer.drawWithGlobalProgram(buf.end());
            matrices.pop();
        }

        if (cosmoWingsEnabled) {
            matrices.push();
            matrices.translate(px, py + client.player.getHeight() * 0.68, pz);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-bodyYaw));
            float flap = (float) Math.sin(now / 260.0) * 18.0f + 22.0f;

            for (int side : new int[]{-1, 1}) {
                matrices.push();
                matrices.translate(side * 0.12f, 0.0f, -0.16f);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * flap));
                BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
                Matrix4f m = matrices.peek().getPositionMatrix();
                buf.vertex(m, 0.0f, 0.05f, 0.0f).color(r1, g1, b1, 215);
                buf.vertex(m, side * 0.75f, 0.45f, -0.15f).color(r2, g2, b2, 175);
                buf.vertex(m, side * 0.95f, 0.10f, -0.22f).color(r1, g1, b1, 155);
                buf.vertex(m, side * 0.65f, -0.35f, -0.15f).color(r2, g2, b2, 135);
                buf.vertex(m, side * 0.20f, -0.45f, -0.05f).color(r1, g1, b1, 165);
                BufferRenderer.drawWithGlobalProgram(buf.end());
                matrices.pop();
            }
            matrices.pop();
        }

        if (starCrownEnabled) {
            matrices.push();
            matrices.translate(px, py + headTop + 0.05, pz);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((now % 4000L) / 4000.0f * 360.0f));
            BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
            Matrix4f m = matrices.peek().getPositionMatrix();
            int spikes = 8;
            for (int i = 0; i < spikes; i++) {
                double a1 = (Math.PI * 2 * i) / spikes;
                double a2 = (Math.PI * 2 * (i + 0.7)) / spikes;
                double aMid = (a1 + a2) / 2.0;
                float r = 0.34f;
                buf.vertex(m, (float) Math.cos(a1) * r, 0.0f, (float) Math.sin(a1) * r).color(r2, g2, b2, 195);
                buf.vertex(m, (float) Math.cos(a2) * r, 0.0f, (float) Math.sin(a2) * r).color(r2, g2, b2, 195);
                buf.vertex(m, (float) Math.cos(aMid) * (r + 0.06f), 0.22f, (float) Math.sin(aMid) * (r + 0.06f)).color(r1, g1, b1, 235);
            }
            BufferRenderer.drawWithGlobalProgram(buf.end());
            matrices.pop();
        }

        if (auraShieldEnabled) {
            matrices.push();
            matrices.translate(px, py + 0.06, pz);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-(now % 5000L) / 5000.0f * 360.0f));
            BufferBuilder buf = tessellator.begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
            Matrix4f m = matrices.peek().getPositionMatrix();
            for (int i = 0; i <= 6; i++) {
                double a = (Math.PI * 2 * i) / 6;
                float c = (float) Math.cos(a), s = (float) Math.sin(a);
                buf.vertex(m, c * 0.65f, 0.0f, s * 0.65f).color(r2, g2, b2, 185);
                buf.vertex(m, c * 0.65f, 0.25f, s * 0.65f).color(r1, g1, b1, 25);
            }
            BufferRenderer.drawWithGlobalProgram(buf.end());
            matrices.pop();
        }

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }
     private void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        int screenW = client.getWindow().getScaledWidth();
        int screenH = client.getWindow().getScaledHeight();

        if (watermarkEnabled) {
            int fps = client.getCurrentFps();
            int bx = (int) client.player.getX();
            int by = (int) client.player.getY();
            int bz = (int) client.player.getZ();
            String title = sakuraTheme ? "§d§lSAKURA §7| §f" : "§5§lCOSMO §7| §9";
            String text = title + fps + " FPS §7| §f" + bx + " " + by + " " + bz;
            int width = client.textRenderer.getWidth(text) + 16;
            int x = (screenW - width) / 2;
            int y = 6;

            context.fill(x, y, x + width, y + 17, hexBg());
            context.fill(x, y, x + width / 2, y + 2, hexColor1());
            context.fill(x + width / 2, y, x + width, y + 2, hexColor2());
            context.drawTextWithShadow(client.textRenderer, Text.literal(text), x + 8, y + 5, 0xFFFFFF);
        }

        if (targetHudEnabled && lastTarget != null && lastTarget.isAlive()) {
            int x = screenW / 2 + 16;
            int y = screenH / 2 + 12;
            int boxW = 136;
            int boxH = 42;

            float hp = lastTarget.getHealth();
            float maxHp = lastTarget.getMaxHealth();
            float ratio = Math.min(1.0f, Math.max(0.0f, hp / maxHp));
            double dist = client.player.distanceTo(lastTarget);
            int armor = lastTarget.getArmor();

            context.fill(x, y, x + boxW, y + boxH, hexBg());
            context.fill(x, y, x + boxW, y + 2, hexColor2());
            context.fill(x, y + boxH - 1, x + boxW, y + boxH, hexColor1());

            String name = lastTarget.getName().getString();
            if (name.length() > 14) name = name.substring(0, 14) + "..";
            context.drawTextWithShadow(client.textRenderer, Text.literal("§f§l" + name), x + 7, y + 6, 0xFFFFFF);

            String distText = String.format("§7%.1fm", dist);
            int distW = client.textRenderer.getWidth(distText);
            context.drawTextWithShadow(client.textRenderer, Text.literal(distText), x + boxW - distW - 7, y + 6, 0xAAAAAA);

            String hpColor = sakuraTheme ? "§d" : "§9";
            String stats = String.format(hpColor + "❤ %.1f  §f🛡 %d", hp, armor);
            context.drawTextWithShadow(client.textRenderer, Text.literal(stats), x + 7, y + 18, 0xFFFFFF);

            int barW = boxW - 14;
            int filled = (int) (barW * ratio);
            context.fill(x + 7, y + 31, x + 7 + barW, y + 36, 0x44FFFFFF);
            context.fill(x + 7, y + 31, x + 7 + filled, y + 36, hexColor1());
            if (filled > 2) {
                context.fill(x + 7 + filled - 2, y + 31, x + 7 + filled, y + 36, hexColor2());
            }
        }
    }

    public static class CosmoClickGui extends Screen {
        private int boxX, boxY, boxW, boxH;

        protected CosmoClickGui() {
            super(Text.literal("Cosmo Visuals Menu"));
        }

        @Override
        protected void init() {
            boxW = 316;
            boxH = 192;
            boxX = (this.width - boxW) / 2;
            boxY = (this.height - boxH) / 2;

            this.addDrawableChild(ButtonWidget.builder(getThemeLabel(), b -> {
                sakuraTheme = !sakuraTheme;
                b.setMessage(getThemeLabel());
            }).dimensions(boxX + boxW - 134, boxY + 6, 104, 20).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("§c§l✕"), b -> this.close())
                    .dimensions(boxX + boxW - 26, boxY + 6, 20, 20).build());

            int leftX = boxX + 10;
            int rightX = boxX + 162;
            int startY = boxY + 38;

            addToggle(leftX, startY, "Top HUD", () -> watermarkEnabled, v -> watermarkEnabled = v);
            addToggle(leftX, startY + 24, "Target HUD", () -> targetHudEnabled, v -> targetHudEnabled = v);
            addToggle(leftX, startY + 48, "Hit Particles", () -> hitParticlesEnabled, v -> hitParticlesEnabled = v);
            addToggle(leftX, startY + 72, "Trails", () -> trailsEnabled, v -> trailsEnabled = v);
            addToggle(leftX, startY + 96, "Jump Circles", () -> jumpCirclesEnabled, v -> jumpCirclesEnabled = v);
            addToggle(leftX, startY + 120, "Fullbright", () -> fullbrightEnabled, v -> fullbrightEnabled = v);

            addToggle(rightX, startY, "China Hat", () -> chinaHatEnabled, v -> chinaHatEnabled = v);
            addToggle(rightX, startY + 24, "Saturn Ring", () -> saturnRingEnabled, v -> saturnRingEnabled = v);
            addToggle(rightX, startY + 48, "Angel Halo", () -> angelHaloEnabled, v -> angelHaloEnabled = v);
            addToggle(rightX, startY + 72, "Cosmo Wings", () -> cosmoWingsEnabled, v -> cosmoWingsEnabled = v);
            addToggle(rightX, startY + 96, "Star Crown", () -> starCrownEnabled, v -> starCrownEnabled = v);
            addToggle(rightX, startY + 120, "Aura Shield", () -> auraShieldEnabled, v -> auraShieldEnabled = v);
        }

        private Text getThemeLabel() {
            return Text.literal(sakuraTheme ? "§dTheme: SAKURA 🌸" : "§5Theme: §9COSMO ✦");
        }

        private void addToggle(int x, int y, String name, java.util.function.BooleanSupplier getter, java.util.function.Consumer<Boolean> setter) {
            this.addDrawableChild(ButtonWidget.builder(getLabel(name, getter.getAsBoolean()), b -> {
                boolean next = !getter.getAsBoolean();
                setter.accept(next);
                b.setMessage(getLabel(name, next));
            }).dimensions(x, y, 144, 20).build());
        }

        private Text getLabel(String name, boolean state) {
            return Text.literal(name + ": " + (state ? "§aON" : "§cOFF"));
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            boolean handled = super.mouseClicked(mouseX, mouseY, button);
            if (!handled && (mouseX < boxX || mouseX > boxX + boxW || mouseY < boxY || mouseY > boxY + boxH)) {
                this.close();
                return true;
            }
            return handled;
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            this.renderBackground(context, mouseX, mouseY, delta);
            context.fill(boxX, boxY, boxX + boxW, boxY + boxH, hexBg());
            context.fill(boxX, boxY, boxX + boxW / 2, boxY + 2, hexColor1());
            context.fill(boxX + boxW / 2, boxY, boxX + boxW, boxY + 2, hexColor2());
            context.fill(boxX, boxY + boxH - 2, boxX + boxW, boxY + boxH, hexColor1());

            String header = sakuraTheme ? "§d§l🌸 SAKURA VISUALS §f1.2" : "§5§l✦ §9§lCOSMO VISUALS §f1.2";
            context.drawTextWithShadow(this.textRenderer, Text.literal(header), boxX + 12, boxY + 11, 0xFFFFFF);
            context.drawTextWithShadow(this.textRenderer, Text.literal("§7Visuals & HUD"), boxX + 12, boxY + 27, 0xAAAAAA);
            context.drawTextWithShadow(this.textRenderer, Text.literal("§73D Cosmetics"), boxX + 164, boxY + 27, 0xAAAAAA);

            super.render(context, mouseX, mouseY, delta);
        }
    }
}
   
