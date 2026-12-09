package com.drdisagree.reconify.xposed.modules.quicksettings;

/** Arithmetic for the split control center's bounded large-tile grid. */
final class NubiaSplitLargeGridPolicy {
    private NubiaSplitLargeGridPolicy() {}
    static boolean valid(int columns, int rows, int scale) {
        return columns >= 1 && columns <= 4 && rows >= 1 && rows <= 4 && scale >= 60 && scale <= 100;
    }
    static int count(int columns, int rows) { return columns * rows; }
    static int scaled(int size, int percent) { return Math.max(1, Math.round(size * percent / 100f)); }
    static int left(int index, int columns, int padding, int slot, int childWidth, boolean rtl) {
        int column = index % columns;
        if (rtl) column = columns - 1 - column;
        return padding + column * slot + Math.max(0, (slot - childWidth) / 2);
    }
}
