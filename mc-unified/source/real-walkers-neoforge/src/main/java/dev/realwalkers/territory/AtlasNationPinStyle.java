package dev.realwalkers.territory;

import java.lang.reflect.Field;

/** Size policy for optional Atlas world-map landmarks. */
public final class AtlasNationPinStyle {
    private AtlasNationPinStyle() {}
    private static final ClassValue<Field[]> GODONE_PIN_FIELDS = new ClassValue<>() {
        @Override protected Field[] computeValue(Class<?> type) {
            try {
                return new Field[]{type.getField("source"), type.getField("icon"), type.getField("name")};
            } catch (NoSuchFieldException ex) {
                return new Field[0];
            }
        }
    };

    public static float nationSize(Object marker, float normal) {
        if (marker == null || !Boolean.getBoolean("godone.atlasNationLandmarks")) return normal;
        Field[] fields = GODONE_PIN_FIELDS.get(marker.getClass());
        if (fields.length != 3) return normal;
        try {
            if (!(fields[0].get(marker) instanceof Enum<?> source) || !"GLOBAL".equals(source.name())) return normal;
            Object icon = fields[1].get(marker);
            // Reserved Godone sprites plus the already-saved Mechanical City pin.
            boolean nation = icon instanceof String key && (key.startsWith("realwalkers:nation_")
                || ("embersatlas:gear".equals(key) && "机械城".equals(fields[2].get(marker))));
            return nation ? Math.max(12.0f, normal * 1.65f) : normal;
        } catch (IllegalAccessException ex) {
            return normal;
        }
    }

}
