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
#### Major Bug Fixes
- Replaced legacy HitboxRegistry with a robust DamageTracker, DamageRouter, and DamagePolicy pipeline using Caffeine caching and deterministic UUID ticket generation.
- Enhanced MobTargetHitboxMixin and HitboxManager to support precise multi-region hitbox tracking, dynamic owner resolution, and weighted mob target preferences.
#### Experimentals
- Added a complete tactical UI framework with theme support (Valorant Crimson and COD Mobile Gold/Silver presets), featuring chamfered panels, responsive stat badges, and themed HUD overlays.
- Redesigned ClientEventHandlers, KillCamScreen, and custom tab list rendering to leverage the shared TacticalHudRenderer and TacticalUiRenderer classes.