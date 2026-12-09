package com.drdisagree.reconify.xposed.modules.quicksettings;

/** Resolve which local edge maps to the bottom of the screen. */
final class NubiaSplitVolumeDirection {
    private NubiaSplitVolumeDirection() {}
    static int bottomEdge(float localXScreenY, float localYScreenY) {
        if (Math.abs(localXScreenY) > Math.abs(localYScreenY)) return localXScreenY < 0 ? 0 : 1;
        return localYScreenY < 0 ? 2 : 3;
    }
}
