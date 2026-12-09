package com.drdisagree.reconify.xposed.modules.volume;
final class NubiaVolumeMath {
    private NubiaVolumeMath() { }
    static int percent(int level, int max) {
        if (max <= 0) return 0;
        return (int) Math.max(0, Math.min(100, Math.round(100.0 * level / max)));
    }
}
