package com.drdisagree.reconify.xposed.modules.lockscreen;

import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import java.util.List;

/** Find the widget branch that can be shifted down in the vendor's vertical layout. */
final class NubiaClockReflow {
    private NubiaClockReflow() {}
    static View widgetBranch(View widget, List<View> clockParts, ViewGroup stop) {
        View branch = widget;
        for (int depth = 0; depth < 24 && branch != null; depth++) {
            if (!(branch.getParent() instanceof ViewGroup parent)) return null;
            if (parent instanceof LinearLayout column && column.getOrientation() == LinearLayout.VERTICAL) {
                int widgetIndex = parent.indexOfChild(branch);
                boolean prior = widgetIndex > 0 && !clockParts.isEmpty();
                for (View part : clockParts) {
                    View child = directChild(parent, part);
                    if (child == null || child == branch || parent.indexOfChild(child) >= widgetIndex) {
                        prior = false; break;
                    }
                }
                if (prior && branch.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) return branch;
            }
            if (parent == stop) break;
            branch = parent;
        }
        return null;
    }
    /** A widget may sit below the clock in a separate vendor linear branch. */
    static View positionedWidgetBranch(View widget, List<View> clockParts,
                                       int widgetTop, int clockBottom) {
        if (!(widget.getParent() instanceof LinearLayout) ||
                !(widget.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) ||
                clockParts.isEmpty() || widgetTop < clockBottom) return null;
        if (widget instanceof ViewGroup group) {
            for (View part : clockParts) {
                if (part == widget || directChild(group, part) != null) return null;
            }
        } else if (clockParts.contains(widget)) return null;
        return widget;
    }
    /** Converges even when the vendor's gravity moves a child by less than its margin. */
    static int adjustedWidgetMargin(int currentExtra, int widgetTop, int clockBottom, int gap) {
        long missing = (long) clockBottom + Math.max(0, gap) - widgetTop;
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, (long) currentExtra + missing));
    }
    static boolean canExpandNative(ViewGroup item, View nativeClock) {
        if (!(item instanceof LinearLayout column) || nativeClock.getParent() != item) return false;
        if (column.getOrientation() == LinearLayout.VERTICAL) return true;
        for (int i = 0; i < item.getChildCount(); i++) {
            View child = item.getChildAt(i);
            if (child != nativeClock && child.getVisibility() != View.GONE) return false;
        }
        return true;
    }
    private static View directChild(ViewGroup parent, View child) {
        View current = child;
        for (int i = 0; i < 24 && current != null; i++) {
            if (current.getParent() == parent) return current;
            current = current.getParent() instanceof View next ? next : null;
        }
        return null;
    }
}
