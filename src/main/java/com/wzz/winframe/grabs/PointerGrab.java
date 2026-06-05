package com.wzz.winframe.grabs;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.bridge.WFAbstractWindow;
import com.wzz.winframe.bridge.WFSurface;

import net.minecraft.world.phys.Vec3;

public abstract class PointerGrab {

    public final WinFrame mod;
    public final int button;

    public PointerGrab(int button) {
        this.button = button;
        this.mod    = WinFrame.instance;
    }

    public void drop() throws GrabDroppedException {
        throw new GrabDroppedException();
    }

    public abstract void init()    throws GrabDroppedException;
    public abstract void release(boolean force) throws GrabDroppedException;
    public abstract void moveWorld(Vec3 pos, Vec3 view, Vec3 up) throws GrabDroppedException;

    public void hover(WFAbstractWindow window, WFSurface surface, double x, double y)
            throws GrabDroppedException {}

    public void hoverNone() throws GrabDroppedException {}

    public void onScroll(double scrollX, double scrollY) throws GrabDroppedException {}
}
