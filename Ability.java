package com.illusionary;

public enum Ability {
    EYE("eye", "Dream Eye", 10),
    RUPTURE("rupture", "Geometric Rupture", 12),
    PUPPETS("puppets", "Dream Puppets", 20),
    ORBIT("orbit", "Orbit", 15),
    DREAMSCAPE("dreamscape", "Dreamscape", 45),
    REALITY("reality", "False Reality", 25),
    DREAMSTATE("dreamstate", "Dream State", 180);

    public final String id;
    public final String title;
    public final int defaultCooldown;

    Ability(String id, String title, int defaultCooldown) {
        this.id = id;
        this.title = title;
        this.defaultCooldown = defaultCooldown;
    }

    public static Ability byId(String id) {
        for (Ability a : values()) if (a.id.equals(id)) return a;
        return null;
    }
}
