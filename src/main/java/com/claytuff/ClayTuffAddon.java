package com.claytuff;

import com.claytuff.modules.BlockBreakControl;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Modules;

public class ClayTuffAddon extends MeteorAddon {
    @Override
    public void onInitialize() {
        Modules.get().add(new BlockBreakControl());
    }

    @Override
    public String getPackage() {
        return "com.claytuff";
    }
}
