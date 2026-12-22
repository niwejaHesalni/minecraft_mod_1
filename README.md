# Reefmaw Leviathan

Reefmaw is an original 65-block-long aquatic boss for Minecraft Java 1.20.1 and Forge. Version 0.2 adds swimming, animated body parts, and a ranged fight.

## Run the mod in IntelliJ

Open the folder containing `build.gradle`, select JDK 17 as the Gradle JVM, reload the project, and run the Gradle task `runClient`. On Windows you can also run `.\gradlew.bat runClient` from the project root.

## Fight Reefmaw

1. Create a test world with commands enabled. Use Easy, Normal, or Hard difficulty.
2. In Creative, stand near the surface of a deep ocean and summon Reefmaw 45 blocks to your east:

   ```mcfunction
   /summon reefmaw:reefmaw ~45 ~ ~
   ```

3. Switch to Survival to activate its player targeting. Reefmaw ignores Creative and Spectator players, other mobs, and teammates. It looks for eligible players within 100 blocks of its mouth. Watch for its roar and opening jaw before the shot.
4. The water ball is 5.5 blocks across and deals 6 damage (3 hearts before defensive reductions). It bursts on solid terrain or on a player hit. The splash deals no area damage.
5. Reefmaw has 40 health (20 hearts). The head and body share one health pool. A player kill drops one netherite ingot and 50 XP with normal mob loot rules. Use the boss bar to see its remaining health.

Reefmaw patrols water, rises toward the surface, and dives toward a submerged target. The head, jaw, dorsal fins, paddling limbs and tail animate. Spawn it manually while developing the encounter.

## Build the TLauncher mod JAR

Run the Gradle tasks `build renameJar`. Install `build/libs/reefmaw-0.2.0.jar` in the matching Forge 1.20.1 profile's `mods` folder. Use the same version on client and server in multiplayer.

## Where to edit

- `ReefmawEntity.java` handles swimming, player targeting, and the attack windup.
- `WaterBallEntity.java` handles the moving projectile, collision, and damage.
- `ReefmawPart.java` sends damage from each body hitbox to the parent creature.
- `ReefmawMesh.java` poses the exported parts on the client.
- `src/main/resources/data/reefmaw/loot_tables/entities/reefmaw.json` defines the item drop.

The editable Blockbench model can be exported again using Python 3 from the project root:

```powershell
python tools/export_mesh.py path/to/reefmaw-leviathan.bbmodel
```

The converter expects the original Modded Entity group names, a single root group, cuboids, and one embedded PNG. The resulting rigged mesh and texture are already included.
