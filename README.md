# Airtel Xstream Liquid Glass TV Box

Turn an Airtel Xstream Android TV box into a clean, soft minimal
**liquid glass** smart TV on your own Wi-Fi, without a recharge: a new
launcher, a Hello welcome screen, a mouse cursor, Digital Wellbeing,
Data Usage, an exact virtual remote with a live screen on your phone,
and the Play Store.

> Tested box: **VIP7220SIAI / Xstream4_AR, Android 12, 2GB RAM**.
> Steps may differ slightly on other models.
> Reference video (Play Store without a recharge): https://youtu.be/YrA9uTGsAv0

![Theme](https://img.shields.io/badge/theme-soft%20minimal%20liquid%20glass-blue)

## Download the setup app (APK)

**[Download matcher.apk](https://raw.githack.com/mohittt-vermaa/airtel-extreme-launcher/main/dist/download.html)** - tap the button on that page, install the APK on your phone, open it, and follow the visual setup steps. It finds your TV on Wi-Fi and runs the full setup automatically.

The APK is also stored in [`dist/`](dist/) as `matcher.apk.b64` (base64, because this repo is pushed through a text-only API) with its SHA-256 in `dist/matcher.apk.sha256`.

## Screenshots

![Liquid glass home](screenshots/01-home.svg)

12 reference images: [screenshots gallery](screenshots/README.md)

## What you get

| Feature | What it does |
|---|---|
| **Liquid glass launcher** | Matcher launcher (third-party, from its official release) - glass dock, clock/Wi-Fi pills, wallpaper shuffle |
| **HomeOverride app** (code in this repo) | Sends the Home button to the new launcher instead of the vendor launcher; Hello welcome, mouse mode, Digital Wellbeing, Data Usage |
| **Hello screen** | On TV on/wake, a "hello" writing video with blinking "Press any button to continue"; any button opens Home |
| **Mouse mode** | D-pad moves the cursor; **hold to keep moving (speed increases)**, **scroll at the edges**, OK = click, Back = close |
| **Digital Wellbeing** | Phone-style: donut chart, weekly graph, app list, app timers, bedtime |
| **Data Usage** (separate page) | Today / 7 days / 30 days / lifetime data, free storage |
| **Virtual remote (web)** | Exact Airtel remote layout in the phone browser, with a typing box |
| **Phone app** | Liquid glass app: **live TV screen** on top, exact remote below, every button works |
| **Auto setup script** | Full setup in one command once ADB is available |

## Read this first (honest limits)

- This is for **a box you own**. If the box is the provider's property,
  get permission first; terms/warranty may be affected.
- **This is not a recharge bypass.** Paid channels do not become free.
  The box simply runs as an Android TV on your Wi-Fi: YouTube, Play Store, apps.
- Do **not delete or disable** the vendor app/OTA, do **not factory reset**
  (there may be a signal-lock trap), and do not root or flash firmware.
- Brightness and real volume belong to the TV: box volume maxes at 15,
  and a brightness slider has no effect over HDMI. The box LED cannot be
  turned off in software (use tape). The box does not report remote battery %.
- At boot, the vendor home screen may flash for a second, then Hello/launcher appears.
- ADB stays open on your home network: **never** port-forward it on the router.

---

## Step 1 - Connect the box to Wi-Fi

1. Connect the box to the TV over HDMI and turn it on.
2. If a recharge screen appears, do not worry: go to Settings and join
   your home Wi-Fi under **Network / Wi-Fi**.
3. Note the box IP: Settings → Network, or your router's connected devices.
   (The IP can change with DHCP. The virtual remote server finds the box
   by itself and identity-checks it, so it never connects to a Fire Stick by mistake.)

## Step 2 - Use the Play Store without a recharge

Play Store needs **internet and a Google account**, not a recharge:

1. Connect Wi-Fi (Step 1).
2. Open **Play Store** from the launcher dock. If it does not open from the
   vendor home screen, put it in the dock after the new launcher is set up
   (Step 4), or run from a computer:
   `adb shell monkey -p com.android.vending -c android.intent.category.LAUNCHER 1`
3. Sign in with your Google account and install/update apps.
4. If Play Store gets stuck: Settings → Apps → Google Play Store → Clear cache.
   If it still gets stuck, clear the Play Services cache too and restart the box.
5. Reference video: https://youtu.be/YrA9uTGsAv0

## Step 3 - Get ADB access (activate it)

Keep the computer/phone and the box on the same Wi-Fi. Two ways:

**Option A - Developer options (try this first)**
Settings → Device Preferences → About → press OK on Build 7 times →
Developer options → turn on USB debugging / ADB.

**Option B - Termux (this is what worked on the tested box)**
If Developer options are hidden in the vendor settings:

1. Install **Termux** on the box (from Play Store, or sideload the APK via Downloader/USB).
2. Run this command in Termux:
   ```
   am broadcast -a oem.intent.action.DEVELOPER_ENABLE --ez toggle_value true
   ```
3. Install platform-tools (adb) on a computer, then:
   ```
   adb connect <box-IP>:5555
   ```
4. An **Allow** popup appears on the TV: press Allow with the remote.
   (Tick "Always allow" so it does not ask again and again.)
5. Check:
   ```
   adb shell getprop ro.product.device
   ```
   `VIP7220SIAI` means it is the right box.

## Step 4 - Auto setup (one command)

Download/clone the repo, build the APKs, then run the script:

```bash
git clone https://github.com/mohittt-vermaa/airtel-extreme-launcher.git
cd airtel-extreme-launcher
bash scripts/build-apks.sh          # dist/homeoverride.apk + dist/tv-remote.apk
```

The Matcher launcher is not in this repo (it is third-party). Download its
APK from its **official GitHub release** and put it in the `apks/` folder.
If you want Key Mapper (mouse on/off from the remote's YouTube button),
put its APK in `apks/` too.

```bash
python3 scripts/auto-setup.py --box <box-IP> --dry-run   # preview what will happen
python3 scripts/auto-setup.py --box <box-IP>             # real setup
python3 scripts/auto-setup.py --box <box-IP> --wallpapers ~/Pictures/wallpapers
```

The script does this by itself: identity-checks the box (it will not set up
a Fire Stick by mistake) → installs the apps → grants usage/overlay
permissions → battery whitelist → enables accessibility (keeping existing
services) → sets the home activity → sends wallpapers → opens the launcher
and verifies it.

**To do it by hand, use the same order:**
1. Install Matcher and arrange the dock (YouTube, NetMirror, Play Store, Termux, Settings).
   Use the **Frosted** glass style at **~85-90%** opacity (lower and the text
   behind shows through, making menus unreadable), select a wallpaper folder,
   and turn on the 15-minute shuffle.
2. Install HomeOverride:
   `adb install -r dist/homeoverride.apk`
3. Grant permissions:
   ```
   adb shell appops set com.mohit.homeoverride GET_USAGE_STATS allow
   adb shell appops set com.mohit.homeoverride SYSTEM_ALERT_WINDOW allow
   adb shell dumpsys deviceidle whitelist +com.mohit.homeoverride
   adb shell dumpsys deviceidle whitelist +com.gathin.tvhome
   ```
4. Enable accessibility (keep Key Mapper's service too, if you use it):
   ```
   adb shell settings put secure enabled_accessibility_services io.github.sds100.keymapper/.system.accessibility.MyAccessibilityService:com.mohit.homeoverride/.HomeService
   adb shell settings put secure accessibility_enabled 1
   ```
   Key Mapper's exact service name changes by version. The auto-setup script
   asks the device for the right name, so the script is the better option.
5. Set Home:
   `adb shell cmd package set-home-activity --user 0 com.gathin.tvhome/.MainActivity`
6. Press **Home** on the TV and test: the new launcher should appear.

> ⚠️ **Never force-stop HomeOverride.** Reinstalling or force-stopping it
> turns its accessibility service off and the vendor launcher comes back.
> After every install, check accessibility again (or rerun the script).

## Step 5 - Run the virtual remote + phone app

Run the virtual remote server on an always-on computer/server at home
(box, phone, and server all on the same Wi-Fi):

```bash
BOX_IP=<box-IP> python3 virtual-remote/server.py
# If adb is elsewhere: ADB_PATH=/path/to/adb BOX_IP=<box-IP> python3 virtual-remote/server.py
```

- **Phone browser:** open `http://<server-IP>:8765` - exact remote,
  typing box, mouse on/off, everything. **Hold** D-pad/VOL/CH for repeat/hold.
- **Phone app:** install `dist/tv-remote.apk` on your phone, enter the server
  IP at the top, and press Save. The **live TV screen** appears on top
  (tap = OK) with the exact remote below, in the same liquid glass theme as the TV.
  (Hardware-overlay screens such as the Hello video may capture as blank:
  that is an Android limit, not an app bug.)

## Step 6 - Use the mouse

1. Press **Mouse On/Off** in the virtual remote / phone app (or open the Mouse app on the TV).
2. Move the cursor with the D-pad. **Hold the button and the cursor keeps
   moving, with increasing speed.** Move the cursor to an edge and keep
   holding that direction: **the page scrolls**.
3. **OK** = click, **Back** = mouse off.
4. For mouse on/off from the physical remote's YouTube button, record that
   button once in Key Mapper and set its action to open MouseActivity.

## How it is built (architecture)

```
TV box (Android 12)
├─ Matcher launcher ............ glass home, dock, wallpaper shuffle
├─ HomeOverride (homeoverride/)  accessibility service:
│   ├─ Home redirect ........... opens Matcher when the vendor home appears
│   ├─ HelloActivity ........... hello video on wake/boot, any key = home
│   ├─ Mouse mode .............. cursor overlay + hold-move + edge scroll + click
│   ├─ Digital Wellbeing ....... usage stats, donut, weekly graph, timers, bedtime
│   └─ Data Usage .............. today/7d/30d/lifetime from NetworkStats
└─ ADB (Wi-Fi, port 5555)
        ▲
Home server/computer
└─ virtual-remote/server.py .... box identity check, buttons, hold, typing,
                                 live screen (/api/screen) - port 8765
        ▲
Phone
├─ Browser ..................... exact remote page
└─ phone-app/ (TV Remote) ...... live screen + exact remote, liquid glass
```

- **How hold works:** before, every tap was one `input keyevent`
  (down+up at once), so the cursor never kept moving on hold. Now the phone
  sends pointerdown/pointerup → the server broadcasts to HomeOverride →
  the same mover runs as for a physical remote hold
  (acceleration + edge scroll). With the mouse off, the server runs keyevent
  repeat so navigation/volume/channel hold also works.
  If a stop is missed, a watchdog ends the hold.
- **Hello video:** put your own video at `homeoverride/assets/hello.mp4`
  (no video is in the repo, for copyright reasons). Without a video, Hello
  goes straight to Home.
- **Build:** `scripts/build-apks.sh` (needs JDK 17 + Android SDK 34).
  Pushing to GitHub makes Actions build the APKs and provide them as artifacts.

## Troubleshooting

| Problem | Fix |
|---|---|
| The vendor launcher keeps opening | HomeOverride accessibility turned off (reinstall/force-stop). Rerun auto-setup. Never force-stop it |
| The old wallpaper keeps coming back / wallpaper disappears | Grant the launcher storage permission again, reselect the wallpaper folder, keep glass opacity at 85-90% |
| Text shows through behind menus/settings and is unreadable | Glass opacity is too low: use Frosted style at 85-90% |
| Mouse does not keep moving on hold; no scroll | Old virtual remote: install the new server + new HomeOverride and refresh the phone page |
| Virtual remote says "connected" but buttons do not work on the TV | The server had connected to a Fire Stick by mistake. The new server identity-checks the box and shows the box IP in its status |
| Box shows offline | Check box power/Wi-Fi. If the IP changed, the server finds it by itself; wait a little |
| Play Store does not open | Check Wi-Fi + Google sign-in, clear Play Store/Services cache, open it from the dock |
| Volume is low | Box max is 15: raise the TV volume with the TV remote; that is the real power |
| Bluetooth speaker does not connect | Put the speaker in pairing mode, then connect from Settings → Bluetooth |

## Honest limits

- On Android 12 this is frosted glass, not Apple-style live refraction.
- Core apps cannot be made fully uninstall-proof without device-owner/root:
  anyone can remove them from Settings. A battery whitelist is set so the
  system does not stop them.
- Lifetime data comes from Android's retained history: a factory reset zeroes it.
- The phone app works through the server; if the server is off, the app/remote
  is off. The live screen is about 1 frame/sec, not smooth like video.

## License

This repo's own code is under the MIT license. Get Matcher, Key Mapper, and
other third-party apps from their own licenses/releases; they are not
re-uploaded here. Wallpaper photos are not in the repo; use your own photos.

## Latest updates (1 Jan 2027)
- Mouse scroll fixed: real accessibility scroll action, Brave long pages scroll on hold-Down at the bottom edge (live tested).
- Display Ratio app (Auto / Manual 88-100%): shrinks the picture if the TV cuts the edges. Best fix is still TV Menu > Picture > Picture Size > Screen Fit.
- Digital Wellbeing, Data Usage and Display Ratio show in the launcher library (leanback entries).
- Hello welcome screen appears instantly on wake (pre-launched while the screen is off, poster frame first).
- Launcher glass: Frosted Tonal at 90% opacity stays readable. Do not import a partial Matcher config - it resets appearance to defaults.
