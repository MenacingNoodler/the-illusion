package com.illusionary;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Server-wide settings, stored in config/illusionary.json. */
public class Config {
    public float eyeDamage = 8f;
    public float shardDamage = 6f;
    public float orbitDamage = 3f;
    public float puppetDamage = 3f;
    public float ultimateDamage = 12f;
    public double shardSpeed = 1.2;
    public double ringSize = 2.0;
    public int maxPuppets = 6;
    public int dreamStateSeconds = 20;
    public int arenaRadius = 35;
    public Map<String, Integer> cooldowns = new LinkedHashMap<>();
    public Map<String, Boolean> allowed = new LinkedHashMap<>();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config instance = new Config();

    public static Config get() { return instance; }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("illusionary.json");
    }

    public static void load() {
        Config loaded = null;
        try {
            if (Files.exists(path())) loaded = GSON.fromJson(Files.readString(path()), Config.class);
        } catch (IOException | RuntimeException e) {
            Illusionary.LOG.error("Could not read config, using defaults", e);
            instance = new Config().fill();
            return; // keep the broken file so it can be fixed by hand
        }
        instance = (loaded == null ? new Config() : loaded).fill();
        instance.save();
    }

    private Config fill() {
        if (cooldowns == null) cooldowns = new LinkedHashMap<>();
        if (allowed == null) allowed = new LinkedHashMap<>();
        for (Ability a : Ability.values()) {
            cooldowns.putIfAbsent(a.id, a.defaultCooldown);
            allowed.putIfAbsent(a.id, true);
        }
        maxPuppets = Math.max(0, Math.min(12, maxPuppets));
        arenaRadius = Math.max(5, Math.min(48, arenaRadius));
        dreamStateSeconds = Math.max(1, Math.min(120, dreamStateSeconds));
        ringSize = Math.max(0.5, Math.min(6, ringSize));
        shardSpeed = Math.max(0.2, Math.min(3, shardSpeed));
        return this;
    }

    public void save() {
        try {
            Files.writeString(path(), GSON.toJson(this));
        } catch (IOException e) {
            Illusionary.LOG.error("Could not save config", e);
        }
    }
}
