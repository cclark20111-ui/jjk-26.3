# Jujutsu Kaisen SMP Mod  26.3 fabric

A mod that adds cursed techniques and weapons into mincraft

Requirements: 
- install on client and server
- install fabric api for 26.3

Versioning:
- Keep the version format `1.0.N-26.3`.
- Increase `N` by 1 whenever a new character is added or a major update is made.

## Cursed techniques

- **Kasumi Miwa (70 CE):** A sword-focused technique. Haste I is active while holding a sword and Weakness I while holding an axe. Sword Sweep hits nearby players, and Simple Domain counters nearby hostile attacks while draining cursed energy.
- **Shoko Ieiri (60 CE):** A healing technique with Reverse Cursed Technique, which heals the user, Mass Treatment, which heals nearby allies, and a passive regeneration effect.
- **Haruta Shigemo (40 CE):** A sword technique backed by stored miracles. Miracles can save Haruta from a player dealing a lethal hit. Trick Shot throws and returns the held sword, Interception deflects projectiles while a sword is held, and Sneak Attack rewards hitting an opponent from behind.
- **Hana Kurusu (60 CE):** Angelic Wings prevent fall damage from falls over four blocks. Technique Extinguishment suppresses an opponent's cursed technique on a successful empty-hand hit; Jacob's Ladder calls a bright beam down at the struck target, deals 8 true damage to entities in its 5-block radius, and suppresses player techniques.
- **Ranta Zenin (40 CE):** 20/20 Vision grants permanent Night Vision. **Paralyzing Gaze** immobilizes an opponent you keep in sight for up to 10 seconds. Moving or releasing ends it; every two seconds increases the Darkness and Blindness you receive for five seconds after release, while the target receives Weakness II for three seconds. It costs 20 CE and has a 20-second cooldown. **Consuming Glare** applies Slowness IV to a targeted player for four seconds and Darkness to you for three seconds. It then drains 2 CE per second for up to 10 seconds, unless you take damage. It costs 10 CE and has a 12-second cooldown.
- **Jiro Awasaka (45 CE):** **Inverse Threshold Toggle** turns the damage-inverting passive on or off (3-second cooldown, no CE). The damage scale is 1 to 1, 2 to 2, 3 to 8, 4 to 7, 5 to 6, 6 to 5, 7 to 4, 8 to 3, 9 to 2, and 10 to 1; damage from 11 through 20 or more is unchanged. **Stored Reverse Force** costs 30 CE and has a 17-second cooldown. It reduces the next damaging hit to half, stores the other half, and adds that stored damage to Jiro's next direct melee hit. The incoming hit still deals damage.
- **Iori Hazenoki (60 CE):** Blast Resistant reduces explosive damage by 85%, and Explosive Might increases knockback from Iori's hits by 10%. **Bodily Detonation** forms and detonates an explosive snowball, dealing 4 damage to nearby living entities within 5 blocks and 2.5 damage to Iori; it costs 10 CE and has a 4-second cooldown. **Explosive Suicide** applies Slowness III in a 7-block radius, then detonates after five seconds for 15 damage to entities in the area and Iori. Iori then gains Regeneration I and Absorption I. It costs 60 CE.
- **Ryu Ishigori (65 CE):** Below 5 CE, Ryu gains Strength I while cursed energy regenerates 10% more slowly; this ends when he has enough CE to use Granite Blast's first tier. **Granite Blast** charges while Slowness IV is active. Hold the ability key to charge and release it to fire. Hold for up to six seconds to reach the highest tier. CE is spent only when the shot fires; taking damage cancels the charge without spending CE. Tiers (damage/range/hold/CE/cooldown): 2/10 blocks/0s/5/1s, 4/20/1.5s/10/5s, 12/30/3s/15/8s, 16/40/4.5s/20/12s, and 18/50/6s/25/20s. **Granite Scatter** fires three consecutive 3-damage blasts, each with 20% extra knockback; it costs 30 CE and has a 10-second cooldown.

## Cursed tools

Each tool has a configurable **Cursed Tool Ability** key (default `R`), a separate cooldown, a custom pixel-art texture, and a custom handheld model. The keybind is listed under Controls. While holding a cursed tool in the main hand, its key takes priority over the technique's first ability key.

- **Playful Cloud:** 9 damage, 0.9 attack speed, 1,800 durability. Raw Power arms the next hit to deal 50% extra damage against armored or Resistance-protected targets; 8-second cooldown.
- **Split Soul Katana:** 8 damage, 1.6 attack speed, 1,400 durability. Soul Splitter adds damage that bypasses part of the target's armor and adds extra damage against heavy armor; 10-second cooldown.
- **Inverted Spear of Heaven:** 7 damage, 1.2 attack speed, 1,200 durability, 4-block melee reach. Technique Nullification disables a player's modded technique for 3 seconds on the next hit; 15-second cooldown.
- **Dragon-Bone:** 8 damage, 1.0 attack speed, 1,600 durability. Stores energy when its holder deals or receives damage. Kinetic Storage releases a stronger targeted strike when more energy has built up; 12-second cooldown.
- **Chain of a Thousand Miles:** 5 damage, 1.4 attack speed, 2,000 durability, 6-block melee reach. Infinite Extension pulls a targeted enemy toward the holder or pulls the holder toward a targeted block; 8-second cooldown.

The items appear in the Combat creative tab and can also be obtained with `/give @s jjk:playful_cloud`, `/give @s jjk:split_soul_katana`, `/give @s jjk:inverted_spear_of_heaven`, `/give @s jjk:dragon_bone`, or `/give @s jjk:chain_of_a_thousand_miles`.


