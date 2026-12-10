# Setting up Galaxios

The watch app alone brings notifications, calls and music. The iPhone app is optional and adds health data, workouts with maps, weather, calendar and widgets.

## What you get

| Works over Bluetooth | Does not work |
|---|---|
| Notifications from every iPhone app | Replying to messages (iOS only allows that on Apple Watch) |
| Calls: answer and talk on the watch | Starting a call from the watch |
| Music: track, play/pause, skip, volume | ECG, blood pressure, sleep stages and blood oxygen: Samsung keeps those to its own app |
| Camera remote, iPhone battery level and charging | Galaxy Wearable features, such as changing watch settings from the phone |
| Reconnecting by itself | |
| Steps, distance, floors, heart rate and sleep times, with the iPhone app | |
| Watch battery, steps and training widgets, with the iPhone app | |
| Workouts with GPS, maps, graphs, splits and records | Uploading to Strava by itself: export a workout as GPX and upload that |
| Weather, calendar and reminders on the watch, with the iPhone app | |
| Find the iPhone from the watch, and the watch from the iPhone | |
| Do Not Disturb on the watch following an iPhone Focus | The other way round: iOS lets no app change a Focus |
| Live view of the iPhone's camera | Opening the camera while the iPhone is locked: you tap a notification first |

Apps on the watch use the watch's own Wi-Fi or LTE for internet, not the iPhone's connection.

## 1. Set up the watch with your Android phone

Skip this if the watch already shows a watch face.

1. Set up the watch in Galaxy Wearable.
2. On the watch, connect to your Wi-Fi and sign in to your Google account.

Then **turn off Bluetooth on the Android phone**, and keep it off while you pair the iPhone. The watch can't be seen by the iPhone while it is connected to another phone. Don't press Reset or Disconnect in Galaxy Wearable: that can erase the watch.

## 2. Install the app on the watch

Download this project (**Code > Download ZIP** on GitHub) and unpack it. Put `Galaxios.apk` from the [releases page](https://github.com/sherifrahim/galaxios/releases/latest) in the same folder, or build it with `build.ps1`. The computer also needs `adb`, from Google's [platform-tools](https://developer.android.com/tools/releases/platform-tools) or Android Studio.

Open PowerShell in this folder and run:

```powershell
powershell -ExecutionPolicy Bypass -File .\install-watch.ps1
```

To update from version 1.1, run it again: in that version, opening Settings on the watch closes the app, so it can't update itself. From 1.2 on, updates are on the watch under **Settings > Software Update**.

It says what to tap on the watch, installs `Galaxios.apk`, allows Bluetooth, notifications and calls, and exempts the app from battery saving.

Then check Samsung's own list on the watch: **Settings > Battery > More battery settings > Sleeping apps**. Galaxios must not be in it.

## 3. Pair the iPhone

1. On the watch, in Galaxios: **Get Started**, then **Connect**, then **Start Pairing**. Wait for "Ready to Pair".
2. On the iPhone: **Settings > Bluetooth**, tap **Galaxios**, then **Pair**. Allow notifications if it asks.
3. Tap the **ⓘ** next to Galaxios and turn on **Share System Notifications**.
4. For calls, Galaxios should say **Connected** in that Bluetooth list. If it says Not Connected, tap it.

Test it with the iPhone locked: send yourself a message, then have someone call you.

## 4. Record health data

On the watch, in Galaxios: **Health**, then turn on **Record health**. It records from then on; it can't read what Samsung Health stored earlier. The data stays on the watch for up to 30 days, until the iPhone app collects it.

For workouts, open the **Workout** app on the watch, pick one and press start. Outdoor ones wait for GPS first. They work without the iPhone nearby and move over when it's back.

## 5. The iPhone app (optional)

It shows the watch's battery, status and health data, and your workouts with maps and graphs. It saves steps, distance, floors, heart rate, sleep and workouts to Apple Health, and has widgets for the Home Screen and Lock Screen.

### Install it the first time

You need a Windows PC for this, once.

1. Install [Impactor](https://github.com/claration/impactor/releases) (`Impactor-windows-x86_64-setup.exe`), a free and open-source app. It also needs iTunes, for Apple's drivers.
2. Connect the iPhone with a cable, unlock it and tap **Trust**.
3. In Impactor, sign in with your Apple ID and open `Galaxios.ipa`. **Tick Auto Refresh**, leave the other options as they are, and install it. If it says an **Application Group** is not available, click **OK**, go back and install again: the second try works.
4. On the iPhone, turn on **Settings > Privacy & Security > Developer Mode** and restart when asked. Then allow your Apple ID under **Settings > General > VPN & Device Management**.

With a free Apple ID, Apple lets an app run for 7 days. Auto Refresh renews it when the iPhone is connected to the PC and Impactor is running. Your data stays either way. You can have 3 such apps at a time.

### Update it without the PC

[SideStore](https://sidestore.io) installs and renews apps on the iPhone itself. It counts as one of the 3 apps. **This way is new here and not tried out yet.**

**Apple removed LocalDevVPN from the App Store in December 2026.** If you had it before, you can still download it again from your purchases. Without it, SideStore can't install or renew anything, so use Impactor for now.

1. On the iPhone, open **LocalDevVPN** and tap **Connect**. It only connects the iPhone to itself; SideStore needs it, and Wi-Fi, whenever it installs something.
2. Download SideStore's `.ipa` from [sidestore.io](https://sidestore.io) and install it with Impactor, like Galaxios above. Impactor also gives it the pairing file it needs.
3. Allow it under **VPN & Device Management**, open it and sign in with the **same Apple ID** as in Impactor. That way it updates the Galaxios you have, and your data stays. If it asks to replace the signing certificate, it has to, and Impactor can't renew your apps from then on.
4. In **My Apps**, tap the number of days next to SideStore to renew it once.
5. Under **Sources**, add `https://raw.githubusercontent.com/sherifrahim/galaxios/main/apps.json`, then install Galaxios from there.

New versions then show up in SideStore, and it renews both apps before the 7 days are over. If **Apple Health** stops working afterwards, install Galaxios once more with Impactor: SideStore doesn't ask Apple for Health by itself, but should keep it once Impactor has.

### Set it up

1. Open Galaxios, allow Bluetooth, and turn on **Apple Health** at the bottom.
2. Add the widget: hold the Home Screen, tap **Edit > Add Widget** and search for Galaxios.
3. In the **Watch** tab, turn on what you want on the watch: **Weather** and **Calendar and Reminders**. Allow notifications there too, for Find iPhone and the battery and goal alerts. Your daily step goal is there as well, and shows on the watch. Weather sends your location, rounded to about a kilometre, to Open-Meteo.com.
4. To silence the watch with the iPhone: **Settings > Focus**, pick a Focus, **Add Filter > Galaxios**. To find the watch, say "Find my watch with Galaxios" to Siri, or add the control in Control Centre (iOS 18 and newer).

Don't swipe the app away in the app switcher: iOS then stops it from updating in the background until you open it again.

Your iPhone counts steps too. Apple Health doesn't add the two together: to prefer the watch, put Galaxios first in **Health > Steps > Data Sources & Access > Edit**.

## Using the watch with your Android phone too

On the watch, in Galaxios, tap **Switch to Android**. The iPhone stays connected but goes quiet: no notifications, Galaxios call screens or music from it. **Switch to iPhone** brings them back at once, without pairing. The Galaxios tile has the same button.

The Android phone connects through Galaxy Wearable as usual. The switch doesn't turn that connection on or off.

## On the watch

- **Tiles:** swipe left from the watch face and add Activity, Today, Now Playing, Rest Timer or iPhone.
- **Watch face:** steps, heart rate, the iPhone's battery, the weather and the next event can be shown on faces with room for them.
- **The iPhone's battery:** at the top of Galaxios, on the iPhone tile and on the watch face, with a bolt while it charges. The watch asks the iPhone app whether it is charging when you open Galaxios or the tile. Without the iPhone app it can only tell from the level going up, so the bolt comes a few minutes late.
- **Quiet an app:** Galaxios > **Settings > Notifications > Apps**. An app is listed once it has sent something.

## Battery

The watch and the iPhone talk about 8 times a second when there is nothing to send, instead of the usual 33, and more often only for the camera picture. The watch's processor sleeps between messages, and during a workout too: the sensors collect by themselves and hand over what they have when you look, at every kilometre, or when their memory is full. The iPhone app is only woken when the watch has something new, at most every two minutes for health data.

## If something goes wrong

- **The iPhone doesn't list Galaxios:** check that the Android phone's Bluetooth is off and the watch says "Ready to Pair". Turn the iPhone's Bluetooth off and on. If it still isn't there, install the free **nRF Connect** app on the iPhone, scan, and connect to Galaxios once from there.
- **Connected, but no notifications:** turn on Share System Notifications (step 3.3).
- **Pairing fails or loops:** forget Galaxios on the iPhone and the iPhone on the watch, then pair again.
- **Calls don't ring on the watch:** see step 3.4.
- **Stops after a while:** check Sleeping apps again (step 2).
- **A crossed-out phone on the watch face:** that is the Android phone the watch was set up with, not the iPhone. In the watch's **Settings**, under **Advanced > Status indicators**, choose the option that slides them in and out: they then show for a moment only. This goes for the charging and Do Not Disturb icons too.
- **Anything else:** with the watch still connected to this PC, save a log and read it before sharing it, because it can contain notification text:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" logcat -d -s MainActivity WatchBridgeService BleAdvertiser ConnStateMachine BleConnectionManager WatchCalls AndroidRuntime > log.txt
```

## Updating the watch app

On the watch: **Galaxios > Settings > Updates**. It downloads the newest release over Wi-Fi and asks you to confirm. Or put the new `Galaxios.apk` in the folder and run `install-watch.ps1` again. The pairing is kept both ways.

An app you built yourself is signed with your own key, so a release can't be installed over it. Build again to update.
