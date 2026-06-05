package com.wzz.winframe.grabs;

import com.wzz.winframe.WindowDisplay;
import net.minecraft.world.phys.Vec3;

/** 将窗口锚定到玩家视线（右键持物时使用）。 */
public class WindowGrab extends PointerGrab {

    private final WindowDisplay window;

    public WindowGrab(WindowDisplay window, int button) {
        super(button);
        this.window = window;
        window.anchorDistance = 2.0;
    }

    private void checkValid() throws GrabDroppedException {
        if (!window.isValid()) drop();
    }

    @Override public void init()               throws GrabDroppedException { checkValid(); }
    @Override public void release(boolean force) throws GrabDroppedException { checkValid(); }

    @Override
    public void moveWorld(Vec3 pos, Vec3 view, Vec3 up) throws GrabDroppedException {
        checkValid();
        window.anchorToPosView(pos, view, up);
    }

    @Override
    public void onScroll(double scrollX, double scrollY) throws GrabDroppedException {
        checkValid();
        window.adjustAnchorDistance(scrollY);
    }
}
