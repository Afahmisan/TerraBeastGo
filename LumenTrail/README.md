# TerraBeast GO

A retro, pixel-art location game for Android in the spirit of GPS monster catchers: walk around (or use the indoor joystick), find wild beasts on a real map, catch them, battle rivals and arena bosses, hatch eggs and evolve your team.

## Build and run

Open this folder in Android Studio with **JDK 17** as the Gradle JDK, then run the `app` configuration. From a terminal:

```
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

## What's in the game

- **World map**: real streets (OpenFreeMap) restyled for day, dusk and night. Wild beasts, shrines, arenas and rival trainers spawn deterministically around you and rotate over time. A nearby tracker shows silhouettes until you've seen a species.
- **Walk outside or play indoors**: GPS walking, or an on-screen joystick (18 m/s) that still counts distance for eggs.
- **61 beasts, 8 elements, evolution lines** with rarity tiers from Common to Legendary.
- **Catching**: flick the orb, time the shrinking ring for Nice/Great/Excellent, circle the orb first for a **Curveball** bonus. Rarer beasts are harder: lower base odds, a faster ring, more hops, sidestepping, and Epic/Legendary beasts raise a glowing guard that blocks orbs. Berries, Great/Ultra orbs, shiny variants, optional AR camera.
- **Battle** (menu → BATTLE): training with the professor, 12 rival trainers with themed teams and shields, and tiered arena raid bosses that enrage at low HP. Real time: tap to attack and build a combo, swipe to dodge (late swipe = perfect dodge and a free counter-attack), elemental specials apply Burn, Soak, Shatter or Freeze, critical hits, inventory Potions with a 12-second cooldown, and switching between three beasts. Directional dodges have a 900 ms cooldown, timing cue, and afterimage. Arena wins unlock a bonus catch.
- **Progression**: trainer levels with rewards, stardust and candy to power up and evolve, buddy, eggs (2/5/10 km), daily quests, Dex.
- **Audio**: 47 chiptune tracks in shuffled playlists per mood (title, day, dusk, night, wild, rare, battle, boss, menu, victory) plus retro sound effects, haptics and per-species cries.

## Code layout (`app/src/main/java/id/lumentrail/game`)

| Package | Owns |
|---|---|
| `domain` | Species/Dex, rules (CP, catch odds, catch behaviour by rarity), world generation, battle engine, odometer. Pure Kotlin, unit tested. |
| `data` | Room entities, DAO and the transactional `GameRepository`. |
| `platform` | Location, device orientation (AR), audio. |
| `ui` | `GameViewModel` (navigation + game flow) and Compose screens: `map`, `catching`, `battle`, `collection`, `moments`, `menus`, `onboarding`, shared `kit`. |

Assets and their licences are listed in [docs/CREDITS.md](docs/CREDITS.md). The pre-rewrite project is archived at `../_backup/LumenTrail-original-2026-12-09.zip`.

## Untuk kontributor

Baca [docs/IMPROVEMENTS.md](docs/IMPROVEMENTS.md) untuk peta kode, aturan proyek, dan daftar hal yang masih bisa ditingkatkan.
