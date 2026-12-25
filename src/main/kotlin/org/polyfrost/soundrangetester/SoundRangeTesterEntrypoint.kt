package org.polyfrost.soundrangetester

import net.fabricmc.api.ClientModInitializer

class SoundRangeTesterEntrypoint : ClientModInitializer {
    override fun onInitializeClient() {
        // Server-side singleplayer commands, hotbar kit, and tick loop are registered via mixins.
    }
}
