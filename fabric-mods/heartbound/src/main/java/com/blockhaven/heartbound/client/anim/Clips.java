package com.blockhaven.heartbound.client.anim;

import com.blockhaven.heartbound.HeartboundMod;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Все анимации: assets/heartbound/animations/*.json в моде и (по желанию) config/heartbound/animations/*.json —
 * свои файлы с теми же именами заменяют встроенные.
 */
public final class Clips {
    private static final String[] BUILTIN = {"romance.json", "playful.json", "solo.json", "idle.json"};
    private static final Map<String, Clip> CLIPS = new HashMap<>();
    private static final float DEG = MathHelper.RADIANS_PER_DEGREE;

    private Clips() {}

    public static Path userDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("heartbound").resolve("animations");
    }

    public static synchronized void reload() {
        CLIPS.clear();
        for (String f : BUILTIN) {
            try (InputStream in = Clips.class.getResourceAsStream("/assets/heartbound/animations/" + f)) {
                if (in != null) load(new InputStreamReader(in, StandardCharsets.UTF_8), f);
            } catch (Exception e) {
                HeartboundMod.LOGGER.warn("Не удалось загрузить анимации {}", f, e);
            }
        }
        Path dir = userDir();
        if (Files.isDirectory(dir)) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) {
                for (Path p : ds) {
                    try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                        load(r, p.getFileName().toString());
                    } catch (Exception e) {
                        HeartboundMod.LOGGER.warn("Ошибка в файле анимаций {}", p, e);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        HeartboundMod.LOGGER.info("Анимаций загружено: {}", CLIPS.size());
    }

    private static void load(Reader r, String file) {
        JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
        JsonObject anims = root.has("animations") ? root.getAsJsonObject("animations") : root;
        for (Map.Entry<String, JsonElement> e : anims.entrySet()) {
            try {
                CLIPS.put(e.getKey(), new Clip(e.getKey(), e.getValue().getAsJsonObject()));
            } catch (Exception ex) {
                HeartboundMod.LOGGER.warn("Анимация {} в {} с ошибкой: {}", e.getKey(), file, ex.toString());
            }
        }
    }

    public static Clip get(String name) {
        if (CLIPS.isEmpty()) reload();
        return CLIPS.get(name);
    }

    public static int count() {
        return CLIPS.size();
    }

    // ---------------- применение к модели ----------------

    static ModelPart part(BipedEntityModel<?> m, String bone) {
        return switch (bone) {
            case "head" -> m.head;
            case "body" -> m.body;
            case "rightArm" -> m.rightArm;
            case "leftArm" -> m.leftArm;
            case "rightLeg" -> m.rightLeg;
            case "leftLeg" -> m.leftLeg;
            default -> null;
        };
    }

    /** Вернуть «смещения» костей к исходным (модель общая для всех сущностей). Вызывать до ванильного setAngles. */
    public static void resetPivots(BipedEntityModel<?> m) {
        // Полный сброс, а не только точек опоры: ванильная модель не обнуляет наклон (roll) головы и тела,
        // и добавки «дыхания» и клипов копились кадр за кадром — голова постепенно заваливалась и крутилась.
        for (String b : Clip.BONES) part(m, b).resetTransform();
        m.hat.resetTransform();
    }

    /** Наложить клип на кости в момент t (секунды) с силой weight. */
    public static void apply(BipedEntityModel<?> m, Clip clip, float t, float weight) {
        if (clip == null || weight <= 0) return;
        for (String b : Clip.BONES) {
            ModelPart p = part(m, b);
            float[] r = clip.rot(b, t);
            if (r != null) {
                float x = r[0] * DEG, y = r[1] * DEG, z = r[2] * DEG;
                if (clip.override.contains(b)) {
                    p.pitch = MathHelper.lerp(weight, p.pitch, x);
                    p.yaw = MathHelper.lerp(weight, p.yaw, y);
                    p.roll = MathHelper.lerp(weight, p.roll, z);
                } else {
                    p.pitch += x * weight;
                    p.yaw += y * weight;
                    p.roll += z * weight;
                }
            }
            float[] pos = clip.pos(b, t);
            if (pos != null) {
                p.pivotX -= pos[0] * weight;
                p.pivotY -= pos[1] * weight;
                p.pivotZ -= pos[2] * weight;
            }
        }
    }

    /**
     * Наклоны/повороты всего тела. Вызывать в setupTransforms после поворота по yaw:
     * x — вправо, y — вверх, z — вперёд (пиксели); rotation: pitch вперёд, yaw вправо, roll вправо.
     */
    public static void applyRoot(MatrixStack ms, Clip clip, float t, float weight) {
        if (clip == null || weight <= 0) return;
        float[] pos = clip.pos("root", t);
        float[] rot = clip.rot("root", t);
        if (pos != null) ms.translate(pos[0] / 16f * weight, pos[1] / 16f * weight, -pos[2] / 16f * weight);
        if (rot != null) {
            float px = clip.pivot[0] / 16f, py = clip.pivot[1] / 16f, pz = -clip.pivot[2] / 16f;
            ms.translate(px, py, pz);
            ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-rot[1] * weight));
            ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-rot[0] * weight));
            ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-rot[2] * weight));
            ms.translate(-px, -py, -pz);
        }
    }

    /** Живость в покое: дыхание, лёгкое покачивание головы и рук. */
    public static void idle(BipedEntityModel<?> m, float ageTicks, float limbDistance, int seed, float strength) {
        float s = ageTicks / 20f + (seed & 255) * 0.37f;
        float still = (1f - MathHelper.clamp(limbDistance * 3f, 0f, 1f)) * strength;
        if (still <= 0) return;
        float breath = MathHelper.sin(s * MathHelper.TAU / 3.6f);
        m.head.pitch += (0.025f * breath + 0.05f * MathHelper.sin(s * 0.61f)) * still;
        m.head.roll += 0.045f * MathHelper.sin(s * 0.43f) * still;
        m.rightArm.roll += (0.035f + 0.03f * breath) * still;
        m.leftArm.roll -= (0.035f + 0.03f * breath) * still;
        m.rightArm.pitch += 0.03f * MathHelper.sin(s * 0.5f) * still;
        m.leftArm.pitch -= 0.03f * MathHelper.sin(s * 0.5f + 1f) * still;
        m.rightArm.pivotY -= 0.15f * breath * still;
        m.leftArm.pivotY -= 0.15f * breath * still;
    }

    /** Покачивание всего тела в покое (перенос веса с ноги на ногу). */
    public static void idleRoot(MatrixStack ms, float ageTicks, float limbDistance, int seed, float strength) {
        float s = ageTicks / 20f + (seed & 255) * 0.37f;
        float still = (1f - MathHelper.clamp(limbDistance * 3f, 0f, 1f)) * strength;
        if (still <= 0) return;
        ms.translate(0, 0.006f * MathHelper.sin(s * MathHelper.TAU / 3.6f) * still, 0);
        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(1.3f * MathHelper.sin(s * 0.33f) * still));
    }

    /** После изменения рук/ног — обновить «второй слой» скина. */
    public static void syncLayers(PlayerEntityModel<?> m) {
        m.leftSleeve.copyTransform(m.leftArm);
        m.rightSleeve.copyTransform(m.rightArm);
        m.leftPants.copyTransform(m.leftLeg);
        m.rightPants.copyTransform(m.rightLeg);
        m.jacket.copyTransform(m.body);
        m.hat.copyTransform(m.head);
    }
}
