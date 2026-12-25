# SoundRangeTester Feature Specification

## Goal
Build a standalone Singleplayer Minecraft `1.8.9` Ornithe testing mod (**SoundRangeTester**) that creates an interactive sky testing arena reproducing realistic Hypixel BedWars/PvP multiplayer network packet behavior (including vanilla's 16-block sound packet cutoff, 64-block explosion cutoff, online tab-listed `RemoteClientPlayerEntity` actors, and solid floor/wall occlusion geometry) so audio mods like **SoundRange** can be rapidly evaluated without running an external server.

## Requirements
1. **Singleplayer-Only Safety:** All commands, hotbar interactions, GUI clicks, and arena ticks only execute when `server.isSingleplayer()` is true.
2. **Sky Testing Arena (`ArenaBuilder`):**
   - `5×5` stone/quartz/glowstone observation platform at `Y = 180` facing `+Z`.
   - `195`-block wool bridge with colored distance markers at `16`, `32`, `50`, `80`, `120`, and `180` blocks.
   - Toggleable front Base Wall (wool/wood/endstone) for Level occlusion A/B testing (`Open Void Bridge` vs `Occluded Base Wall`).
   - Solid floor/ceiling geometry for `Above (+6)` and `Below (-6)` vertical + occlusion testing.
3. **Multiplayer-Fidelity Virtual NPCs (`FakeNpc`):**
   - Infinite-health packet-driven `PlayerEntity` actors added via `PlayerInfoS2CPacket(ADD_PLAYER)` + `AddPlayerS2CPacket` + `EntityTeleportS2CPacket` + `EntityHeadAnglesS2CPacket` + `EntityAnimationS2CPacket` + `EntityEventS2CPacket(2)` + `EntityEquipmentS2CPacket`.
   - Server-emitted `SoundEventS2CPacket` strictly honors vanilla's `max(volume, 1.0) * 16` radius so sounds beyond 16 blocks (and explosions beyond 64 blocks via `EXPLOSION_HUGE` particles) authentically test client-side sound synthesis.
4. **11 BedWars/PvP Scenarios (`TestScenario`, `SoundRangeTesterSession`):**
   - Walking/Sprinting/Jumping, Placing & Breaking Wool/Wood/Endstone, Infinite-Health NPC vs NPC PvP, TNT Priming & Detonation, Fireball Launch & Explosion, Map-Wide Ender Pearl Landing, Bow Charge/Shot/Hit, BedWars Consumables & Utility (potions, gapples, chests, water splash), Live Wool Bridge Rush, Bed Defense Break & Dragon Growl, and Projectile Flybys & Sky-Drop TNT (arrows, fireballs, pearls, and gravity-falling TNT whizzing past for Doppler testing).
5. **Controls (`TesterCommands`, `TesterItems`):**
   - Commands: `/soundrangetest` (aliases `/srt`, `/soundtest`, `/soundrangetester` with subcommands `start`, `menu`, `next`, `stop`, `above`, `level`, `below`, `wall`, `pause`, `preset <name>`), `/next`, `/setdistance <blocks>`.
   - 8-slot hotbar right-click control kit (Menu Compass, Next Emerald, Above Feather, Level Iron Ingot, Below Anvil, Base Wall Bricks, Distance Clock, Pause/Resume Redstone Torch).
   - 54-slot click-intercepted Chest GUI listing all 10 scenarios, elevation/wall/pause toggles, and 9 preset distances (`4`–`180` blocks), plus live ActionBar status HUD.
