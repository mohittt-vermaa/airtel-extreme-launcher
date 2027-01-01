#!/usr/bin/env python3
"""
Auto Setup - full TV box setup in one command once ADB access is available.

Usage:
  python3 scripts/auto-setup.py --box 192.168.1.10
  python3 scripts/auto-setup.py --box 192.168.1.10 --dry-run
  python3 scripts/auto-setup.py --box 192.168.1.10 --wallpapers ~/Pictures/wallpapers

You need first (see the README):
  - Box and computer on the same Wi-Fi, ADB on for the box (you may need to press Allow)
  - dist/homeoverride.apk  (built by scripts/build-apks.sh)
  - Optional in apks/: matcher*.apk (from the official release), keymapper*.apk

What the script does:
  1. Identifies the box (model check - it will not set up a Fire Stick by mistake)
  2. Installs HomeOverride (+ Matcher/Key Mapper if they are in apks/)
  3. Grants usage-stats + overlay permission and the battery whitelist
  4. Enables accessibility (without removing existing services) - the Home button
     goes to the new launcher instead of the vendor launcher
  5. Sets Matcher as the home activity and sends the wallpaper folder
  6. Opens the launcher and verifies it

What it does NOT do: delete/disable the vendor app/OTA, factory reset, root, firmware.
"""
import argparse, hashlib, os, subprocess, sys

MATCHER_SHA256 = "896d7e420e71e736883b99517d965dca63645343ce579a395b3e55d9ade9e0cf"  # v1.3.6
KNOWN_DEVICES = {"VIP7220SIAI"}
KNOWN_MODELS = {"Xstream4_AR"}
HOME_PKG = "com.mohit.homeoverride"
HOME_SVC = "com.mohit.homeoverride/.HomeService"
MATCHER_PKG = "com.gathin.tvhome"

args = None

def run(cmd, check=False):
    print("  $", " ".join(cmd))
    if args.dry_run:
        return subprocess.CompletedProcess(cmd, 0, "", "")
    r = subprocess.run(cmd, capture_output=True, text=True, timeout=120)
    if r.stdout.strip():
        print("   ", r.stdout.strip().splitlines()[-1][:160])
    if check and r.returncode != 0:
        print("FAIL:", r.stderr.strip()[:300]); sys.exit(1)
    return r

def adb(*a, check=False):
    return run([args.adb, "-s", f"{args.box}:5555", *a], check=check)

def shell(cmd, check=False):
    return adb("shell", cmd, check=check)

def find_apk(patterns):
    for d in ("apks", "dist", "."):
        if os.path.isdir(d):
            for f in sorted(os.listdir(d)):
                if f.lower().endswith(".apk") and any(p in f.lower() for p in patterns):
                    return os.path.join(d, f)
    return None

def main():
    global args
    p = argparse.ArgumentParser(description="Airtel Xstream box auto setup (after ADB)")
    p.add_argument("--box", required=True, help="Box IP, for example 192.168.1.10")
    p.add_argument("--adb", default="adb", help="Path to adb (default: adb)")
    p.add_argument("--wallpapers", help="Wallpaper photos folder (optional)")
    p.add_argument("--dry-run", action="store_true", help="Only show the commands, do not run them")
    p.add_argument("--yes", action="store_true", help="Continue even if the model is different")
    args = p.parse_args()

    print("== 1. Connect to the box + identify it ==")
    run([args.adb, "connect", f"{args.box}:5555"])
    dev = shell("getprop ro.product.device").stdout.strip()
    model = shell("getprop ro.product.model").stdout.strip()
    print(f"   Device: {dev}  Model: {model}")
    if not args.dry_run and dev not in KNOWN_DEVICES and model not in KNOWN_MODELS:
        print("   WARNING: this does not look like the tested Airtel box (VIP7220SIAI).")
        print("   A Fire Stick at home may also have ADB open - do not set up the wrong device.")
        if not args.yes:
            print("   If this is the right box, run again with --yes."); sys.exit(1)

    print("== 2. Install apps ==")
    home_apk = find_apk(["homeoverride"])
    if not home_apk:
        print("   dist/homeoverride.apk not found - first run: bash scripts/build-apks.sh"); sys.exit(1)
    adb("install", "-r", home_apk, check=True)
    matcher = find_apk(["matcher"])
    if matcher:
        h = hashlib.sha256(open(matcher, "rb").read()).hexdigest()
        print(f"   Matcher APK: {matcher} sha256 {'OK (v1.3.6)' if h == MATCHER_SHA256 else 'different version/hash - check that it came from the official release'}")
        adb("install", "-r", matcher)
    else:
        print("   Matcher APK is not in apks/ - get it from the official release and put it in apks/,")
        print("   otherwise HomeOverride will send Home to the old launcher.")
    keymapper = find_apk(["keymapper"])
    if keymapper:
        adb("install", "-r", keymapper)

    print("== 3. Permissions + battery whitelist ==")
    shell(f"appops set {HOME_PKG} GET_USAGE_STATS allow")
    shell(f"appops set {HOME_PKG} SYSTEM_ALERT_WINDOW allow")
    for pkg in (HOME_PKG, MATCHER_PKG, "io.github.sds100.keymapper"):
        shell(f"dumpsys deviceidle whitelist +{pkg}")

    print("== 4. Accessibility ON (keeping existing services) ==")
    cur = shell("settings get secure enabled_accessibility_services").stdout.strip()
    services = [s for s in cur.split(":") if s and s != "null"]
    # Ask the device for Key Mapper's exact service name (it changes by version)
    q = shell("cmd package query-services --components -a android.accessibilityservice.AccessibilityService").stdout
    for line in q.splitlines():
        line = line.strip()
        if line.startswith("io.github.sds100.keymapper/") and line not in services:
            services.append(line)
    if HOME_SVC not in services:
        services.append(HOME_SVC)
    shell("settings put secure enabled_accessibility_services " + ":".join(services))
    shell("settings put secure accessibility_enabled 1")
    print("   Services:", ":".join(services))

    print("== 5. Home activity + wallpaper ==")
    shell(f"cmd package set-home-activity --user 0 {MATCHER_PKG}/.MainActivity")
    if args.wallpapers and os.path.isdir(args.wallpapers):
        shell("mkdir -p /sdcard/Pictures/Wallpapers")
        adb("push", args.wallpapers + "/.", "/sdcard/Pictures/Wallpapers/")
        print("   Wallpapers sent - select the folder in launcher settings (15 min shuffle).")

    print("== 6. Open the launcher + verify ==")
    shell(f"monkey -p {MATCHER_PKG} -c android.intent.category.LAUNCHER 1")
    focus = shell("dumpsys window | grep mCurrentFocus").stdout.strip()
    print("   Focus:", focus[:140])
    print("""
Done! Now do this:
  1. Press Home on the TV - the new launcher should appear, not the vendor one.
  2. Run the virtual remote:  python3 virtual-remote/server.py
     Open it in the phone browser:  http://<computer-IP>:8765
  3. Or install the phone app (dist/tv-remote.apk) and enter the server IP -
     you get the live TV screen + exact remote on your phone.
  4. Mouse: use Mouse On/Off on the remote, then hold the D-pad - the cursor
     keeps moving and the page scrolls at the edges. OK = click, Back = mouse off.
Remember: never force-stop HomeOverride, and after reinstalling it, check
accessibility again (otherwise the vendor launcher comes back).
""")

if __name__ == "__main__":
    main()
