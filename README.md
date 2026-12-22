# Reefmaw Leviathan

A Forge 1.20.1 source project for a summonable, stationary version of the giant sea serpent. The original 65-block-long editable character was exported to a textured mesh included in the project.

## First launch on Windows

1. Install a 64-bit JDK 17. Check that PowerShell reports version 17 with `java -version`.
2. Extract the project. Open PowerShell in the directory that contains `gradlew.bat`.
3. Run `.\gradlew.bat runClient`. The first launch downloads the development dependencies.
4. Open a Creative test world with commands enabled. Choose open ocean and summon the creature at the waterline in front of you:

   ```mcfunction
   /summon reefmaw:reefmaw ~ ~ ~30
   ```

   Look toward positive Z to see it. The summon position is the center of the creature at its intended waterline. Remove test instances with `/kill @e[type=reefmaw:reefmaw]`.

## Build the mod JAR

Run `.\gradlew.bat build renameJar` and use `build/libs/reefmaw-0.1.0.jar`. Install that JAR in the `mods` folder of a Forge 1.20.1 profile, which needs the mod on the client and any server hosting it.

## Update the geometry

The project includes a pre-exported mesh and texture. To use a revised Blockbench file, run `python tools/export_mesh.py path/to/reefmaw-leviathan.bbmodel` from the project root. The converter expects the same Modded Entity format, one root group, cuboids, and one embedded PNG texture.

The preview entity has a small summon anchor and no gameplay AI. Swimming, attack animations, and multipart combat hitboxes are future work.
