package com.wzz.winframe.grabs;

import java.util.ArrayList;

import org.jetbrains.annotations.Nullable;

import com.wzz.winframe.WinFrame;
import com.wzz.winframe.WindowDisplay;
import com.wzz.winframe.WindowDisplay.DisplayHitResult;
import com.wzz.winframe.bridge.WFAbstractWindow;
import com.wzz.winframe.bridge.WFSurface;

import net.minecraft.world.phys.Vec3;

public class PointerGrabMap {

    private final WinFrame mod;
    private PointerGrab    exclusiveGrab  = null;
    private ImplicitGrabs  implicitGrabs  = null;

    public PointerGrabMap(WinFrame mod) { this.mod = mod; }

    // ── 状态查询 ──────────────────────────────────────────────────────────────

    public boolean isGrabActive()                  { return implicitGrabs != null || exclusiveGrab != null; }
    public boolean isExclusiveGrabActive()          { return exclusiveGrab != null; }
    public boolean isImplicitActive()               { return implicitGrabs != null; }
    public boolean isGrabActive(int button)         {
        return (exclusiveGrab != null && exclusiveGrab.button == button)
            || (implicitGrabs != null && implicitGrabs.contains(button));
    }

    // ── implicit grab ─────────────────────────────────────────────────────────

    public void startImplicit(DisplayHitResult hit) {
        if (isExclusiveGrabActive() || implicitGrabs != null) return;
        implicitGrabs = new ImplicitGrabs(hit);
    }

    public void sendImplicitButton(int button) {
        if (isExclusiveGrabActive() || implicitGrabs == null || implicitGrabs.contains(button)) return;
        int serial = mod.bridge.sendButton(0x110 + button, 1);
        implicitGrabs.add(button, serial);
    }

    // ── exclusive grab ────────────────────────────────────────────────────────

    public void startExclusive(PointerGrab grab) {
        if (isExclusiveGrabActive()) return;
        releaseImplicit();
        try { grab.init(); } catch (GrabDroppedException e) { return; }
        exclusiveGrab = grab;
    }

    // ── 事件分发 ──────────────────────────────────────────────────────────────

    public void moveWorld(Vec3 pos, Vec3 view, Vec3 up) {
        if (exclusiveGrab != null) {
            try { exclusiveGrab.moveWorld(pos, view, up); }
            catch (GrabDroppedException e) { exclusiveGrab = null; }
            return;
        }
        if (implicitGrabs == null) return;
        DisplayHitResult hit = implicitGrabs.window.intersect(pos, view);
        if (hit == null) return;
        Vec3 rel = hit.surfaceLocalOrigin.subtract(
                implicitGrabs.surface.xSubpos, implicitGrabs.surface.ySubpos, 0);
        mod.bridge.sendMotion(rel.x, rel.y);
    }

    public void hover(WFAbstractWindow window, WFSurface surface, double x, double y) {
        if (exclusiveGrab == null) return;
        try { exclusiveGrab.hover(window, surface, x, y); }
        catch (GrabDroppedException e) { exclusiveGrab = null; }
    }

    public void hoverNone() {
        if (exclusiveGrab == null) return;
        try { exclusiveGrab.hoverNone(); }
        catch (GrabDroppedException e) { exclusiveGrab = null; }
    }

    public void onScroll(double scrollX, double scrollY) {
        if (exclusiveGrab == null) return;
        try { exclusiveGrab.onScroll(scrollX, scrollY); }
        catch (GrabDroppedException e) { exclusiveGrab = null; }
    }

    // ── 释放 ─────────────────────────────────────────────────────────────────

    public void release(int button) {
        if (exclusiveGrab != null && exclusiveGrab.button == button) {
            try { exclusiveGrab.release(false); } catch (GrabDroppedException ignored) {}
            exclusiveGrab = null;
            return;
        }
        if (implicitGrabs == null) return;
        if (implicitGrabs.contains(button)) {
            mod.bridge.sendButton(0x110 + button, 0);
            implicitGrabs.remove(button);
        }
        if (implicitGrabs.isEmpty()) implicitGrabs = null;
    }

    private void releaseImplicit() {
        if (implicitGrabs == null) return;
        for (ButtonPress p : implicitGrabs.buttons)
            mod.bridge.sendButton(0x110 + p.button(), 0);
        implicitGrabs = null;
    }

    public void releaseAll() {
        releaseImplicit();
        if (exclusiveGrab == null) return;
        try { exclusiveGrab.release(true); } catch (GrabDroppedException ignored) {}
        exclusiveGrab = null;
    }

    // ── implicit → exclusive 升级 ─────────────────────────────────────────────

    @Nullable
    public ImplicitGrab dropImplicitMatching(int serial) {
        if (isExclusiveGrabActive() || implicitGrabs == null) return null;
        for (ButtonPress p : implicitGrabs.buttons) {
            if (p.serial() == serial) {
                implicitGrabs.remove(p.button());
                return new ImplicitGrab(implicitGrabs, p);
            }
        }
        return null;
    }

    // ── 内部类 ────────────────────────────────────────────────────────────────

    private static class ImplicitGrabs {
        final WindowDisplay window;
        final WFSurface     surface;
        final Vec3          startWorldPos;
        final Vec3          startSurfaceLocal;
        ArrayList<ButtonPress> buttons = new ArrayList<>();

        ImplicitGrabs(DisplayHitResult hit) {
            this.window           = hit.target;
            this.surface          = hit.surface;
            this.startWorldPos    = hit.position;
            this.startSurfaceLocal= hit.surfaceLocalOrigin;
        }

        boolean contains(int button) { return buttons.stream().anyMatch(p -> p.button() == button); }
        boolean isEmpty()            { return buttons.isEmpty(); }
        void add(int button, int serial) { buttons.add(new ButtonPress(button, serial)); }
        void remove(int button)      { buttons.removeIf(p -> p.button() == button); }
    }

    private record ButtonPress(int button, int serial) {}

    /** 从 implicit grab 升级而来的快照，传递给 exclusive grab 构造器。 */
    public record ImplicitGrab(
            WindowDisplay window, WFSurface surface,
            int button, int serial,
            Vec3 startWorldPos, Vec3 startSurfaceLocal) {

        ImplicitGrab(ImplicitGrabs ig, ButtonPress p) {
            this(ig.window, ig.surface, p.button(), p.serial(),
                 ig.startWorldPos, ig.startSurfaceLocal);
        }
    }
}
