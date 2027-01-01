import subprocess, socket, threading, json, os, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
ADB=os.environ.get("ADB_PATH","adb")
ENV=dict(os.environ)
BOX=os.environ.get("BOX_IP","192.168.1.10")  # BOX_IP=<box-IP> python3 server.py
# Only the Airtel box is accepted. Another device at home (such as a Fire Stick)
# may also have ADB open - without an identity check the server connects to it,
# shows "Box connected", but the buttons go to the wrong device.
AIRTEL_DEVICES={"VIP7220SIAI"}
AIRTEL_MODELS={"Xstream4_AR"}
verified=False
lock=threading.Lock()
finding=False
def adb(*a,timeout=8,ip=None):
    return subprocess.run([ADB,"-s",(ip or BOX)+":5555",*a],capture_output=True,text=True,timeout=timeout,env=ENV)
def is_airtel(ip):
    try:
        subprocess.run([ADB,"connect",ip+":5555"],capture_output=True,text=True,timeout=5,env=ENV)
        r=adb("shell","getprop ro.product.device; getprop ro.product.model",timeout=5,ip=ip)
        vals=[v.strip() for v in r.stdout.splitlines() if v.strip()]
        return any(v in AIRTEL_DEVICES or v in AIRTEL_MODELS for v in vals)
    except Exception:
        return False
def find_box():
    global BOX,verified
    prefix=BOX.rsplit(".",1)[0]
    for ip in [BOX]+[f"{prefix}.{i}" for i in range(2,255) if f"{prefix}.{i}"!=BOX]:
        try:
            s=socket.create_connection((ip,5555),0.25); s.close()
        except Exception:
            continue
        if is_airtel(ip):
            BOX=ip; verified=True; return ip
        # Another ADB device (Fire Stick) - disconnect it, do not stay connected
        try: subprocess.run([ADB,"disconnect",ip+":5555"],capture_output=True,text=True,timeout=5,env=ENV)
        except Exception: pass
    verified=False
    return None
def find_bg():
    global finding
    if finding: return
    finding=True
    def run():
        global finding
        try: find_box()
        finally: finding=False
    threading.Thread(target=run,daemon=True).start()
KEYS={"power":26,"up":19,"down":20,"left":21,"right":22,"ok":23,"back":4,"home":3,"menu":82,"volup":24,"voldown":25,"mute":164,"chup":166,"chdown":167,"play":85,"rew":89,"ff":90,"mic":84,"settings":176,"info":165,"guide":172,"del":67,"enter":66,"search":84,"tv":26,"av":178,"live":172,"rec":173,"color":82,"num0":7,"num1":8,"num2":9,"num3":10,"num4":11,"num5":12,"num6":13,"num7":14,"num8":15,"num9":16}
APPS={"youtube":"com.google.android.youtube.tv","netflix":"com.netflix.ninja","prime":"com.amazon.amazonvideo.livingroom","hotstar":"in.startv.hotstar","playstore":"com.android.vending"}
HTML=open(os.path.join(os.path.dirname(__file__),"index.html")).read()
def do_action(act,d):
    # KEYCODE_SETTINGS (176) opens nothing from Matcher - open TvSettings directly
    if act=="settings": return adb("shell","am start -n com.android.tv.settings/.MainSettings")
    if act in KEYS: return adb("shell",f"input keyevent {KEYS[act]}")
    if act in APPS: return adb("shell",f"monkey -p {APPS[act]} -c android.intent.category.LAUNCHER 1")
    if act=="mouse": return adb("shell","am start -n com.mohit.homeoverride/.MouseActivity")
    if act=="text":
        t=d.get("text","").replace(" ","%s").replace("'","")
        return adb("shell",f"input text '{t}'")
    return None
# ---- Hold (holding a button on the phone) ----
# Before, every tap was one input keyevent (down+up at once): on hold, the cursor
# did not keep moving and the page did not scroll at the edges.
# Now the client sends pointerdown/pointerup:
#  - Mouse ON: broadcast the hold to HomeOverride -> the same mover as the physical remote
#    (speed increases) + edge scroll.
#  - Mouse OFF (broadcast result=0): the server runs keyevent repeat,
#    so D-pad navigation / volume / channel hold also works.
# The client sends a heartbeat every 2s during a hold (start again);
# no heartbeat = the hold stops by itself within 15s (safe even if a stop is missed).
DIRS={"up":19,"down":20,"left":21,"right":22}
REPEATABLE=set(DIRS)|{"volup","voldown","chup","chdown"}
holds={}
def mouse_broadcast(dir_,down):
    r=adb("shell",f"am broadcast -a com.mohit.homeoverride.MOUSE_HOLD --ei key {DIRS[dir_]} --ez down {'true' if down else 'false'}")
    return "result=1" in (r.stdout or "")
def repeat_thread(dir_,stop_evt):
    # First step immediately (tap), then repeat after a short pause - like a physical remote.
    delay=0.35
    while not stop_evt.is_set():
        h=holds.get(dir_)
        if not h or time.time()>h["expiry"]:
            holds.pop(dir_,None); return
        with lock:
            try: adb("shell",f"input keyevent {KEYS[dir_]}",timeout=5)
            except Exception: pass
        if stop_evt.wait(delay): return
        delay=0.12
def do_hold(dir_,phase):
    if dir_ not in REPEATABLE: return False
    if phase=="stop":
        h=holds.pop(dir_,None)
        if h: h["stop"].set()
        if dir_ in DIRS:
            try: mouse_broadcast(dir_,False)
            except Exception: pass
        return True
    # start / heartbeat
    h=holds.get(dir_)
    if h and time.time()>h["expiry"]:
        h["stop"].set(); holds.pop(dir_,None); h=None
    if h:
        h["expiry"]=time.time()+15
        if h["mode"]=="mouse":
            try:
                if mouse_broadcast(dir_,True):  # refresh the app watchdog; speed is not reset
                    return True
            except Exception:
                return True
            # Mouse turned off mid-hold - switch to repeat mode
            h["mode"]="repeat"
            threading.Thread(target=repeat_thread,args=(dir_,h["stop"]),daemon=True).start()
        return True
    if dir_ in DIRS:
        try:
            if mouse_broadcast(dir_,True):
                holds[dir_]={"mode":"mouse","stop":threading.Event(),"expiry":time.time()+15}
                return True
        except Exception:
            pass
    stop_evt=threading.Event()
    holds[dir_]={"mode":"repeat","stop":stop_evt,"expiry":time.time()+15}
    threading.Thread(target=repeat_thread,args=(dir_,stop_evt),daemon=True).start()
    return True

# ---- Auto setup (app sends the TV box IP, everything else happens here) ----
import re, glob
setup_state={"running":False,"done":False,"ok":False,"box":"","steps":[]}
def setup_step(name,ok,detail=""):
    setup_state["steps"].append({"name":name,"ok":bool(ok),"detail":str(detail)[:160]})
def find_apk(pats):
    dirs=[os.environ.get("APK_DIR",""),os.path.dirname(os.path.abspath(__file__)),
          "/DATA/Downloads",os.path.expanduser("~/workspace/tv-box"),
          os.path.expanduser("~/workspace/tv-box/homeoverride")]
    for d in dirs:
        if not d or not os.path.isdir(d): continue
        for f in sorted(glob.glob(os.path.join(d,"*.apk"))):
            if any(x in os.path.basename(f).lower() for x in pats): return f
    return None
def run_setup(ip):
    global BOX,verified
    setup_state.update({"running":True,"done":False,"ok":False,"box":ip,"steps":[]})
    try:
        subprocess.run([ADB,"connect",ip+":5555"],capture_output=True,text=True,timeout=10,env=ENV)
        r=adb("shell","getprop ro.product.device; getprop ro.product.model",timeout=8,ip=ip)
        vals=[v.strip() for v in r.stdout.splitlines() if v.strip()]
        ident=any(v in AIRTEL_DEVICES or v in AIRTEL_MODELS for v in vals)
        setup_step("Connected to your TV box",bool(vals)," ".join(vals) or "No answer - is ADB on? Press Allow on the TV")
        if not vals: return
        setup_step("Checked it is the Airtel box",ident," / ".join(vals))
        if not ident: return
        BOX=ip; verified=True
        for label,pats in [("Matcher launcher",["matcher-launcher","matcher"]),
                           ("Home helper (Hello, mouse, wellbeing)",["homeoverride"]),
                           ("Key Mapper (remote buttons)",["keymapper"])]:
            apk=find_apk(pats)
            if not apk:
                setup_step("Install "+label,False,"APK not found on the server"); continue
            r=subprocess.run([ADB,"-s",ip+":5555","install","-r",apk],capture_output=True,text=True,timeout=180,env=ENV)
            setup_step("Install "+label,"Success" in (r.stdout+r.stderr),(r.stdout+r.stderr).strip().splitlines()[-1] if (r.stdout+r.stderr).strip() else "")
        for cmd in ["appops set com.mohit.homeoverride GET_USAGE_STATS allow",
                    "appops set com.mohit.homeoverride SYSTEM_ALERT_WINDOW allow",
                    "dumpsys deviceidle whitelist +com.mohit.homeoverride",
                    "dumpsys deviceidle whitelist +com.gathin.tvhome",
                    "dumpsys deviceidle whitelist +io.github.sds100.keymapper"]:
            adb("shell",cmd,timeout=10,ip=ip)
        setup_step("Permissions and battery whitelist",True,"Usage stats, overlay, never put to sleep")
        cur=adb("shell","settings get secure enabled_accessibility_services",timeout=8,ip=ip).stdout.strip()
        svcs=[x for x in cur.split(":") if x and x!="null"]
        q=adb("shell","cmd package query-services --components -a android.accessibilityservice.AccessibilityService",timeout=10,ip=ip).stdout
        for line in q.splitlines():
            line=line.strip()
            if line.startswith("io.github.sds100.keymapper/") and line not in svcs: svcs.append(line)
        if "com.mohit.homeoverride/.HomeService" not in svcs: svcs.append("com.mohit.homeoverride/.HomeService")
        adb("shell","settings put secure enabled_accessibility_services "+":".join(svcs),timeout=8,ip=ip)
        adb("shell","settings put secure accessibility_enabled 1",timeout=8,ip=ip)
        setup_step("Home button opens Matcher",True,"Accessibility on, existing services kept")
        adb("shell","cmd package set-home-activity --user 0 com.gathin.tvhome/.MainActivity",timeout=8,ip=ip)
        adb("shell","am start -n com.gathin.tvhome/.MainActivity",timeout=10,ip=ip)
        time.sleep(3)
        f1=adb("shell","dumpsys window | grep mCurrentFocus",timeout=8,ip=ip).stdout
        if "tvhome" not in f1:
            adb("shell","input keyevent 3",timeout=8,ip=ip); time.sleep(3)
        focus=adb("shell","dumpsys window | grep mCurrentFocus",timeout=8,ip=ip).stdout.strip()
        setup_step("Opened your new home screen","tvhome" in focus,focus[:120])
        setup_state["ok"]=all(x["ok"] for x in setup_state["steps"])
    except Exception as e:
        setup_step("Setup stopped",False,str(e))
    finally:
        setup_state["running"]=False; setup_state["done"]=True

class H(BaseHTTPRequestHandler):
    def log_message(self,*a): pass
    def sendj(self,o):
        b=json.dumps(o).encode(); self.send_response(200); self.send_header("Content-Type","application/json"); self.send_header("Content-Length",str(len(b))); self.end_headers(); self.wfile.write(b)
    def do_GET(self):
        global verified
        if self.path.startswith("/api/screen"):
            # Live TV screen for the phone app (screencap). A video/HW-overlay
            # screen (Hello video) may capture as blank/blue.
            if not verified and not is_airtel(BOX):
                find_bg(); self.sendj({"ok":False,"box":BOX,"err":"Airtel box not found"}); return
            verified=True
            try:
                r=subprocess.run([ADB,"-s",BOX+":5555","exec-out","screencap","-p"],capture_output=True,timeout=10,env=ENV)
                if r.returncode!=0 or not r.stdout:
                    self.sendj({"ok":False,"box":BOX,"err":"screencap fail"}); return
                self.send_response(200); self.send_header("Content-Type","image/png")
                self.send_header("Content-Length",str(len(r.stdout)))
                self.send_header("Cache-Control","no-store"); self.end_headers()
                self.wfile.write(r.stdout)
            except Exception as e:
                self.sendj({"ok":False,"box":BOX,"err":str(e)})
            return
        if self.path.startswith("/api/setup_status"):
            self.sendj({"ok":setup_state["ok"],"running":setup_state["running"],
                        "done":setup_state["done"],"box":setup_state["box"],
                        "steps":setup_state["steps"]}); return
        if self.path.startswith("/api/status"):
            if not verified:
                if is_airtel(BOX): verified=True
                else:
                    find_bg()
                    self.sendj({"ok":False,"box":BOX,"err":"Looking for the Airtel box"}); return
            try:
                r=adb("shell","dumpsys window | grep mCurrentFocus",timeout=5)
                ok="mCurrentFocus" in r.stdout
                if not ok: verified=False; find_bg()
                self.sendj({"ok":ok,"box":BOX,"focus":r.stdout.strip()[:120]})
            except Exception as e:
                verified=False; find_bg()
                self.sendj({"ok":False,"box":BOX,"err":str(e)})
            return
        b=HTML.encode(); self.send_response(200); self.send_header("Content-Type","text/html; charset=utf-8"); self.send_header("Content-Length",str(len(b))); self.end_headers(); self.wfile.write(b)
    def do_POST(self):
        global verified
        n=int(self.headers.get("Content-Length",0)); d=json.loads(self.rfile.read(n) or b"{}")
        act=d.get("action","")
        with lock:
            try:
                if act=="setup":
                    ip=str(d.get("box","")).strip()
                    if not re.fullmatch(r"(10|192\.168|172\.(1[6-9]|2\d|3[01]))(\.\d{1,3}){2,3}",ip) or any(int(x)>255 for x in ip.split(".")):
                        self.sendj({"ok":False,"err":"Enter the TV IP like 192.168.1.10"}); return
                    if setup_state["running"]:
                        self.sendj({"ok":True,"running":True,"box":setup_state["box"]}); return
                    threading.Thread(target=run_setup,args=(ip,),daemon=True).start()
                    self.sendj({"ok":True,"running":True,"box":ip}); return
                if act=="find": self.sendj({"ok":bool(find_box()),"box":BOX}); return
                if act=="hold":
                    if not verified and not find_box():
                        self.sendj({"ok":False,"box":BOX,"err":"Airtel box not found"}); return
                    ok=do_hold(d.get("dir",""),d.get("phase",""))
                    self.sendj({"ok":ok,"box":BOX}); return
                if act not in KEYS and act not in APPS and act not in ("mouse","text"):
                    self.sendj({"ok":False,"err":"unknown"}); return
                if not verified and not find_box():
                    self.sendj({"ok":False,"box":BOX,"err":"Airtel box not found"}); return
                r=do_action(act,d)
                if r.returncode!=0:
                    # The IP may have changed - find the box and resend the same button
                    verified=False
                    if find_box():
                        r=do_action(act,d)
                self.sendj({"ok":r.returncode==0,"box":BOX})
            except Exception as e:
                verified=False
                found=find_box()
                self.sendj({"ok":False,"box":BOX,"err":str(e),"found":bool(found)})
find_bg()
ThreadingHTTPServer(("0.0.0.0",8765),H).serve_forever()
