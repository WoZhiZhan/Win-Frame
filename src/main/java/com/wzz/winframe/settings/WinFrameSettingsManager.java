package com.wzz.winframe.settings;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Field;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.wzz.winframe.WinFrame;
import net.minecraft.client.Minecraft;

public class WinFrameSettingsManager {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final File configFile;
    public WinFrameSettings settings;

    public WinFrameSettingsManager(WinFrame mod) {
        configFile = new File(Minecraft.getInstance().gameDirectory, "config/winframe.json");
    }

    public WinFrameSettings load() {
        if (!configFile.exists()) {
            settings = new WinFrameSettings();
            save(settings);
            return settings;
        }
        try (FileReader r = new FileReader(configFile)) {
            settings = GSON.fromJson(r, WinFrameSettings.class);
            if (settings == null) settings = new WinFrameSettings();
        } catch (IOException e) {
            WinFrame.LOGGER.error("[WinFrame] Config load failed", e);
            settings = new WinFrameSettings();
        }
        return settings;
    }

    public void save(WinFrameSettings s) {
        configFile.getParentFile().mkdirs();
        try (FileWriter w = new FileWriter(configFile)) { GSON.toJson(s, w); }
        catch (IOException e) { WinFrame.LOGGER.error("[WinFrame] Config save failed", e); }
    }

    // ── SettingsWidget 用：通过字段名反射读写 ────────────────────────────────

    public boolean getBooleanSetting(String name) {
        try { return (boolean) field(name).get(settings); }
        catch (Exception e) { return false; }
    }

    public void setBooleanSetting(String name, boolean value) {
        try { field(name).set(settings, value); save(settings); }
        catch (Exception ignored) {}
    }

    public int getIntSetting(String name) {
        try { return (int) field(name).get(settings); }
        catch (Exception e) { return 0; }
    }

    public void setIntSetting(String name, int value) {
        try { field(name).set(settings, value); save(settings); }
        catch (Exception ignored) {}
    }

    private Field field(String name) throws NoSuchFieldException {
        Field f = WinFrameSettings.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}
