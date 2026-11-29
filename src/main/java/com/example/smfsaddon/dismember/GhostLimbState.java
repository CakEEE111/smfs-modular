package com.example.smfsaddon.dismember;

public interface GhostLimbState {
    String NBT_KEY = "SmfsAddonMissingArms";

    int smfsaddon$missingParts();

    void smfsaddon$setMissingParts(int missingParts);
}
