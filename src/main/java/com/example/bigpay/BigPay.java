package com.example.bigpay;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BigPay implements ClientModInitializer {
    private static final double MINIMUM = 100_000_000;
    private static final long DURATION = 7000;
    // Must match the WHOLE message, so chat like "<bob> x paid you $1B" is ignored.
    private static final Pattern PAID = Pattern.compile(
            "^([.\\w]{1,17}) paid you \\$ ?([\\d,.]+) ?([KMBT]?)\\.?$", Pattern.CASE_INSENSITIVE);

    private static long start = -1;
    private static String sender = "";
    private static String amount = "";

    @Override
    public void onInitializeClient() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) check(message.getString());
        });
        HudElementRegistry.addLast(Identifier.of("bigpay", "animation"), (ctx, tick) -> render(ctx));
        // /bigpaytest plays the animation without any money
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
                dispatcher.register(ClientCommandManager.literal("bigpaytest").executes(c -> {
                    play("TestPlayer", "250M");
                    return 1;
                })));
    }

    private static void check(String raw) {
        Matcher m = PAID.matcher(raw.replaceAll("§.", "").trim());
        if (!m.matches()) return;
        String suffix = m.group(3).toUpperCase();
        double value;
        try {
            value = Double.parseDouble(m.group(2).replace(",", ""));
        } catch (NumberFormatException e) {
            return;
        }
        value *= switch (suffix) {
            case "K" -> 1e3;
            case "M" -> 1e6;
            case "B" -> 1e9;
            case "T" -> 1e12;
            default -> 1;
        };
        if (value >= MINIMUM) play(m.group(1), m.group(2).replaceAll("\\.$", "") + suffix);
    }

    private static void play(String who, String howMuch) {
        sender = who;
        amount = howMuch;
        start = System.currentTimeMillis();
        MinecraftClient.getInstance().getSoundManager().play(
                PositionedSoundInstance.master(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f));
    }

    private static void render(DrawContext ctx) {
        if (start < 0) return;
        long age = System.currentTimeMillis() - start;
        if (age > DURATION) { start = -1; return; }

        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        float t = age / 1000f;
        float fade = Math.min(1f, (DURATION - age) / 800f);
        int a = (int) (255 * fade);

        // dark tint and an opening gold flash
        ctx.fill(0, 0, w, h, (int) (110 * fade) << 24);
        if (age < 400) ctx.fill(0, 0, w, h, ((int) (180 * (1 - age / 400f)) << 24) | 0xFFD700);

        // falling coins that "flip" by changing width
        Random r = new Random(42);
        for (int i = 0; i < 160; i++) {
            int x = r.nextInt(Math.max(1, w));
            float speed = 60 + r.nextInt(140);
            float y = -r.nextInt(h + 200) + t * speed;
            if (y < -10 || y > h) continue;
            int half = 1 + (int) (3 * Math.abs(Math.sin(t * 6 + i)));
            int color = (a << 24) | (i % 4 == 0 ? 0x55FF55 : 0xFFC400);
            ctx.fill(x - half, (int) y, x + half, (int) y + 7, color);
        }

        // title slams in, then pulses
        float slam = age < 500 ? 1 + (1 - age / 500f) * 5 : 1 + 0.08f * (float) Math.sin(t * 8);
        int rainbow = java.awt.Color.HSBtoRGB(t * 0.7f, 0.8f, 1f) & 0xFFFFFF;
        text(ctx, "HUGE PAYMENT!", w / 2f, h * 0.30f, 3f * slam, (a << 24) | rainbow);
        text(ctx, "$" + amount, w / 2f, h * 0.48f, 5f, (a << 24) | 0x55FF55);
        text(ctx, "from " + sender, w / 2f, h * 0.64f, 2f, (a << 24) | 0xFFFFFF);
    }

    private static void text(DrawContext ctx, String s, float x, float y, float scale, int color) {
        if ((color >>> 24) < 8) return;
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x, y);
        ctx.getMatrices().scale(scale, scale);
        ctx.drawCenteredTextWithShadow(font, s, 0, -4, color);
        ctx.getMatrices().popMatrix();
    }
}
