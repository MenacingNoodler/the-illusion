# Illusionary (Fabric, Minecraft 1.21.11)

**Status: not yet compiled or play-tested.** Run a build first; if it fails, send the error log back.

## Get the .jar
**GitHub (nothing to install):** create a repository, upload the contents of this folder
(including the hidden `.github` folder), open the **Actions** tab, wait for `build`,
then download `illusionary-jar`. If the upload skips `.github`, use "Add file > Create new file",
name it `.github/workflows/build.yml` and paste the file's contents.

**On your PC:** install JDK 21 and Gradle 9.2, then run `gradle build`. The jar is in `build/libs/`
(use the one without `-sources`).

## Install
Fabric Loader 0.18.1+ for 1.21.11, then put Fabric API (1.21.11) and this jar in `mods/`.
The server and every player both need it.

## Play
`/illusionary transform`, then `/illusionary` or **J** for the menu.
Keys (change in Options > Controls): R eye, G rupture, V puppets, B orbit, N dreamscape,
Y false reality, U dream state. Third-person view (F5) shows the aura best.

Admin (op): `/illusionary reload`, `/illusionary cooldown <ability> <seconds>`,
`/illusionary allow <ability> true|false`. Damage, sizes and limits: `config/illusionary.json`.

## How it differs from the design
- Puppets are real mobs with a custom model, texture and code-driven animations. The eye, shards
  and body are still built from vanilla block displays.
- Your own attacks pass through your puppets; monsters can hurt them. Re-summon to replace dead ones.
- The server and every player need the mod.
- The arena and floor are visual only: no collision, no world blocks changed.
- "Darkens" uses the Darkness effect on you.
- Puppet choices and cooldowns reset when the server restarts.
