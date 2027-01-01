# Car Home

> **Unofficial test version with Android Auto and Apple CarPlay buttons.** This is a changed copy of [Car Home by mrtanmaypandey](https://github.com/mrtanmaypandey/car-home), not the official app, and it hasn't been tested on many displays yet.
>
> **[⬇ Download CarHome-test.apk](https://github.com/vsrichaitanya/best-car-home/raw/download/CarHome-test.apk)** on the display and open it to install. Uninstall the official Car Home first, which erases its settings. Fuel Log figures don't show in this version. The Releases, website and setup guide linked below are for the official app.

A free, fast home screen for aftermarket Android car displays. It is about 120 KB and made for slow displays with little memory. No ads, no accounts, no tracking.

**Website: [carhome.bytanmay.com](https://carhome.bytanmay.com)**, with step-by-step setup, a check for your display, and tips for making a slow one faster.

![Car Home](docs/home.png)

- Fuel left, consumption and monthly cost, with the optional Fuel Log app
- Speed while driving, with an optional warning above a limit you choose: a red alert for one minute and two beeps, through the car's speakers
- One tap to your maps app, Work and Home
- One music panel that controls whichever app is playing, and a big Mute button
- With the optional apps Open Headunit and DiPlay: buttons for Android Auto and Apple CarPlay, and a simple layout with every app in one tile
- Air quality and weather, with alerts for fog, rain, snow, ice and storms
- Four buttons you can point at any app: hold one to change it
- Your car's shape and colour, or your own picture
- Six themes, each light by day and dark by night: Classic, Midnight, Mono, Sport, Sunset and Aurora
- A picture of the car when the display starts, which greets you by name and blinks its headlights
- An optional spoken welcome when the car starts

Car Home works by itself. If you also want fuel figures on it, install **[Fuel Log](https://github.com/mrtanmaypandey/fuel-log)**, a separate app. Without it, Car Home shows a clock and the distance you have driven.

| Without Fuel Log | Upright displays |
|---|---|
| ![Without Fuel Log](docs/no-fuel-log.png) | ![Upright](docs/upright.png) |

Pictures are drawn from the app's own code with sample data.

## Install

You need a car display that runs Android 8.0 or newer. The layout adjusts to wide and upright screens of any size. This is not an Android Auto or CarPlay app, but it can open one: see [Android Auto](#android-auto) and [Apple CarPlay](#apple-carplay).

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
- **Mute doesn't stop the FM radio or AUX:** on many displays those don't go through Android, so no app can mute them. The mute button on the steering wheel usually does.
- **Go back to the old home screen:** uninstall Car Home.
- **Something else:** open an [issue](https://github.com/mrtanmaypandey/car-home/issues) with your display's Android version and screen size.

## Simple layout

Used when Open Headunit or DiPlay is installed. **Settings**, **Layout** switches between Simple and Full.

![Simple layout](docs/simple.png)

- **Time or speed**, with air quality and weather under it.
- **Android Auto** and **Apple CarPlay**, side by side. Under each name it says "Connect to phone", "Connecting" or "Connected".
- **Music**, with Mute as its last button. It turns red while muted. The big button in the middle shows an arrow while music plays and bars while it is paused.
- **Map**, the full height of the screen. Without a phone it says "Connect to phone". With one, it shows the next turn, or else the road and area you are in. If location is off, it says so, and a tap opens the setting.
- **All your apps** in one tile. Swipe left for more. The ones you use most come first; Settings, **Order of apps** changes that to Recent or A to Z. To hide an app, hold it. Settings, **Hide apps** shows the hidden ones, and a tap brings one back. Only apps opened from Car Home are counted.

The place on the map comes from the display's own location, because neither app passes on the phone's. Its name needs internet and the display's place service; without them you see the coordinates.

## Start-up picture

When the display starts, the car appears with a greeting, its headlights blink, the screen goes dark, and Car Home shows. It takes five seconds, and a tap skips it. While the display still shows its own logo, the car waits. If Android Auto comes in between, it begins again afterwards. It also shows when the display wakes up after the car was off for ten seconds or more. It doesn't show while driving.

**If it doesn't show when the car starts:** try it under Settings, **Start-up picture**, **Try it**. If that page says **Android Auto covers it**, tap it and allow **Display over other apps** for Car Home.

![Start-up picture](docs/start.jpg)

Settings, **Start-up picture** has your name, a switch to turn it off, and **Try it**. The name stays on the display.

## Themes

Choose one under **Settings**, **Theme**. It applies to both layouts, and each has colours for the day and for the night. Warnings stay red.

![Themes](docs/themes.png)

## Android Auto

Car Home can't run Android Auto itself. **[Open Headunit](https://github.com/andreknieriem/open-headunit)**, a separate app by another developer, can. When it is installed, Car Home uses the [simple layout](#simple-layout).

- **Tap Android Auto** to connect the phone, or to go back to it. **Hold** to disconnect.
- **When the display starts**, Car Home shows first, also if the phone is already there. Open Headunit needs its screen for a moment to connect, so Android Auto may show for a second or two before Car Home comes back. It then keeps running behind Car Home, with its music, until you tap it. This is for the first three minutes, or until you open something. To let Android Auto stay in front instead, turn off **Car Home first** in Settings.
- The **song** and artist come from whatever plays on the phone, such as Spotify. Choosing another playlist is done in Android Auto.
- **Mute** also pauses the phone's music, and starts it again afterwards. The mute button on the steering wheel does the same if the display passes it on to Android.
- **One sound at a time:** when any app on the display starts playing a video or music (YouTube, Hotstar, Netflix, a game with music), or you open the car's own radio from Car Home, the phone's music pauses after two or three seconds. It stays paused while you are in that app, also when you pause the video. When you go back to Car Home and the video has stopped, the music goes on. Some apps don't tell Android that they play; those are noticed by their sound, which can take a few seconds longer, and need to be opened from Car Home. If your phone doesn't send song names, you may have to press play yourself afterwards. The radio plays on behind Car Home, so there the music stays paused until you press play, and that stops the radio on displays that allow it. If you start the phone's music while a video plays, the video pauses instead. This needs the permission for song names. Spoken directions still come through. Settings, **One sound at a time** turns it off.
- The **Map** button opens Android Auto while the phone is connected. **Hold** it for the display's own maps app. While the phone is navigating, it shows the next turn, the road and the arrival time.
- Prefer the car picture, fuel and parking? Choose **Full** under Settings, **Layout**. Android Auto then has a small button beside Mute.
- **Work**, **Home**, **Fuel station** and **Parking** still open in the display's own maps app, because Android Auto can't be given a destination.

To set it up, while parked:

1. Install Open Headunit from its [releases on GitHub](https://github.com/andreknieriem/open-headunit/releases). Its Play Store version can't share directions.
2. Open it and connect the phone once.
3. For directions, open its Settings, Advanced, Navigation, **Share navigation with apps**, and choose Car Home.
4. For song names, open its Settings, Advanced, Audio, turn on **AA now playing on media session**, and tap **Save**. This also keeps the Play and Pause button right when you pause on the phone.
5. Keep its **Use as Car Launcher** off, so that the Home button opens Car Home.
6. If its own menu covers Car Home when the display starts, open its Settings, Auto-start, **Start on boot**, and choose **Wait in the background**.
7. If Car Home's Settings say **Allow** beside **Car Home first**, tap that and allow it. Android 10 and 11 need this permission, called "Display over other apps", before an app may come to the front by itself.

The same steps are in Car Home's Settings under Android Auto. Directions from the phone work with Android Auto only.

**If Android Auto's sound is sometimes missing or doesn't follow the car's volume:** in Open Headunit's Settings, Advanced, Audio, turn on **Static Audio Focus** and leave **Separate Audio Streams** off, then tap **Save**. Also check on the phone that music isn't playing to a Bluetooth device instead.

## Apple CarPlay

Car Home can't run CarPlay itself either. **[DiPlay](https://github.com/shihabal3amri/DiPlay)**, a separate app by another developer, can on some displays. Tap **Apple CarPlay** to open it, or to get it from its [releases on GitHub](https://github.com/shihabal3amri/DiPlay/releases).

- DiPlay is an early test version made for BYD cars. Other displays may work, but its developer doesn't support them. It is not certified by Apple.
- Set it up in DiPlay itself, while parked. Use Android Auto or CarPlay, not both at once.
- Car Home knows that an iPhone is connected, and which song plays, only if **Song names** is allowed in its Settings.
- The next turn on the iPhone doesn't show on the Map button. Tap it to open CarPlay.

## Privacy

Everything stays on the display, except that your position is sent to Open-Meteo, rounded to about 1 km, to get the weather, and in the simple layout to the display's own place service, to get the name of the road. See [PRIVACY.md](PRIVACY.md).

## Build it yourself

You need the Android SDK (platform 36) and JDK 21.

- `./build.sh` makes a test version without Gradle, and `./gradlew assembleRelease` an unsigned release.
- `./test.sh` checks the rules.
- `./preview.sh` draws the screen at 15 display sizes without a device.

To show figures from Fuel Log in your own build, sign both apps with the same key.

## Credits

Weather and air quality data by [Open-Meteo.com](https://open-meteo.com/), licence CC BY 4.0.

Android Auto and its logo are trademarks of Google LLC. Apple and CarPlay are trademarks of Apple Inc. This app is not made or approved by Google or Apple. Logo outline from [Simple Icons](https://simpleicons.org/).

Speed and distance come from GPS and fuel figures are estimates. Trust your car's own instruments, and don't use the display while driving.

## ☕ Support the Developer

If you find Car Home helpful, consider supporting its continued development:

[![Buy Me A Tea](https://img.shields.io/badge/Support-Buy%20Me%20A%20Tea-ffd500?style=for-the-badge&logoColor=black)](https://buymeatea.in/bytanmay)

## Licence

[MIT](LICENSE)
