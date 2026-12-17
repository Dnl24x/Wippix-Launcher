<div align="center">
  <img src="Icon%20(1)-Photoroom.png" alt="Wippix Launcher" width="112" />

  <h1>Wippix Launcher</h1>

  <p>
    <strong>An iOS 27 Liquid Glass–inspired Android launcher built natively with Kotlin &amp; Jetpack Compose.</strong>
  </p>

  <p>
    <a href="https://github.com/Dnl24x/Wippix-Launcher/releases/latest">
      <img src="https://img.shields.io/github/v/release/Dnl24x/Wippix-Launcher?style=for-the-badge&color=0A84FF&label=Latest%20Build" alt="Latest Build" />
    </a>
    <a href="https://github.com/Dnl24x/Wippix-Launcher/actions/workflows/build-apk.yml">
      <img src="https://img.shields.io/github/actions/workflow/status/Dnl24x/Wippix-Launcher/build-apk.yml?style=for-the-badge&label=Auto%20Build" alt="Build Status" />
    </a>
    <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-34C759?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin & Jetpack Compose" />
  </p>

  <p>
    <a href="#what-it-is">About</a> •
    <a href="#highlights">Highlights</a> •
    <a href="#live-test">Live Test</a> •
    <a href="#privacy">Privacy</a>
  </p>
</div>

## What It Is

**Wippix Launcher** brings the feel of **iOS 27 Liquid Glass** to Android — focused on fluid motion, customizable glass surfaces, a redesigned Lock Screen with a stretched tall clock, a system-wide Dynamic Island, and smooth everyday speed without root or bloat.

Every push to `main` automatically builds and publishes a fresh test APK so new features and fixes can be tested live right away.

## Highlights

- **iOS 27 Liquid Glass System** — Translucent glass panels, dual specular rims, Light / Dark / System themes, and **Liquid Glass morphing sliders** that spring into a refracting droplet as you drag.
- **Lock Screen Studio & Stretched Glass Clock** — Long-press the Lock Screen for the horizontal card switcher and **Font & Color** editor. Drag the bottom-right handle to stretch the uniform-stroke tall clock up to `2.55x`, switch between 5 fonts, pick adaptive or custom colors, and toggle **Glass** vs. **Solid** numerals.
- **StandBy OLED Charging & Charging Burst** — Plugging in triggers a glowing green Liquid Glass charging ring burst and a pure-black OLED **StandBy Charging Screen** with a giant stretched clock and live battery arc.
- **Dynamic Island Everywhere** — Interactive top pill for live media, timers, notifications, and live charging status across Wippix and (optionally) over other apps via the Wippix Accessibility Overlay, with width, height, and front-camera alignment controls.
- **Home Screen & Perspective Motion** — Tilt-driven wallpaper & icon parallax, interactive Weather & Calendar widgets, Android AppWidget support, customizable Dock, folders, **Default / Dark / Clear / Tinted** icon styles, Spotlight search, and clean **App Library**.
- **Control Centre & Setup Wizard** — Swipe down from the top-right for brightness, volume, Focus, flashlight, and media controls. Includes a guided Setup Wizard with live glass & parallax sliders and Discord role integration.
- **Time Machine & Crash Guard** — Built-in **Software Update & Time Machine** tracks published builds and versions, paired with **Crash Guard Diagnostics** inside Settings.

## Live Test

This repo is actively updated with live test builds. To try the latest build on your phone, grab **`Wippix-Launcher.apk`** from [**Releases**](https://github.com/Dnl24x/Wippix-Launcher/releases/latest) (built automatically by GitHub Actions on every push to `main`). Future test updates show up directly inside **Wippix Settings → Software Update & Time Machine**.

## Privacy

All notification, media, weather, and layout data stays **100% on your device**. Every permission is optional and only unlocks its matching feature:

| Permission | What It Unlocks |
| :--- | :--- |
| **Notification Access** | Live unread badges, Lock Screen notifications, and Dynamic Island media/alerts |
| **Accessibility Overlay** | Keeps Dynamic Island and top-right Control Centre swipe active above other apps |
| **Location** | Local city temperature and forecast in Weather widgets |
| **Camera** | Quick flashlight toggle from Control Centre & Lock Screen |
| **Write System Settings** | Live screen brightness slider in Control Centre |
| **Do Not Disturb Access** | Focus / Do Not Disturb toggle in Control Centre |

<div align="center">
  <sub>Built by <a href="https://github.com/Dnl24x">Daniel (Dnl24x)</a> · Part of the Wippix ecosystem alongside <a href="https://github.com/Dnl24x/WippixDesktop">Wippix Desktop</a></sub>
</div>
