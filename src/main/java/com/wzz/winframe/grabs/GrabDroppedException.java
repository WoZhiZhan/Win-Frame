package com.wzz.winframe.grabs;

/** 当 PointerGrab 失效时抛出，用于从 grab 循环中安全退出。 */
public class GrabDroppedException extends Exception {
    private static final long serialVersionUID = 1L;
}
