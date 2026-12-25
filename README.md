# Car Home

> **Unofficial test version with Android Auto support.** This is a changed copy of [Car Home by mrtanmaypandey](https://github.com/mrtanmaypandey/car-home), not the official app, and it hasn't been tested on many displays yet.
>
> **[⬇ Download CarHome-test.apk](https://github.com/vsrichaitanya/best-car-home/raw/download/CarHome-test.apk)** on the display and open it to install. Uninstall the official Car Home first, which erases its settings. Fuel Log figures don't show in this version. The Releases, website and setup guide linked below are for the official app.

A free, fast home screen for aftermarket Android car displays. It is under 1 MB and made for slow displays with little memory. No ads, no accounts, no tracking.

**Website: [carhome.bytanmay.com](https://carhome.bytanmay.com)**, with step-by-step setup, a check for your display, and tips for making a slow one faster.

![Car Home](docs/home.png)

- Fuel left, consumption and monthly cost, with the optional Fuel Log app
- Speed while driving, with an optional warning above a limit you choose
- One tap to your maps app, Work and Home
- One music panel that controls whichever app is playing, and a big Mute button
- With the optional Open Headunit app: a button for Android Auto, and the next turn on the Map button
- Air quality and weather, with alerts for fog, rain, snow, ice and storms
- Four buttons you can point at any app: hold one to change it
- Your car's shape and colour, or your own picture
- Light by day and dark by night
- An optional welcome message when the car starts

Car Home works by itself. If you also want fuel figures on it, install **[Fuel Log](https://github.com/mrtanmaypandey/fuel-log)**, a separate app. Without it, Car Home shows a clock and the distance you have driven.

| Without Fuel Log | Upright displays |
|---|---|
| ![Without Fuel Log](docs/no-fuel-log.png) | ![Upright](docs/upright.png) |

Pictures are drawn from the app's own code with sample data.

## Install

You need a car display that runs Android 8.0 or newer. The layout adjusts to wide and upright screens of any size. This is not an Android Auto or CarPlay app, but it works with one: see [Android Auto](#android-auto).

Do this while parked. The [setup guide](https://carhome.bytanmay.com/setup) shows every way to install it, including USB, phone and computer. In short:

1. On the display, download the `.apk` file from [Releases](https://github.com/mrtanmaypandey/car-home/releases/latest), or copy it to a USB stick.
2. Open the file and allow installing from that source when asked.
3. Open Car Home. Its **Settings** page shows what to allow: location, song names, and using it as the home screen.

### If something doesn't work

- **"Song names" can't be switched on (Android 13 or newer):** open the display's Settings, then Apps, Car Home, the three-dot menu, and **Allow restricted settings**. Then try again.
- **The display has no page for notification access:** connect a computer with adb and run
  `adb shell cmd notification allow_listener carhome.launcher/app.carhome.launcher.MediaAccess`
- **The old home screen keeps coming back:** some displays hide the choice. Try Settings, Apps, Default apps, Home app. With adb:
  `adb shell cmd package set-home-activity carhome.launcher/app.carhome.launcher.HomeActivity`
- **Fuel figures don't show:** get Fuel Log from [its own project](https://github.com/mrtanmaypandey/fuel-log). Car Home can't read a copy from anywhere else.
- **Mute doesn't stop the FM radio or AUX:** on many displays those don't go through Android, so no app can mute them.
- **Go back to the old home screen:** uninstall Car Home.
- **Something else:** open an [issue](https://github.com/mrtanmaypandey/car-home/issues) with your display's Android version and screen size.

## Android Auto

Car Home can't run Android Auto itself. **[Open Headunit](https://github.com/andreknieriem/open-headunit)**, a separate app by another developer, can. When it is installed, Car Home uses a **simple layout**: the time or your speed, a large Android Auto button, the next turn, and the song on your phone.

- **Tap Android Auto** to connect the phone, or to go back to it. **Hold** to disconnect.
- The **song** and artist come from whatever plays on the phone, such as Spotify. Choosing another playlist is done in Android Auto.
- **Mute** also pauses the phone's music, and starts it again afterwards.
- The **Map** button opens Android Auto while the phone is connected. **Hold** it for the display's own maps app. It also shows the next turn, the road and the arrival time while the phone is navigating.
- Prefer the car picture, fuel and parking? Choose **Full** under Settings, **Layout**. Android Auto then has a small button beside Mute.
- **Work**, **Home**, **Fuel station** and **Parking** still open in the display's own maps app, because Android Auto can't be given a destination.

To set it up, while parked:

1. Install Open Headunit from its [releases on GitHub](https://github.com/andreknieriem/open-headunit/releases). Its Play Store version can't share directions.
2. Open it and connect the phone once.
3. For directions, open its Settings, Advanced, Navigation, **Share navigation with apps**, and choose Car Home.
4. For song names, open its Settings, Advanced, Audio, turn on **AA now playing on media session**, and tap **Save**. This also keeps the Play and Pause button right when you pause on the phone.
5. Keep its **Use as Car Launcher** off, so that the Home button opens Car Home.

The same steps are in Car Home's Settings under Android Auto. Open Headunit doesn't tell other apps about CarPlay, so the phone button and directions work with Android Auto only.

## Privacy

Everything stays on the display, except that your position, rounded to about 1 km, is sent to Open-Meteo to get the weather. See [PRIVACY.md](PRIVACY.md).

## Build it yourself

You need the Android SDK (platform 36) and JDK 21.

- `./build.sh` makes a test version without Gradle, and `./gradlew assembleRelease` an unsigned release.
- `./test.sh` checks the rules.
- `./preview.sh` draws the screen at 15 display sizes without a device.

To show figures from Fuel Log in your own build, sign both apps with the same key.

## Credits

Weather and air quality data by [Open-Meteo.com](https://open-meteo.com/), licence CC BY 4.0.

Android Auto and its logo are trademarks of Google LLC. This app is not made or approved by Google. Logo outline from [Simple Icons](https://simpleicons.org/).

Speed and distance come from GPS and fuel figures are estimates. Trust your car's own instruments, and don't use the display while driving.

## ☕ Support the Developer

If you find Car Home helpful, consider supporting its continued development:

[![Buy Me A Tea](https://img.shields.io/badge/Support-Buy%20Me%20A%20Tea-ffd500?style=for-the-badge&logoColor=black)](https://buymeatea.in/bytanmay)

## Licence

[MIT](LICENSE)
