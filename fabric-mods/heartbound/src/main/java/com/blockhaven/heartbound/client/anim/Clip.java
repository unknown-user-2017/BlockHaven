package com.blockhaven.heartbound.client.anim;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Анимация по ключевым кадрам (формат похож на Blockbench/GeckoLib, только проще).
 * <pre>
 * "hug": {
 *   "length": 3.5, "loop": false, "blend": 0.3,
 *   "override": ["rightArm", "leftArm"],
 *   "bones": {
 *     "rightArm": { "rotation": { "0": [0,0,0], "0.6": [-80,-35,0] } },
 *     "root":     { "position": { "0": [0,0,0], "0.6": [0,0,1.5] }, "rotation": {...} }
 *   }
 * }
 * </pre>
 * Кости: head, body, rightArm, leftArm, rightLeg, leftLeg — углы в градусах в системе Minecraft
 * (pitch, yaw, roll; у руки pitch -90 = вытянута вперёд), смещение в пикселях (x вправо, y вверх, z вперёд).
 * root — вся модель целиком: наклоны, приседания, повороты; "pivot" — точка вращения root в пикселях.
 * Между ключами — плавная кривая Catmull-Rom; у ключа можно указать {"value": [...], "ease": "linear"|"step"}.
 */
public final class Clip {
    public static final String[] BONES = {"head", "body", "rightArm", "leftArm", "rightLeg", "leftLeg"};

    public final String name;
    public final float length;
    public final boolean loop;
    public final float blendIn, blendOut;
    public final Set<String> override = new HashSet<>();
    final Map<String, Track> rotation = new HashMap<>();
    final Map<String, Track> position = new HashMap<>();
    public final float[] pivot = new float[3];

    Clip(String name, JsonObject o) {
        this.name = name;
        this.length = o.has("length") ? o.get("length").getAsFloat() : 1f;
        this.loop = o.has("loop") && o.get("loop").getAsBoolean();
        float blend = o.has("blend") ? o.get("blend").getAsFloat() : 0.25f;
        this.blendIn = o.has("blendIn") ? o.get("blendIn").getAsFloat() : blend;
        this.blendOut = o.has("blendOut") ? o.get("blendOut").getAsFloat() : blend;
        if (o.has("override")) for (JsonElement e : o.getAsJsonArray("override")) override.add(e.getAsString());
        if (o.has("pivot")) {
            JsonArray p = o.getAsJsonArray("pivot");
            for (int i = 0; i < 3; i++) pivot[i] = p.get(i).getAsFloat();
        }
        JsonObject bones = o.getAsJsonObject("bones");
        if (bones != null) {
            for (Map.Entry<String, JsonElement> b : bones.entrySet()) {
                JsonObject bo = b.getValue().getAsJsonObject();
                if (bo.has("rotation")) rotation.put(b.getKey(), Track.parse(bo.get("rotation")));
                if (bo.has("position")) position.put(b.getKey(), Track.parse(bo.get("position")));
            }
        }
    }

    /** Время внутри клипа (для повторяющихся — по кругу). */
    public float localTime(float seconds) {
        if (loop && length > 0) return ((seconds % length) + length) % length;
        return MathHelper.clamp(seconds, 0, length);
    }

    /** Сила клипа: плавно входит и выходит. */
    public float weight(float seconds) {
        if (seconds < 0) return 0;
        float in = blendIn <= 0 ? 1 : MathHelper.clamp(seconds / blendIn, 0, 1);
        if (loop) return smooth(in);
        float out = blendOut <= 0 ? (seconds <= length ? 1 : 0) : MathHelper.clamp((length - seconds) / blendOut, 0, 1);
        return smooth(Math.min(in, out));
    }

    public boolean finished(float seconds) {
        return !loop && seconds >= length;
    }

    /** Есть ли у клипа такая кость. */
    public boolean has(String bone) {
        return rotation.containsKey(bone) || position.containsKey(bone);
    }

    /** Значение канала в момент t (градусы или пиксели); null — канала нет. */
    public float[] rot(String bone, float t) {
        Track tr = rotation.get(bone);
        return tr == null ? null : tr.sample(localTime(t), loop ? length : -1);
    }

    public float[] pos(String bone, float t) {
        Track tr = position.get(bone);
        return tr == null ? null : tr.sample(localTime(t), loop ? length : -1);
    }

    static float smooth(float x) {
        return x * x * (3 - 2 * x);
    }

    /** Ключевые кадры одного канала. */
    static final class Track {
        final float[] times;
        final float[][] values;
        final String[] ease;

        Track(float[] times, float[][] values, String[] ease) {
            this.times = times;
            this.values = values;
            this.ease = ease;
        }

        static Track parse(JsonElement el) {
            List<float[]> keys = new ArrayList<>();
            List<String> eases = new ArrayList<>();
            List<Float> times = new ArrayList<>();
            if (el.isJsonArray()) { // постоянное значение
                times.add(0f);
                keys.add(vec(el.getAsJsonArray()));
                eases.add("smooth");
            } else {
                List<Map.Entry<String, JsonElement>> entries = new ArrayList<>(el.getAsJsonObject().entrySet());
                entries.sort((a, b) -> Float.compare(Float.parseFloat(a.getKey()), Float.parseFloat(b.getKey())));
                for (Map.Entry<String, JsonElement> e : entries) {
                    times.add(Float.parseFloat(e.getKey()));
                    if (e.getValue().isJsonArray()) {
                        keys.add(vec(e.getValue().getAsJsonArray()));
                        eases.add("smooth");
                    } else {
                        JsonObject k = e.getValue().getAsJsonObject();
                        keys.add(vec(k.getAsJsonArray("value")));
                        eases.add(k.has("ease") ? k.get("ease").getAsString() : "smooth");
                    }
                }
            }
            float[] t = new float[times.size()];
            for (int i = 0; i < t.length; i++) t[i] = times.get(i);
            return new Track(t, keys.toArray(new float[0][]), eases.toArray(new String[0]));
        }

        private static float[] vec(JsonArray a) {
            return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
        }

        float[] sample(float t, float loopLength) {
            int n = times.length;
            if (n == 1 || t <= times[0]) return values[0].clone();
            if (t >= times[n - 1]) return values[n - 1].clone();
            int i = 0;
            while (i < n - 2 && t >= times[i + 1]) i++;
            float t0 = times[i], t1 = times[i + 1];
            float u = t1 > t0 ? (t - t0) / (t1 - t0) : 1f;
            String e = ease[i + 1];
            float[] a = values[i], b = values[i + 1];
            float[] out = new float[3];
            if ("step".equals(e)) {
                return a.clone();
            } else if ("linear".equals(e)) {
                for (int k = 0; k < 3; k++) out[k] = a[k] + (b[k] - a[k]) * u;
            } else if ("in".equals(e) || "out".equals(e) || "inout".equals(e)) {
                float w = "in".equals(e) ? u * u : "out".equals(e) ? 1 - (1 - u) * (1 - u) : smooth(u);
                for (int k = 0; k < 3; k++) out[k] = a[k] + (b[k] - a[k]) * w;
            } else { // smooth: Catmull-Rom через соседние ключи
                float[] p0 = i > 0 ? values[i - 1] : a;
                float[] p3 = i + 2 < n ? values[i + 2] : b;
                for (int k = 0; k < 3; k++) out[k] = catmull(p0[k], a[k], b[k], p3[k], u);
            }
            return out;
        }

        private static float catmull(float p0, float p1, float p2, float p3, float u) {
            float u2 = u * u, u3 = u2 * u;
            return 0.5f * ((2 * p1) + (-p0 + p2) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u2 + (-p0 + 3 * p1 - 3 * p2 + p3) * u3);
        }
    }
}
