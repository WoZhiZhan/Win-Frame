package com.wzz.winframe.grabs;

import com.wzz.winframe.WindowDisplay;
import com.wzz.winframe.WindowDisplay.DisplayHitResult;
import com.wzz.winframe.bridge.WFAbstractWindow.SurfaceGeometry;
import com.wzz.winframe.bridge.WFToplevel;
import com.wzz.winframe.grabs.PointerGrabMap.ImplicitGrab;

import net.minecraft.world.phys.Vec3;

/** 交互式调整窗口大小（对应 xdg_toplevel.resize）。 */
public class ResizeGrab extends PointerGrab {

    private final WindowDisplay  window;
    private final WFToplevel     toplevel;
    private final Vec3           initialSurfaceLocal;
    private final ResizeEdges    edges;
    private final SurfaceGeometry initialGeometry;
    private final Vec3           initialDisplayPos;

    private int width;
    private int height;

    public ResizeGrab(ImplicitGrab implicit, int edgesMask) {
        super(implicit.button());
        this.window              = implicit.window();
        this.toplevel            = (WFToplevel) window.window;
        this.initialSurfaceLocal = implicit.startSurfaceLocal();
        this.edges               = ResizeEdges.forNumber(edgesMask);
        this.initialGeometry     = window.window.geometry;
        this.width               = initialGeometry.width();
        this.height              = initialGeometry.height();
        this.initialDisplayPos   = window.origin();
    }

    @Override public void init()               throws GrabDroppedException {}
    @Override public void release(boolean force) throws GrabDroppedException {}

    @Override
    public void moveWorld(Vec3 pos, Vec3 view, Vec3 up) throws GrabDroppedException {
        if (!window.isValid()) drop();

        DisplayHitResult hit = window.intersect(pos, view);
        if (hit == null) return;

        int hm = edges.horizontalMult();
        int vm = edges.verticalMult();

        Vec3 surfLocalInitial = window.worldToLocal(initialDisplayPos);
        Vec3 diff = hit.surfaceLocalOrigin
                .subtract(surfLocalInitial)
                .subtract(initialSurfaceLocal);

        int dx = (int) diff.x * hm;
        int dy = (int) diff.y * vm;

        int nw = initialGeometry.width()  + dx;
        int nh = initialGeometry.height() + dy;

        if (nw == width && nh == height) return;
        if (nw < 1 || nh < 1 || nw > 10000 || nh > 10000) return;

        window.moveOrigin(initialDisplayPos);
        if (hm < 0) window.pivot = window.pivot.add(window.localX().scale(-dx));
        if (vm < 0) window.pivot = window.pivot.add(window.localY().scale(-dy));

        mod.bridge.resizeToplevelInteractive(toplevel, nw, nh);
        width  = nw;
        height = nh;
    }

    private enum ResizeEdges {
        NONE, TOP, BOTTOM, LEFT, TOP_LEFT, BOTTOM_LEFT, RIGHT, TOP_RIGHT, BOTTOM_RIGHT;

        public static ResizeEdges forNumber(int n) {
            return switch (n) {
                case 1  -> TOP;     case 2  -> BOTTOM;
                case 4  -> LEFT;    case 5  -> TOP_LEFT;
                case 6  -> BOTTOM_LEFT; case 8  -> RIGHT;
                case 9  -> TOP_RIGHT;   case 10 -> BOTTOM_RIGHT;
                default -> NONE;
            };
        }

        public int horizontalMult() {
            return switch (this) {
                case RIGHT, TOP_RIGHT, BOTTOM_RIGHT -> 1;
                case LEFT,  TOP_LEFT,  BOTTOM_LEFT  -> -1;
                default -> 0;
            };
        }

        public int verticalMult() {
            return switch (this) {
                case BOTTOM, BOTTOM_RIGHT, BOTTOM_LEFT -> 1;
                case TOP,    TOP_RIGHT,    TOP_LEFT    -> -1;
                default -> 0;
            };
        }
    }
}
