package org.polyfrost.soundrangetester

enum class TestScenario(
    val id: String,
    val displayName: String,
    val description: String,
    val guiSlot: Int,
) {
    WALK_SPRINT_JUMP(
        id = "walk",
        displayName = "Walking, Sprinting & Jumping",
        description = "NPC paces, sprints, and sprint-jumps on wool.",
        guiSlot = 10,
    ),
    BRIDGE_AND_MINE(
        id = "blocks",
        displayName = "Placing & Breaking Blocks",
        description = "NPC places and breaks wool, wood, and endstone while moving.",
        guiSlot = 11,
    ),
    NPC_PVP(
        id = "pvp",
        displayName = "NPC vs NPC PvP",
        description = "Two infinite-health NPCs strafe, jump, and hit each other.",
        guiSlot = 12,
    ),
    TNT_BLAST(
        id = "tnt",
        displayName = "TNT Priming & Explosion",
        description = "Primes TNT (fuse hiss) and detonates with realistic packet range.",
        guiSlot = 13,
    ),
    FIREBALL_THROW(
        id = "fireball",
        displayName = "Fireball Launch & Impact",
        description = "NPC launches a fireball that flies and explodes on impact.",
        guiSlot = 14,
    ),
    ENDER_PEARL(
        id = "pearl",
        displayName = "Ender Pearl Landing",
        description = "Throws a pearl and broadcasts a map-wide teleport at distance.",
        guiSlot = 15,
    ),
    BOW_DUEL(
        id = "bow",
        displayName = "Bow Charge, Shot & Hit",
        description = "One NPC draws and fires arrows into an infinite-health target.",
        guiSlot = 16,
    ),
    CONSUMABLES_UTILITY(
        id = "utility",
        displayName = "Potions, Gapples, Chests & Water",
        description = "NPC drinks potions, eats gapples, opens chests, and splashes water.",
        guiSlot = 19,
    ),
    BRIDGE_RUSH(
        id = "rush",
        displayName = "Live Wool Bridge Rush",
        description = "NPC sprint-jumps and bridges from your set distance right toward you.",
        guiSlot = 20,
    ),
    BED_DEFENSE_BREAK(
        id = "bed",
        displayName = "Bed Defense Break & Dragon Growl",
        description = "NPC shatters glass, mines endstone/wood/wool, and triggers bed break.",
        guiSlot = 21,
    ),
    PROJECTILE_FLYBY(
        id = "flyby",
        displayName = "Projectile Flybys & Sky-Drop TNT",
        description = "Arrows, fireballs, pearls, and falling TNT whiz past you to test Doppler.",
        guiSlot = 22,
    );

    fun next(): TestScenario {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    companion object {
        @JvmStatic
        fun byId(id: String?): TestScenario? {
            if (id.isNullOrBlank()) return null
            return entries.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) }
        }

        @JvmStatic
        fun byGuiSlot(slot: Int): TestScenario? = entries.firstOrNull { it.guiSlot == slot }
    }
}

enum class ElevationMode(
    val displayName: String,
    val yOffset: Int,
) {
    ABOVE("Above (+6)", 6),
    LEVEL("Level (0)", 0),
    BELOW("Below (-6)", -6),
}

object TesterPresets {
    const val MIN_DISTANCE = 2
    const val MAX_DISTANCE = 250
    const val DEFAULT_DISTANCE = 16

    @JvmField
    val DISTANCE_PRESETS = listOf(4, 10, 16, 24, 32, 50, 80, 120, 180)

    @JvmStatic
    fun clampDistance(blocks: Int): Int = blocks.coerceIn(MIN_DISTANCE, MAX_DISTANCE)

    @JvmStatic
    fun nextDistancePreset(current: Int): Int {
        for (preset in DISTANCE_PRESETS) {
            if (preset > current) return preset
        }
        return DISTANCE_PRESETS.first()
    }
}
