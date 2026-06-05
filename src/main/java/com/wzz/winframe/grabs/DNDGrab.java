package com.wzz.winframe.grabs;

import com.wzz.winframe.bridge.WFAbstractWindow;
import com.wzz.winframe.bridge.WFSurface;
import com.wzz.winframe.grabs.PointerGrabMap.ImplicitGrab;

import net.minecraft.world.phys.Vec3;

/** 拖放 grab（Windows 版 DnD 暂未实现，直接 cancel）。 */
public class DNDGrab extends PointerGrab {

    public DNDGrab(ImplicitGrab implicit) { super(implicit.button()); }

    @Override
    public void init() throws GrabDroppedException { mod.bridge.sendMotionOutside(); }

    @Override
    public void release(boolean force) throws GrabDroppedException {
        if (!force) mod.bridge.dndDrop();
        else        mod.bridge.dndCancel();
    }

    @Override public void moveWorld(Vec3 pos, Vec3 view, Vec3 up) throws GrabDroppedException {}

    @Override
    public void hover(WFAbstractWindow window, WFSurface surface, double x, double y)
            throws GrabDroppedException {
        mod.bridge.sendDndMotion(surface, x, y);
    }

    @Override
    public void hoverNone() throws GrabDroppedException {
        mod.bridge.sendDndMotion(null, 0, 0);
    }
}
