# Quest Settings Patcher (Vector module)
Unhides Home and Travel Mode in Settings. Hides Meta AI section if toggle is disabled.

## Requirements
* Rooted Meta Quest Headset ((Pre-September 24th 2026 firmware))
* Magisk w/ Zygisk: Yes
* LSPosed/Vector installed and active in Magisk

## How to use (first install)
1. If your Quest headset isn't rooted and it's on a supported firmware for rooting, do so with [Singularity](https://github.com/Lumince/singularity/releases/)
2. Open Magisk Manager and install the latest stable [Vector](https://github.com/JingMatrix/Vector/releases/) Magisk module
3. Check that Magisk shows `Zygisk: Yes` on the main page. If it does, reboot and go to step 5
4. If `Zygisk: Yes` isn't shown, go into Magisk settings and toggle Zygisk off then on. Then open Singularity → AIO Tweaks → Utils → Fix Magisk Zygisk → Apply
5. Root your device again and install `SettingsPatcher.apk`
6. Open Vector, enable Settings Patcher, and select the 3 apps it prompts you to scope
7. Open Settings Patcher, accept the Magisk root prompt, and press **Apply (restart apps)**

## Trouble finding target apps?
Tap on the module \
Press this \
<img width="70" height="52" alt="image" src="https://github.com/user-attachments/assets/ac4ebcfc-15e5-486c-a0fd-f6d4bdc05768" /> \
Then select this \
<img width="375" height="74" alt="image" src="https://github.com/user-attachments/assets/e895b82b-1292-40c4-a91d-7e34716a899d" />
## App UI
Settings Patcher has a side menu with three pages:
* **Overview**: what the module can patch in the installed Settings app (navigation list, Home page, Meta AI hide, Travel Mode) and the overall support status, plus your device build incremental.
* **Apps**: package, version code and version name for Settings and VR Shell.
* **Help**: setup steps, the logcat commands, and who to contact about an unsupported version.

**Apply (restart apps)** at the bottom restarts Settings and VR Shell together with a single root command (`am force-stop`). Magisk will prompt for root access the first time.

## Supported versions
The module does not use a list of version numbers. It finds the parts of Settings it patches by their *shape* (the route strings `/home`, `/voice_commands`, the readable `uri` field of the route enum, the `MMAControls` signature of the nav builder, and so on) instead of by Meta's obfuscated class names, so it keeps working on new Meta builds until Meta changes that code. The Overview page runs the same check on the installed Settings app and shows what it found.

Checked against the Settings APKs of these builds (you can check a new APK yourself with `tools/ShapeTest.java`, see the comment at its top):

| Settings | Navigation list | Home page | Meta AI hide | Travel Mode |
|---|---|---|---|---|
| v209 (676800983) | yes | yes | yes | yes |
| v204 – v207 | yes | yes | yes | yes |
| v85, v201, v203 | yes | no Home page in these versions | yes | yes |
| v83 | yes | no Home page in this version | no | yes |
| v81 | yes (readable-name hooks) | no Home page in this version | yes | yes |

The Overview page shows **Supported** when everything that exists in that build can be patched, **Partially supported** when the navigation list is found but Home, Meta AI hide or Travel Mode is not, and **Unsupported** when the navigation list itself isn't found. Travel Mode is checked by looking for the `project_dubai_opted_in` preference in Settings and Meta's `PreferencesManager.getInteger` call it relies on. Home and Meta AI hide are not applied on builds where the Overview page shows **Not found** for them. If you see one, open an issue with the `versionName` of `com.oculus.panelapp.settings` and the output of:

```
adb logcat -d -s SettingsPatcher:I | findstr "STRUCT-"
```

All of these were checked offline from the Settings APKs; v206 was also confirmed on a headset.

## Logging

```
adb logcat -s SettingsPatcher:* AndroidRuntime:E
```
