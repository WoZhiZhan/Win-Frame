package com.wzz.winframe.grabs;

import com.wzz.winframe.CursorShape;
import com.wzz.winframe.WindowDisplay;
import com.wzz.winframe.WindowDisplay.DisplayHitResult;
import com.wzz.winframe.grabs.PointerGrabMap.ImplicitGrab;

import net.minecraft.world.phys.Vec3;

/** 交互式拖动窗口（对应 xdg_toplevel.move）。 */
public class MoveGrab extends PointerGrab {

    private final WindowDisplay window;
    private final Vec3 initialSurfaceLocal;

    public MoveGrab(ImplicitGrab implicit) {
        super(implicit.button());
        this.window              = implicit.window();
        this.initialSurfaceLocal = implicit.startSurfaceLocal();
    }

    @Override public void init()               throws GrabDroppedException {}
    @Override public void release(boolean force) throws GrabDroppedException {}

    @Override
    public void moveWorld(Vec3 pos, Vec3 view, Vec3 up) throws GrabDroppedException {
        if (!window.isValid()) drop();

        mod.cursorShape = CursorShape.ALL_RESIZE;

        DisplayHitResult hit = window.intersect(pos, view);
        if (hit == null) return;

        Vec3 diff = hit.surfaceLocalOrigin.subtract(initialSurfaceLocal);
        window.pivot = window.pivot
                .add(window.localX().scale(diff.x))
                .add(window.localY().scale(diff.y));
    }
}
