package com.terraformersmc.modmenu.api;

/** Заглушка API Mod Menu — только для компиляции, в моды не попадает. */
public interface ModMenuApi {
    default ConfigScreenFactory<?> getModConfigScreenFactory() {
        return screen -> null;
    }
}
