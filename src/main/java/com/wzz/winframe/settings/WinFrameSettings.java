package com.wzz.winframe.settings;

public class WinFrameSettings {

    private int     pixelsPerBlock      = 200;
    private boolean translucencyHotfix  = true;
    private boolean windowAntialiasing  = true;
    private String  keymap              = "";

    public int     getPixelsPerBlock()              { return pixelsPerBlock; }
    public void    setPixelsPerBlock(int v)         { pixelsPerBlock = Math.max(1, v); }

    public boolean isTranslucencyHotfix()           { return translucencyHotfix; }
    public void    setTranslucencyHotfix(boolean v) { translucencyHotfix = v; }

    public boolean isWindowAntialiasing()           { return windowAntialiasing; }
    public void    setWindowAntialiasing(boolean v) { windowAntialiasing = v; }

    public String  getKeymap()                      { return keymap; }
    public void    setKeymap(String v)              { keymap = v; }
}
