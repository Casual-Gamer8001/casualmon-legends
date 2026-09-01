package com.kyusama.pixelgo.pixlplus;

public enum PixlPlusBagSection {
    TMHM(0, 63),
    POKEBALL(63, 72),
    HEAL(72, 117),
    BATTLE(117, 124),
    MISC(124, 256);

    private final int startSlot;
    private final int endSlot;

    PixlPlusBagSection(int startSlot, int endSlot) {
        this.startSlot = startSlot;
        this.endSlot = endSlot;
    }

    public int startSlot() {
        return startSlot;
    }

    public int endSlot() {
        return endSlot;
    }

    public int slotCount() {
        return endSlot - startSlot;
    }

    public int pageCount() {
        return Math.max(1, (slotCount() + PixlPlusMenu.VISIBLE_SECTION_SLOTS - 1) / PixlPlusMenu.VISIBLE_SECTION_SLOTS);
    }
}
