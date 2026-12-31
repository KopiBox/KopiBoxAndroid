<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/img/title-dark.png">
    <source media="(prefers-color-scheme: light)" srcset=".github/img/title-light.png">
    <img alt="KopiBox Pocket Edition" src=".github/img/title-light.png" width="400">
  </picture>

  <p><strong>A 2D sandbox survival and building game for Android, ported from KopiBox.</strong></p>

  <p>
    <img src="https://img.shields.io/badge/Platform-Android-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Platform: Android" />
    <img src="https://img.shields.io/badge/Framework-libGDX-E12838?style=flat-square" alt="Framework: libGDX" />
    <img src="https://img.shields.io/badge/Language-Java-ED8B00?style=flat-square&logo=openjdk&logoColor=white" alt="Language: Java" />
    <img src="https://img.shields.io/badge/Gradle-9.9.4-02303A?style=flat-square&logo=gradle&logoColor=white" alt="Gradle: 9.9.4" />
    <img src="https://img.shields.io/badge/License-GPLv3-blue.svg?style=flat-square" alt="License: GPL v3" />
  </p>
</div>

---

## 📖 About

**KopiBox Pocket Edition** (`KopiBoxAndroid`) brings the block-building, mining, and exploration gameplay of the original **KopiBox** to Android devices. Built with **Java** and **libGDX**, it has been adapted for mobile play with on-screen touch HUD controls, native haptic feedback, and persistent world saving.

---

## ✨ Features

* **🌍 World Management:** Create new worlds with customizable settings or load existing saves (`NewWorldScreen`, `LoadWorldScreen`, `WorldStore`).
* **⛏️ Mining & Building:** Interact with 14 distinct block types including Dirt, Grass, Stone, Cobblestone, Wood Logs, Planks, Leaves, Sand, Gravel, Bedrock, and Coal, Iron, Gold, and Diamond Ores (`BlockType`).
* **🎮 Game Modes & Player Progression:** Switch between game modes (`GameMode`), manage your health bar (`HealthBar`, `DeathScreen`), and store items in your hotbar and full inventory (`Hotbar`, `Inventory`, `InventoryMenu`).
* **📱 Mobile-First Controls & Feedback:**
  * On-screen touch controls and HUD (`Hud`).
  * Native Android vibration/haptics support when interacting with blocks (`AndroidHaptics`).
  * `sensorLandscape`, keep-screen-awake wakelock, and a pixel-art launcher icon derived from the game's own sprites.
  * Automatic world/player save every 30 seconds, in addition to saving on pause and exit.
* **✨ Visuals & Audio:**
  * Custom bitmap font rendering (`BitmapFont`) and animated player sprites (`idle`, `walk1`, `walk2`, `interact`).
  * Dynamic particle effects for block breaking and world interactions (`ParticleSystem`).
  * Sound effects for breaking, placing, jumping, and taking damage (`SoundManager`).
* **💬 In-Game UI & Chat:** Built-in chat overlay (`Chat`) with native text input, slash commands (`/help`, `/gamemode`, `/give`, `/tp`, `/clearinventory`, `/op`, `/deop`, `/stop`), pause menu (`PauseMenu`), and settings configuration (`SettingsMenu`).
* **🌐 LAN Multiplayer:** Host a world from the pause menu or join a desktop KopiBox server from the title screen, with live block, player, and chat sync (`LanServer`, `LanClient`, `LanProtocol`, `JoinLanScreen`).

---

## 🛠️ Tech Stack & Architecture

* **Engine / Framework:** [libGDX](https://libgdx.com) (Multi-module `core` and `android` architecture)
* **Language:** Java (with Kotlin source directories supported)
* **Build System:** Gradle (`9.9.4`)

### Project Structure

```text
KopiBoxAndroid/
├── .github/img/          # README & repository branding assets
├── android/              # Android-specific launcher, manifest, resources & haptics
├── assets/               # Game textures (blocks, player, UI, fonts) & OGG sound effects
└── core/                 # Cross-platform game logic, rendering, UI, audio & world serialization
    └── src/main/java/dev/kopibox/pocket/
        ├── audio/        # Sound loading and playback manager
        ├── client/       # Particle system and client-side player saves
        ├── controls/     # Touch HUD and input handling
        ├── graphics/     # Camera, custom BitmapFont, and main Renderer
        ├── net/          # LAN protocol and client networking
        ├── server/       # Host-authoritative LAN server, commands & operator store
        ├── ui/           # Menus, screens, inventory, hotbar, health bar & chat
        ├── util/         # Logging and platform haptic interfaces
        └── world/        # World generation, block definitions, player physics & data persistence
```

---

## 🚀 Getting Started

### Prerequisites

* **JDK 17** or newer (compatible with Gradle 9.9.4)
* **Android Studio** (or Android SDK Command-Line Tools) with an Android SDK installed
* An Android device (with USB Debugging enabled) or an Android Emulator

### Building & Running

1. **Clone the repository:**
   ```bash
   git clone https://github.com/KopiBox/KopiBoxAndroid
   cd KopiBoxAndroid
   ```

2. **Configure your Android SDK path:**
   Ensure `local.properties` in the root directory points to your Android SDK location:
   ```properties
   sdk.dir=/path/to/your/Android/Sdk
   ```

3. **Build the Debug APK:**
   * **Linux / macOS:**
     ```bash
     ./gradlew assembleDebug
     ```
   * **Windows:**
     ```cmd
     gradlew.bat assembleDebug
     ```
   The generated APK will be located at `android/build/outputs/apk/debug/android-debug.apk`.

4. **Install directly onto a connected device:**
   ```bash
   ./gradlew installDebug
   ```

---

## 🔗 Related Projects

* **[KopiBox](https://github.com/KopiBox/KopiBox)** — The original desktop edition of KopiBox.

---

## 📄 License

This project is licensed under the **GNU General Public License v3.0** — see the [LICENSE](LICENSE) file for details.
