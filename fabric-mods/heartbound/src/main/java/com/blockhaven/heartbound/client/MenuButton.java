package com.blockhaven.heartbound.client;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

import java.util.function.Function;

/**
 * Кнопка мода на главном экране и в меню паузы: колонка слева от основных кнопок,
 * кнопки разных модов-сюрпризов встают друг под другом. На узком экране — короткое название.
 */
public final class MenuButton {
    public static final int X = 4, HEIGHT = 20;

    private MenuButton() {}

    public static void register(java.util.function.Supplier<Text> labelS, java.util.function.Supplier<Text> shortS, Function<Screen, Screen> screenFactory) {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof StarTitleScreen) return; // там своя кнопка «Heartbound»
            boolean title = screen instanceof TitleScreen;
            if (!title && !(screen instanceof GameMenuScreen)) return;
            int width = Math.min(150, w / 2 - (title ? 100 : 102) - 8);
            if (width < 40) return;
            int startY = title ? h / 4 + 48 : h / 4 + 8;
            var buttons = Screens.getButtons(screen);
            int y = startY;
            for (ClickableWidget b : buttons) {
                if (b.getX() == X && b.getWidth() == width && b.getY() >= startY) y = Math.max(y, b.getY() + HEIGHT + 4);
            }
            var tr = MinecraftClient.getInstance().textRenderer;
            Text label = labelS.get(), shortLabel = shortS.get();
            Text text = tr.getWidth(label) + 10 <= width ? label : shortLabel;
            buttons.add(ButtonWidget.builder(text, b -> MinecraftClient.getInstance().setScreen(screenFactory.apply(screen)))
                    .dimensions(X, y, width, HEIGHT).build());
        });
    }
}
