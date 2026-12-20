package com.blockhaven.survivalbuddy;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;

/** Подсказки направления: «северо-восток, 120 блоков, чуть правее». */
public final class Directions {
    private static final String[] COMPASS = {"север ↑", "северо-восток ↗", "восток →", "юго-восток ↘", "юг ↓", "юго-запад ↙", "запад ←", "северо-запад ↖"};

    private Directions() {}

    /** Угол на цель: 0 = север (−Z), 90 = восток (+X). */
    public static double bearing(double dx, double dz) {
        double a = Math.toDegrees(Math.atan2(dx, -dz));
        return (a + 360) % 360;
    }

    public static String compass(double bearing) {
        return COMPASS[(int) Math.round(bearing / 45.0) % 8];
    }

    public static String facing(float yaw) {
        double heading = ((yaw + 180) % 360 + 360) % 360; // 0 = север
        return compass(heading);
    }

    /** Куда повернуться относительно взгляда игрока. */
    public static String relative(PlayerEntity player, double bearing) {
        double heading = ((player.getYaw() + 180) % 360 + 360) % 360;
        double diff = ((bearing - heading) % 360 + 540) % 360 - 180; // -180..180
        double ad = Math.abs(diff);
        if (ad < 20) return "прямо перед тобой";
        if (ad > 150) return "позади тебя";
        String side = diff > 0 ? "правее" : "левее";
        return ad < 60 ? "чуть " + side : ad < 110 ? side : "сзади, " + side;
    }

    public static String describe(PlayerEntity player, BlockPos target) {
        double dx = target.getX() + 0.5 - player.getX();
        double dz = target.getZ() + 0.5 - player.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        double b = bearing(dx, dz);
        int dy = target.getY() - player.getBlockY();
        String height = dy > 3 ? ", на " + dy + " выше" : dy < -3 ? ", на " + (-dy) + " ниже" : "";
        if (dist < 3) return "ты уже на месте" + height;
        return Math.round(dist) + " блоков, " + compass(b) + " (" + relative(player, b) + ")" + height;
    }
}
