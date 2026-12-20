package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.HeartboundMod;
import com.blockhaven.heartbound.Persona;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

/**
 * Свои скины: положи lira.png и kai.png (64×64, как обычный скин Minecraft)
 * в папку .minecraft/config/heartbound/skins — и нажми «Обновить скины» в настройках.
 */
public final class SkinManager {
    private static final Map<Persona, Identifier> CUSTOM = new EnumMap<>(Persona.class);
    private static boolean loaded;
    public static String lastStatus = "";

    private SkinManager() {}

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("heartbound").resolve("skins");
    }

    public static Identifier defaultTexture(Persona p) {
        return Identifier.of(HeartboundMod.MOD_ID, "textures/entity/" + p.id + ".png");
    }

    public static Identifier texture(Persona p) {
        if (!loaded) reload();
        return CUSTOM.getOrDefault(p, defaultTexture(p));
    }

    public static boolean hasCustom(Persona p) {
        if (!loaded) reload();
        return CUSTOM.containsKey(p);
    }

    public static void reload() {
        loaded = true;
        var tm = MinecraftClient.getInstance().getTextureManager();
        StringBuilder status = new StringBuilder();
        try {
            Files.createDirectories(dir());
            Path readme = dir().resolve("README.txt");
            if (!Files.exists(readme)) {
                Files.writeString(readme, """
                        Свои скины для Heartbound / Custom skins for Heartbound

                        lira.png — скин Лиры / Lira's skin
                        kai.png  — скин Кая  / Kai's skin

                        Формат: обычный скин Minecraft 64x64 PNG (например, из Nova Skin).
                        Format: a regular 64x64 Minecraft skin PNG.
                        Тонкие или широкие руки — в настройках мода (кнопка «♥ Спутники»).
                        После замены файла нажми «Обновить скины» / press "Reload skins".
                        """, StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            HeartboundMod.LOGGER.warn("Не удалось создать папку скинов", e);
        }
        for (Persona p : Persona.values()) {
            Identifier id = Identifier.of(HeartboundMod.MOD_ID, "custom_skin/" + p.id);
            if (CUSTOM.remove(p) != null) tm.destroyTexture(id);
            Path file = dir().resolve(p.id + ".png");
            if (!Files.exists(file)) continue;
            try (InputStream in = Files.newInputStream(file)) {
                NativeImage img = NativeImage.read(in);
                if (img.getWidth() != 64 || img.getHeight() != 64) {
                    status.append(p.id).append(".png: ").append(img.getWidth()).append('×').append(img.getHeight()).append(" ≠ 64×64  ");
                    img.close();
                    continue;
                }
                tm.registerTexture(id, new NativeImageBackedTexture(img));
                CUSTOM.put(p, id);
                status.append(p.id).append(".png ✔  ");
            } catch (Exception e) {
                HeartboundMod.LOGGER.warn("Не удалось загрузить скин {}", file, e);
                status.append(p.id).append(".png ✖  ");
            }
        }
        lastStatus = status.toString().trim();
    }
}
