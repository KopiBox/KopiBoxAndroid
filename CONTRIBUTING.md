# Contributing to KopiBox Pocket Edition

Thank you for your interest in contributing to **KopiBox Pocket Edition** (`KopiBoxAndroid`)! Whether you are fixing a bug, improving mobile controls, adding new blocks, or refining performance, your contributions are welcome.

---

## 📋 Table of Contents

- [Code of Conduct](#-code-of-conduct)
- [Development Setup](#-development-setup)
- [Project Architecture](#-project-architecture)
- [How to Contribute](#-how-to-contribute)
- [Coding Guidelines](#-coding-guidelines)
- [Testing & Verification](#-testing--verification)
- [License](#-license)

---

## 🤝 Code of Conduct

Please be respectful, constructive, and welcoming to all contributors. Keep discussions focused on improving the project and helping fellow developers.

---

## 🛠️ Development Setup

Before making changes, make sure your local environment matches the project requirements:

1. **Prerequisites:**
   - **JDK 17** or newer (required for Gradle `9.9.4`)
   - **Android Studio** or Android SDK Command-Line Tools
   - An Android device (with USB Debugging enabled) or an Android Emulator

2. **Fork & Clone:**
   ```bash
   git clone https://github.com/KopiBox/KopiBoxAndroid
   cd KopiBoxAndroid
   ```
   *(If contributing from a fork, replace `KopiBox` with your GitHub username and add `https://github.com/KopiBox/KopiBoxAndroid` as your `upstream` remote.)*

3. **Configure Android SDK:**
   Create or update `local.properties` in the root directory to point to your Android SDK:
   ```properties
   sdk.dir=/path/to/your/Android/Sdk
   ```

4. **Verify the Build:**
   ```bash
   ./gradlew assembleDebug
   ```

---

## 🏗️ Project Architecture

When adding features or fixing bugs, place your code in the appropriate module and package:

- **`android/`**: Android-specific launcher, `AndroidManifest.xml`, resources, and native integrations (such as `AndroidHaptics`).
- **`assets/`**: Game textures (blocks, player sprites, UI, custom bitmap fonts) and `.ogg` sound effects.
- **`core/src/main/java/dev/kopibox/pocket/`**: Cross-platform game logic and rendering:
  - `audio/` — Sound loading and playback (`SoundManager`).
  - `client/` — Particle effects (`ParticleSystem`) and client-side player saves.
  - `controls/` — On-screen touch HUD and input handling (`Hud`).
  - `graphics/` — Camera, custom `BitmapFont` rendering, and main `Renderer`.
  - `ui/` — Screens and overlays (`NewWorldScreen`, `LoadWorldScreen`, `DeathScreen`, `InventoryMenu`, `Hotbar`, `HealthBar`, `Chat`, `PauseMenu`, `SettingsMenu`).
  - `util/` — Logging utilities and platform-agnostic interfaces (e.g., haptics).
  - `world/` — World generation, block definitions (`BlockType`), game modes (`GameMode`), player physics, and serialization (`WorldStore`).

> **Tip:** Keep platform-specific Android APIs inside `android/` and expose them to `core/` via interfaces in `dev.kopibox.pocket.util`.

---

## 🚀 How to Contribute

### Reporting Bugs
- Check [existing issues](https://github.com/KopiBox/KopiBoxAndroid/issues) first to avoid duplicates.
- Include your **Android version**, **device model or emulator specs**, steps to reproduce the issue, and any relevant logcat output.

### Suggesting Enhancements
- Open an issue on [KopiBoxAndroid](https://github.com/KopiBox/KopiBoxAndroid) describing the feature, how it fits mobile gameplay (touch controls, screen sizes, performance), and how it aligns with the desktop edition ([KopiBox](https://github.com/KopiBox/KopiBox)).

### Submitting Pull Requests
1. **Create a new branch** from `main`:
   ```bash
   git checkout main
   git pull origin main
   git checkout -b feat/your-feature-name
   ```
   *(Use prefixes like `feat/`, `fix/`, `perf/`, `refactor/`, or `docs/`.)*
2. **Make your changes** cleanly and atomically.
3. **Test on Android** (device or emulator) to verify touch responsiveness, UI scaling, and world saving/loading.
4. **Commit your changes** with clear, descriptive commit messages:
   ```bash
   git commit -m "feat: add torch block type and light rendering"
   ```
5. **Push your branch** and open a [Pull Request](https://github.com/KopiBox/KopiBoxAndroid/pulls) targeting the `main` branch. Include screenshots or screen recordings for any UI, rendering, or gameplay changes.

---

## 📐 Coding Guidelines

- **Language:** Write new code in **Java** (matching the existing codebase) unless Kotlin is specifically needed.
- **Mobile Performance:** Avoid allocating objects inside the main render/update loop (`render()`, `update()`) to prevent garbage collection stutter on mobile devices.
- **Asset Formats:** Use `.png` for textures/sprites and `.ogg` for sound effects inside `assets/`.
- **Backward Compatibility:** If modifying world serialization (`WorldStore`), ensure existing saved worlds do not crash when loaded.

---

## 🧪 Testing & Verification

Before opening a Pull Request against `main`, please verify:
- [ ] `./gradlew assembleDebug` completes without errors or new warnings.
- [ ] On-screen touch controls (`Hud`) work properly across different screen aspect ratios.
- [ ] Creating, saving, and reloading a world (`WorldStore`) works as expected.
- [ ] Audio (`SoundManager`) and haptics (`AndroidHaptics`) behave normally without crashes.

---

## 📄 License

By contributing to **KopiBox Pocket Edition**, you agree that your contributions will be licensed under the **GNU General Public License v3.0 (GPLv3)**, matching the project's [LICENSE](LICENSE).
