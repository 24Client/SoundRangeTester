# SoundRangeTester

Singleplayer Minecraft `1.8.9` (Ornithe) interactive audio testing arena designed to test **SoundRange** (distance attenuation, OpenAL EFX low-pass muffling, block/floor occlusion, remote player sound synthesis, and binaural HRTF) using authentic multiplayer packets.

## How to Use
1. Open any **Singleplayer** world (Void or Superflat recommended).
2. Run **`/soundrangetest`** (or alias `/srt`) in chat — you are teleported to a clean sky observation platform at `Y = 180` facing a `195`-block wool bridge (with colored wool markers at `16`, `32`, `50`, `80`, `120`, and `180` blocks) and given the 8-slot hotbar testing kit.
3. Spin around in place to test left/right binaural audio, and use the hotbar items or commands:
   - **Slot 1 (Compass):** Opens the 54-slot Hypixel-style **Scenarios & Distance GUI**
   - **Slot 2 (Emerald):** Runs **`/next`** to cycle through all 11 scenarios (including Projectile Flybys & Sky-Drop TNT for Doppler testing)
   - **Slot 3 (Feather):** Moves NPC **Above (+6 blocks)** with a solid floor/ceiling in between
   - **Slot 4 (Iron Ingot):** Moves NPC **Level (0 blocks)** on the wool bridge
   - **Slot 5 (Anvil):** Moves NPC **Below (-6 blocks)** beneath your solid stone floor
   - **Slot 6 (Bricks):** Toggles a solid **Base Wall** (wool/wood/endstone) right in front of you for instant open-bridge vs occluded-in-base comparison
   - **Slot 7 (Clock):** Cycles preset distances (`4`, `10`, `16`, `24`, `32`, `50`, `80`, `120`, `180` blocks)
   - **Slot 8 (Redstone Torch):** Pause / Resume playback
   - **Commands:** `/soundrangetest` (aliases `/srt`, `/soundtest`, `/soundrangetester`), `/next`, `/setdistance <blocks>`, `/soundrangetest menu`, `/soundrangetest stop`

Completely inert on multiplayer servers (`server.isSingleplayer()` guard).
