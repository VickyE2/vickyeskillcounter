# VickyEs Kill Counter
Just like in the name it is a mod that adds a configurable kill counter to the players gui and the tab screen with the ability to make teams.

# VERSION - 1.0.3-TOKS
> This is the base version with nothing much going on. no changes whatsoever (base... something similar?).

# VERSION - 2.0.0-TOKI
### A MAJOR OVERHAUL HAPPENED
#### <p style = "color: orange">HitBox and KillCam System</p>
- This adds a great overhaul to the way attacks work on the player and how mobs attack the players.
- It now uses a hitbox system (arms, legs, torso and head) with configurable damage multipliers where it now takes damage instead of the default player (single cube) hitbox.
- Added a kill cam system where when a player dies (with configurable timing values) the player switches to the killer (or his teammates) camera until he respawns. if no teammate present he just inspects himself.
#### <p style = "color: orange">KillBanner System</p>
- This adds a customisable list of kills to the screen when a player is killed or dies to another player.
- The color size and alignment can all be customised by the client in the <b>client config.</b>
#### <p style="color:grey">Other Improvements</p>
- Improved the team system commands (/kc_team) and made it much more user-friendly. (a gui is being planned for the next update)
- Added more team icons and fixed team icon listing in chat
- Added team roles, settings, overrides and many other improvements to the team system.

# VERSION - 3.0.0-TOKI
## Tactical Combat Overhaul

**A new foundation for tactical combat, damage intelligence, and player feedback.**

Version 3.0.0-TOKI represents a major technical and visual overhaul of VickyEs Kill Counter. This release focuses on improving the reliability of the combat systems, rebuilding damage tracking around a more structured architecture, and introducing a unified tactical interface.

The goal is to make combat more informative and responsive without losing the simplicity of Minecraft's underlying gameplay.

From regional player hitboxes and detailed damage reports to an enhanced kill-cam and a redesigned scoreboard, this release brings the mod closer to a cohesive tactical combat experience.

### Major Highlights

- **Rebuilt damage architecture:** Replaced the legacy hitbox registry approach with a dedicated damage classification, routing, policy, and tracking pipeline.
- **Regional player hitboxes:** Improved handling of individual player body regions, including the head, torso, arms, and legs.
- **Enhanced mob targeting:** Improved mob target selection through configurable regional preferences and dynamic hitbox ownership resolution.
- **Detailed damage tracking:** Damage records now capture attacker and victim information, damage types, affected regions, hit counts, and lethal damage attribution.
- **Tactical UI framework:** Introduced a shared rendering and theming system for the mod's HUD, kill banners, scoreboard, and kill-cam.
- **New visual themes:** Added Valorant Crimson and Call of Duty Mobile Gold & Silver presets.

---
## Added

### Tactical UI Framework

Introduced a reusable tactical UI framework designed to give the mod a consistent visual identity.

The framework includes:

- Shared tactical rendering utilities.
- Reusable panel and button components.
- Responsive UI metrics and layout calculations.
- Theme-based color palettes and geometry settings.
- Consistent styling across supported HUD elements and screens.

Two visual presets are currently available:

- **Valorant Crimson:** Crimson accents, midnight surfaces, and angular panel geometry.
- **Call of Duty Mobile Gold & Silver:** Gold and silver accents, gunmetal surfaces, and an alternative angular layout.

### Detailed Damage Profiles

Added a structured damage-profile system that records confirmed damage interactions.

Damage information can include:

- Total damage dealt or received.
- Number of recorded hits.
- Attacker and victim identity.
- Damage source and type.
- Affected hitbox regions.
- Damage source item information where available.
- Whether the recorded hit was lethal.

The information is used by the kill-cam damage report and encounter tracking systems.

### Regional Mob Target Preferences

Added configurable preferences that influence which player hitbox regions mobs prioritize when selecting a target.

This allows combat encounters to use more specific regional targeting rather than treating the player as one undifferentiated target.

---
## Improved

### Damage Processing

Reworked the damage-processing architecture into separate components:

- `DamageClassifier` identifies and categorizes incoming damage.
- `DamagePolicy` evaluates whether damage should be accepted and calculates applicable multipliers.
- `DamageRouter` coordinates custom hitbox-routed damage.
- `DamageTicket` represents an individual tracked damage operation.
- `DamageTracker` manages damage records and player damage profiles.

This separation makes the system easier to maintain and provides a more structured foundation for damage attribution.

### Player Hitbox System

Improved the handling of player hitbox entities and their relationship with their owners.

The system now uses dedicated regional hitboxes for:

- Head
- Torso
- Left arm
- Right arm
- Left leg
- Right leg

Hitbox positioning and dimensions are updated to account for player movement and pose changes.

### Kill-Cam

Redesigned the kill-cam interface around the shared tactical UI framework.

The screen now combines spectator controls, a damage report, responsive layout, and theme selection.

Existing spectator line-up behaviour is retained, including killer and teammate spectating options.

### Scoreboard and Kill Feed

Reworked the custom tab-list renderer and kill-banner renderer to use the tactical rendering framework.

The scoreboard now uses a more structured layout, groups players by team, and sorts players using their kill and death statistics.

Kill banners also use a consistent layout, improved animation timing, and theme-driven colors.

---
## Fixed and Stabilized

- Replaced the legacy hitbox registry with the newer damage-tracking architecture.
- Improved hitbox ownership resolution.
- Improved regional hitbox tracking.
- Improved mob targeting behaviour.
- Centralized damage classification and policy evaluation.
- Improved consistency between the tactical HUD components.

---
## Technical Notes

**Platform:** Minecraft 1.20.1  
**Mod loader:** Minecraft Forge  
**Development Java version:** Java 17

The damage system uses Caffeine-backed caches for tracking and profile management. Caffeine is bundled through Jar-in-Jar, so it is not intended to require a separate manual library installation.

The tactical theme selection currently lasts for the active client session and is not persisted between game launches.

---

**Thank you for using VickyEs Kill Counter.**

3.0.0-TOKI is an important step toward a more complete tactical combat experience. This release establishes a cleaner foundation for future improvements to combat feedback, damage intelligence, and the overall user interface.