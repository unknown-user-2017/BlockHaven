package com.terraformersmc.modmenu.api;

import net.minecraft.client.gui.screen.Screen;

/** Заглушка API Mod Menu — только для компиляции, в моды не попадает. */
@FunctionalInterface
public interface ConfigScreenFactory<S extends Screen> {
    S create(Screen parent);
}
