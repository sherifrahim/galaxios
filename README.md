<p align="center"><img src="docs/icon.png" width="120" alt=""></p>
<h1 align="center">Galaxios</h1>
<p align="center"><b>Galaxy Watch, meet iPhone.</b><br>Use a Samsung Galaxy Watch 4 or newer with an iPhone. Free and open source.</p>
<p align="center"><img src="docs/hero.png" width="100%" alt="Galaxios on a Galaxy Watch and an iPhone: the connected iPhone, a run in progress, the daily summary and a route"></p>

Samsung's newer watches officially don't work with an iPhone. Galaxios is two apps that make them: one on the watch, which is enough for notifications, calls and music, and an optional one on the iPhone for everything else.

> **Not an official product.** Galaxios has nothing to do with Samsung or Apple. It isn't in any store: you install both apps yourself, from a computer. It has been used on a Galaxy Watch7. Other watches with Wear OS 4 or newer should work, but nobody has told us yet.

## What works

**With just the watch app**

- Notifications from every iPhone app, with the app's icon. Clear one on either side and it's gone on both.
- Calls: see who's calling, answer, and talk on the watch.
- Music: what's playing, play and pause, skip, volume.
- A shutter button for the iPhone's camera, and a rest timer.
- Choose which iPhone apps may reach your wrist.
- It reconnects by itself, and switches between an iPhone and an Android phone with one tap.

**With the iPhone app too**

- Steps, distance, floors, heart rate and sleep times, saved to Apple Health, with a daily step goal and trends.
- Workouts with GPS: maps, pace and heart rate graphs, splits, zones, records, and GPX export. In kilometres or miles.
- Weather, calendar and reminders on the watch.
- The iPhone's battery on the watch, and whether it is charging: in the app, on a tile and on the watch face.
- Find the iPhone from the watch, and the watch from the iPhone, also with Siri.
- See through the iPhone's camera on the watch.
- The watch goes quiet with your iPhone's Focus.
- Widgets for the watch's battery, your steps and your training, and a notification when the watch is low or full.
- Shortcuts for the watch's battery and today's steps, and an export of everything as GPX and CSV.

## What doesn't

- **Replying to messages.** iOS only allows that on an Apple Watch.
- **ECG, blood pressure, blood oxygen and sleep stages.** Samsung keeps those to its own app.
- **Changing the iPhone's Focus from the watch.** iOS lets no app do that.
- **Galaxy Wearable features**, such as installing watch faces from the phone.
- **Internet through the iPhone.** Apps on the watch use its own Wi-Fi or LTE.

## Install

**[SETUP.md](SETUP.md)** takes you through it. You need:

- a Galaxy Watch that has been set up once with any Android phone,
- a computer, for the first install,
- for the iPhone app, iOS 17 or newer and an Apple ID. A free one works, but Apple then lets the app run for 7 days at a time; SideStore renews it on the iPhone.

Both apps are on the [releases page](https://github.com/sherifrahim/galaxios/releases/latest).

## How it works

iOS offers notifications (ANCS) and media controls (AMS) to any Bluetooth device it is paired with, which is all the watch app needs. The iPhone app finds the same connection and talks with the watch over it, in the background.

## Your data

Galaxios has no account, server, ads or tracking. The watch and the iPhone talk directly to each other. These are the only things that go online:

- The watch gets the icon and name of an app it doesn't know yet from the App Store, and looks for updates here on GitHub.
- The iPhone gets the weather from [Open-Meteo](https://open-meteo.com), for your location rounded to about a kilometre, if you turn the weather on. The workout maps are Apple's.

## Build it yourself

- **Watch:** open the folder in Android Studio, or run `build.ps1` on Windows. Kotlin and Compose for Wear OS, in `app`.
- **iPhone:** `cd ios && xcodegen generate` and open the project in Xcode. SwiftUI, in `ios`. Without a Mac, `.github/workflows/ios.yml` builds and tests it on GitHub.

The code inside is still called `watchbridge`, and so are the app IDs: changing them would make everyone pair and install again.

## Thanks

Galaxios grew out of WatchBridge by [Raj Tiwari](https://github.com/rajtiwariee/watchbridge), who made the first connection to iOS's notifications, and the versions by [WasThatRudy](https://github.com/WasThatRudy/watchbridge), [Irwanripansyahh](https://github.com/Irwanripansyahh/watchbridge) and [Faizanabid1](https://github.com/Faizanabid1/OpenGalaxyWatch), who added calls, music, the camera remote, tiles and much more. Much of the code was written with Claude.

[MIT License](LICENSE). The watch app uses the [Inter](https://github.com/rsms/inter) typeface under the [SIL Open Font License](docs/licenses/Inter.txt). Galaxy Watch and Samsung are trademarks of Samsung Electronics. Apple, iPhone and Apple Watch are trademarks of Apple Inc. App icons belong to their owners and are only used to show which app a notification comes from; if yours shouldn't be here, open an issue.
