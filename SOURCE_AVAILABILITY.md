# Source availability

This repository is source-available. It is not a complete open-source Android project.

## Included

- The editable custom Java code in `java_src/`.
- Compile stubs required by that custom code.
- The rebuild script in `scripts/build.sh`.

## Not included

- The original base APK.
- Decompiled contents of the base APK.
- A complete Android Studio or Gradle project.
- Signing keys.

## Rebuilding

`scripts/build.sh` documents the tools and process used to rebuild the APK. It requires the excluded base APK and decoded base files, so this repository alone cannot produce an APK.

## Legal status

No open-source license is granted by this repository. The files are published for inspection and personal experimentation. Do not redistribute code, assets, or APKs unless you have the necessary rights.
