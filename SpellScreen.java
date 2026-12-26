package com.example.wandcraft;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class SpellScreen extends Screen {
    private static final int COLS = 4, W = 100, H = 18;
    private final int current;
    private final long opened = System.currentTimeMillis();

    private SpellScreen(int current) {
        super(Component.literal("Книга заклинаний"));
        this.current = current;
    }

    static void open(int current) {
        Minecraft.getInstance().setScreen(new SpellScreen(current));
    }

    private int left() { return (width - COLS * W) / 2; }
    private int top() { return (height - (Spell.values().length + COLS - 1) / COLS * H) / 2 + 8; }

    private int hovered(double mx, double my) {
        int x = (int) Math.floor((mx - left()) / W);
        int y = (int) Math.floor((my - top()) / H);
        int i = y * COLS + x;
        return x >= 0 && x < COLS && y >= 0 && i < Spell.values().length ? i : -1;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        float fade = Math.min(1f, (System.currentTimeMillis() - opened) / 200f);
        int slide = (int) ((1 - fade) * 20);
        int l = left(), t = top();
        int rows = (Spell.values().length + COLS - 1) / COLS;
        g.fill(l - 8, t - 22 + slide, l + COLS * W + 8, t + rows * H + 8 + slide, 0xE0140C24);
        g.renderOutline(l - 8, t - 22 + slide, COLS * W + 16, rows * H + 30, 0xFFC9A24B);
        g.drawCenteredString(font, title, width / 2, t - 15 + slide, 0xFFE8C66A);
        int hover = hovered(mx, my);
        for (Spell s : Spell.values()) {
            int x = l + s.ordinal() % COLS * W, y = t + s.ordinal() / COLS * H + slide;
            boolean over = s.ordinal() == hover;
            g.fill(x + 1, y + 1, x + W - 1, y + H - 1, over ? 0xFF4A3570 : 0xFF241A3A);
            g.fill(x + 3, y + 4, x + 6, y + H - 4, 0xFF000000 | s.color);
            if (s.ordinal() == current) g.renderOutline(x + 1, y + 1, W - 2, H - 2, 0xFFFFD700);
            String name = font.plainSubstrByWidth(s.title, W - 12);
            g.drawString(font, name, x + 9, y + 5, over ? 0xFFFFFF : 0xD8D0E8);
        }
        if (hover >= 0) {
            Spell s = Spell.values()[hover];
            g.renderComponentTooltip(font, List.of(
                Component.literal(s.title).withStyle(ChatFormatting.GOLD),
                Component.literal(s.description),
                Component.literal("Перезарядка: " + s.cooldown / 20 + " с").withStyle(ChatFormatting.GRAY)), mx, my);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = hovered(mx, my);
        if (button == 0 && i >= 0) {
            Net.CHANNEL.sendToServer(i);
            onClose();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
