# 3D buddies: Blender -> Unity -> Android launcher

The Kotlin app already contains the whole "brain" (moods, scheduler, relationships, rockets, gadgets, icons).
Unity is only the 3D *renderer*: every frame Kotlin sends the world state as JSON and Unity moves/poses the characters.

## 1. Generate the characters (Blender 3.6+ / 4.x)
    blender --background --python unity/Blender/make_buddies.py -- ./buddies_fbx
Creates 10 FBX files (6 starter + 4 store buddies). Each has: head with ears/nose/eyes/brows/mouth, torso, arms,
hands with 5 fingers x 3 bones, legs, shoes, hair style, and shape keys
`mouth_open, mouth_smile, mouth_frown, viseme_A/E/O/M, brow_angry, brow_sad, brow_up`.
(The script was written without running Blender; if it errors, send the message and it will be fixed.)

## 2. Unity project (2022 LTS or Unity 6)
1. Import the FBX files, Rig tab -> Animation Type: **Generic**.
2. Create a prefab per buddy: add `BuddyRig` (from Assets/Scripts), drag the SkinnedMeshRenderer into `body`.
   Optionally assign `rocketLauncherPrefab`, `gadgetPrefabs`, `shirtPalette`.
3. Scene: orthographic Camera, Clear Flags = Solid Color with alpha 0. Empty GameObject named **BuddyBridge** with
   `BuddyBridge` (assign camera + one entry per buddy id: naughty, genius, funny, cool, girl, adventure, foodie, shy, wise, diva).
4. Player Settings (Android): enable *Preserve framebuffer alpha* / 32-bit buffer so the background stays transparent.
5. File -> Build Settings -> Android -> **Export Project** -> use the generated `unityLibrary` module.

## 3. Add to the launcher
- `settings.gradle.kts`: `include(":unityLibrary")`; `app/build.gradle.kts`: `implementation(project(":unityLibrary"))`.
- In `LauncherActivity` (class names differ slightly between Unity versions, check the docs of yours):
```kotlin
private lateinit var unity: com.unity3d.player.UnityPlayer
override fun onCreate(...) {
    unity = com.unity3d.player.UnityPlayer(this)
    // put unity.view BELOW the Compose overlay, e.g. AndroidView({ unity.view }) as the first child of the root Box
    UnityBridge.sender = { json -> com.unity3d.player.UnityPlayer.UnitySendMessage("BuddyBridge", "OnState", json) }
}
override fun onResume() { super.onResume(); unity.resume() }
override fun onPause()  { unity.pause(); super.onPause() }   // render loop already stops in the ViewModel
```
When `UnityBridge.sender != null` the Kotlin Canvas stops drawing the buddies and keeps drawing rockets, particles,
speech bubbles and carried icons on top of the 3D view.

## Notes
- Procedural poses (walk, sit, sleep, dance, fall, aim, hide ...) are in `BuddyRig.Pose()`. Axis conversion from Blender can
  flip a sign; if a limb moves the wrong way, flip that sign (or `pitchSign`).
- Hands use per-finger curl presets (open, relaxed, fist, point, grip, thumbs-up) and an analytic two-bone IK
  (`SolveTwoBone`) used to reach for the user's finger and to hold the launcher/gadgets.
- Lip-sync uses `viseme` (0 closed, 1 slight, 2 A, 3 O, 4 E) sent from Android TTS character ranges.
