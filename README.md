# Reefmaw Leviathan

Reefmaw is an original 65-block-long aquatic boss for Minecraft Java 1.20.1 and Forge. Version 0.4 adds persistent coastal encounters, a stronger swimming wave, forward-only mouth shots, and a localized storm when damaged.

## Run the mod in IntelliJ

Open the folder containing `build.gradle`, select JDK 17 as the Gradle JVM, reload the project, and run the Gradle task `runClient`. On Windows you can also run `.\gradlew.bat runClient` from the project root.

## Find and fight Reefmaw

- Explore an Overworld beach in a non-Peaceful world. The first suitable loaded coast in a 10,000 × 10,000-block region gets one natural Reefmaw offshore. The region is remembered in the world save, and defeating it does not create another natural spawn there. Manual summons remain available.
- For a repeatable test, stand over open ocean and summon it at water level with `/summon reefmaw:reefmaw ~45 ~ ~`. Use a wide ocean so the head and tail have room to turn.
- Watch from Creative to see the underwater patrol, surface passes, and tail sweep. Reefmaw stays offshore during water movement. A forced land summon will still travel back to water.
- Switch to Survival to trigger the encounter. At distances up to 50 blocks from its mouth, it turns its head and body into firing position. Get behind its head to see it interrupt the shot and turn first. Solid cover still blocks a shot. The water ball deals 6 base damage.
- Try an empty hand, then a sword. Sword hits reduce its 40 HP (20 hearts) and trigger a short local burst of sea spray, thunder, and visual lightning. A player kill pays 30 XP points using vanilla orb splitting and drops one netherite ingot.

## Build the TLauncher mod JAR

Run the Gradle tasks `build renameJar`. Install `build/libs/reefmaw-0.4.0.jar` in the matching Forge 1.20.1 profile's `mods` folder. Use the same mod version on the client and server.

## Where to edit

- `ReefmawEntity.java` handles swimming, player targeting, and the attack windup.
- `ReefmawCoasts.java` persists regional spawns, and `ReefmawStorm.java` handles local encounter effects.
- `WaterBallEntity.java` handles the moving projectile, collision, and damage.
- `ReefmawPart.java` sends damage from each body hitbox to the parent creature.
- `ReefmawMesh.java` poses the exported parts on the client.
- `src/main/resources/data/reefmaw/loot_tables/entities/reefmaw.json` defines the item drop.

The editable Blockbench model can be exported again using Python 3 from the project root:

```powershell
python tools/export_mesh.py path/to/reefmaw-leviathan.bbmodel
```

The converter expects the original Modded Entity group names, a single root group, cuboids, and one embedded PNG. The two poses, matching collision boxes, and the texture are already exported and included.
