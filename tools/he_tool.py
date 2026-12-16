#!/usr/bin/env python3
"""
Englishify - computer helper (runs on a PC or Linux box, not on the phone).

Steps 2 and 3 of the per-app ladder need tools that don't run on a phone
(apktool, aapt2, apksigner). The phone app already found the Chinese text and
translated it offline (ML Kit) into Android/data/com.purpledrops.honorenglish/files/export/<pkg>.json.
This script uses that file, so no online translation is needed here either.

  probe   --apk FILE                      List text an app lets anyone replace (public overlayable).
  rro     --package PKG [--install]       Step 2: build an English resource overlay and turn it on.
  edit    --package PKG [--install]       Step 3: rebuild a user-installed app with English text.
  restore --package PKG                   Put back the original app saved by "edit".
  pull    [--package PKG]                 Copy the phone's translation files to tools/work/exports.

Common options: --serial SERIAL (pick a phone), --dict FILE (use a local translation file),
--apk-dir DIR (use local APK files instead of pulling from the phone), --yes (no questions).
"""
import argparse, glob, json, os, re, shutil, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
WORK = os.path.join(HERE, "work")
KEYS = os.path.join(HERE, "keys")
APP_PKG = "com.purpledrops.honorenglish"
EXPORT_ON_PHONE = "/sdcard/Android/data/%s/files/export" % APP_PKG
OVERLAY_PREFIX = "com.purpledrops.he.rro."
HAN = re.compile(r"[\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF]")
FMT = re.compile(r"%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[a-zA-Z%]")
ZH_DIR = re.compile(r"^values(-zh.*|-b\+zh.*)?$")

def die(msg):
    print("Stopped: " + msg); sys.exit(1)

def sdk():
    for k in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(k): return os.environ[k]
    for p in (os.path.expanduser("~/android-sdk"), os.path.expanduser("~/Android/Sdk"),
              os.path.expanduser("~/AppData/Local/Android/Sdk")):
        if os.path.isdir(p): return p
    die("Android SDK not found. Set ANDROID_HOME.")

def build_tool(name):
    bt = sorted(glob.glob(os.path.join(sdk(), "build-tools", "*")))
    if not bt: die("Android build-tools not installed.")
    for ext in ("", ".exe", ".bat"):
        p = os.path.join(bt[-1], name + ext)
        if os.path.exists(p): return p
    die(name + " not found in " + bt[-1])

def android_jar():
    jars = sorted(glob.glob(os.path.join(sdk(), "platforms", "android-*", "android.jar")),
                  key=lambda p: int(re.sub(r"\D", "", os.path.basename(os.path.dirname(p))) or 0))
    if not jars: die("No Android platform installed (needed for android.jar).")
    return jars[-1]

def java():
    jh = os.environ.get("JAVA_HOME")
    return os.path.join(jh, "bin", "java") if jh else "java"

def keytool():
    jh = os.environ.get("JAVA_HOME")
    return os.path.join(jh, "bin", "keytool") if jh else "keytool"

def apktool_cmd():
    jar = os.path.join(HERE, "bin", "apktool.jar")
    if not os.path.exists(jar): die("apktool.jar missing. Run tools/setup_tools.sh first.")
    return [java(), "-jar", jar]

def run(cmd, check=True, quiet=False):
    if not quiet: print("  $ " + " ".join(cmd))
    r = subprocess.run(cmd, capture_output=True, text=True)
    if check and r.returncode != 0:
        die("command failed: " + " ".join(cmd) + "\n" + (r.stderr or r.stdout)[-2000:])
    return r

class Adb:
    def __init__(self, serial):
        exe = os.path.join(sdk(), "platform-tools", "adb")
        self.base = [exe if os.path.exists(exe) or os.path.exists(exe + ".exe") else "adb"]
        if serial: self.base += ["-s", serial]
    def __call__(self, *a, check=True):
        return run(self.base + list(a), check=check)
    def sh(self, cmd, check=True):
        return run(self.base + ["shell", cmd], check=check)

def keystore():
    os.makedirs(KEYS, exist_ok=True)
    ks = os.path.join(KEYS, "english-layer.jks")
    if not os.path.exists(ks):
        run([keytool(), "-genkeypair", "-keystore", ks, "-alias", "el", "-keyalg", "RSA", "-keysize", "2048",
             "-validity", "10000", "-storepass", "englishlayer", "-keypass", "englishlayer",
             "-dname", "CN=English Layer local signing"])
    return ks

def sign(src, dst):
    aligned = dst + ".aligned"
    run([build_tool("zipalign"), "-p", "-f", "4", src, aligned])
    run([build_tool("apksigner"), "sign", "--ks", keystore(), "--ks-pass", "pass:englishlayer",
         "--ks-key-alias", "el", "--key-pass", "pass:englishlayer", "--out", dst, aligned])
    os.remove(aligned)
    run([build_tool("apksigner"), "verify", dst], quiet=True)

def fmt_ok(a, b):
    return sorted(m.group(0) for m in FMT.finditer(a)) == sorted(m.group(0) for m in FMT.finditer(b))

def aapt_escape(s):
    s = s.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n").replace("\t", "\\t")
    if s[:1] in ("@", "?"): s = "\\" + s
    return s

def load_translator(kind):
    if kind != "argos": return None
    try:
        import argostranslate.translate as at
        return lambda t: at.translate(t, "zh", "en")
    except Exception:
        print("Note: argostranslate is not installed; Chinese text without a phone translation stays as is.")
        return None

def get_dict(args, adb):
    path = args.dict
    if not path:
        os.makedirs(os.path.join(WORK, "exports"), exist_ok=True)
        path = os.path.join(WORK, "exports", args.package + ".json")
        adb("pull", EXPORT_ON_PHONE + "/" + args.package + ".json", path)
    with open(path, encoding="utf-8") as f:
        d = json.load(f)
    return d

def get_apks(args, adb, dest):
    os.makedirs(dest, exist_ok=True)
    if args.apk_dir:
        apks = sorted(glob.glob(os.path.join(args.apk_dir, "*.apk")))
        for a in apks: shutil.copy(a, dest)
    else:
        out = adb.sh("pm path " + args.package).stdout
        paths = [l.split(":", 1)[1].strip() for l in out.splitlines() if l.startswith("package:")]
        if not paths: die("the phone doesn't have " + args.package)
        for p in paths: adb("pull", p, os.path.join(dest, os.path.basename(p)))
    apks = sorted(glob.glob(os.path.join(dest, "*.apk")))
    if not apks: die("no APK files found")
    base = [a for a in apks if os.path.basename(a) == "base.apk"] or [apks[0]]
    return base[0], [a for a in apks if a != base[0]]

# ---------------------------------------------------------------- probe
def cmd_probe(args):
    r = run([build_tool("aapt2"), "dump", "overlayable", args.apk], check=False)
    text = (r.stdout or "").strip()
    if not text:
        print("This app does not mark any text as replaceable. A self-signed overlay can't change it without root.")
        return
    print(text)
    pub = [l for l in text.splitlines() if "public" in l]
    print("\nPolicies that allow a self-signed overlay ('public'): %d line(s)." % len(pub))

# ---------------------------------------------------------------- rro
def cmd_rro(args):
    adb = Adb(args.serial)
    d = get_dict(args, adb)
    pkg = d["package"]
    groups = {}
    for s in d["strings"]:
        if s.get("type") == "string" and s.get("overlayable") and s.get("en") and not HAN.search(s["en"]):
            groups.setdefault(s["overlayable"], []).append(s)
    if not groups:
        print("Nothing to do: %s has no publicly replaceable Chinese text (or none was translated yet)." % pkg)
        print("The phone keeps covering this app with screen translation.")
        return
    safe = re.sub(r"[^A-Za-z0-9_]", "_", pkg)
    built = []
    for i, (name, items) in enumerate(sorted(groups.items())):
        opkg = "%s%s.o%d" % (OVERLAY_PREFIX, safe, i)
        root = os.path.join(WORK, pkg, "rro", str(i))
        shutil.rmtree(root, ignore_errors=True)
        with open(os.path.join(mk(root), "AndroidManifest.xml"), "w", encoding="utf-8") as f:
            f.write('<?xml version="1.0" encoding="utf-8"?>\n'
                    '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="%s">\n'
                    '  <overlay android:targetPackage="%s" android:targetName="%s" />\n'
                    '  <application android:hasCode="false" android:label="English text for %s" />\n'
                    '</manifest>\n' % (opkg, pkg, xml_attr(name), xml_attr(pkg)))
        body = "".join('  <string name="%s">%s</string>\n' % (s["name"], xml_text(aapt_escape(s["en"]))) for s in items)
        for folder in ("values", "values-zh", "values-zh-rCN", "values-zh-rTW", "values-zh-rHK", "values-en"):
            with open(os.path.join(mk(os.path.join(root, "res", folder)), "strings.xml"), "w", encoding="utf-8") as f:
                f.write('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + body + "</resources>\n")
        compiled = os.path.join(root, "compiled.zip")
        run([build_tool("aapt2"), "compile", "--dir", os.path.join(root, "res"), "-o", compiled])
        unsigned = os.path.join(root, "unsigned.apk")
        run([build_tool("aapt2"), "link", "-o", unsigned, "-I", android_jar(), "--manifest",
             os.path.join(root, "AndroidManifest.xml"), "--min-sdk-version", "31", "--target-sdk-version", "35", compiled])
        out = os.path.join(WORK, pkg, "rro", opkg + ".apk")
        sign(unsigned, out)
        built.append((opkg, out, items))
        print("Built %s (%d strings, overlayable '%s')" % (os.path.basename(out), len(items), name))
    if not args.install:
        print("\nBuilt only. Add --install to put it on the phone.")
        return
    for opkg, out, items in built:
        adb("install", "-r", out)
        r = adb.sh("cmd overlay enable --user current " + opkg, check=False)
        state = adb.sh("cmd overlay list " + pkg, check=False).stdout
        line = next((l for l in state.splitlines() if opkg in l), "")
        if line.strip().startswith("[x]"):
            look = adb.sh("cmd overlay lookup %s %s:string/%s" % (pkg, pkg, items[0]["name"]), check=False).stdout.strip()
            print("ON: %s. Sample now reads: %s" % (opkg, look[:120]))
        else:
            print("REFUSED: Android would not turn on %s.\n  %s\n  This ROM only accepts overlays that are preinstalled or signed by the phone maker for this app."
                  % (opkg, (r.stderr or r.stdout or line).strip()[:300]))

# ---------------------------------------------------------------- edit
def cmd_edit(args):
    adb = Adb(args.serial)
    pkg = args.package
    if not args.apk_dir:
        info = adb.sh("dumpsys package " + pkg + " | grep -m1 -E 'flags=|pkgFlags='", check=False).stdout
        if "SYSTEM" in info:
            die(pkg + " is a system app. Replacing it needs root, which this phone can't have. Screen translation keeps covering it.")
    d = get_dict(args, adb) if (args.dict or not args.no_dict) else {"strings": []}
    names = {s["name"]: s["en"] for s in d.get("strings", []) if s.get("en")}
    zh_of = {s["name"]: s["zh"] for s in d.get("strings", [])}
    tr = load_translator(args.translator)
    root = os.path.join(WORK, pkg)
    orig = os.path.join(root, "original")
    shutil.rmtree(orig, ignore_errors=True)
    base, splits = get_apks(args, adb, orig)
    src = os.path.join(root, "src")
    run(apktool_cmd() + ["d", "-f", "-s", "-o", src, base])

    from xml.etree import ElementTree as ET
    stats = {"replaced": 0, "machine": 0, "kept": 0}

    def pick(name, text_now):
        if name in names:
            return names[name]
        if tr and HAN.search(text_now):
            try:
                out = tr(text_now)
                if out and not HAN.search(out) and fmt_ok(text_now, out):
                    stats["machine"] += 1
                    return out
            except Exception:
                pass
        return None

    for folder in sorted(os.listdir(os.path.join(src, "res"))):
        if not ZH_DIR.match(folder): continue
        for fn in ("strings.xml", "arrays.xml"):
            p = os.path.join(src, "res", folder, fn)
            if not os.path.exists(p): continue
            tree = ET.parse(p); changed = False
            for el in tree.getroot():
                if el.tag == "string" and len(el) == 0 and el.text and HAN.search(el.text):
                    en = pick(el.get("name"), el.text)
                    if en and (el.get("name") not in zh_of or fmt_ok(zh_of[el.get("name")], en)):
                        el.text = aapt_escape(en); stats["replaced"] += 1; changed = True
                    else: stats["kept"] += 1
                elif el.tag == "string-array":
                    for i, it in enumerate(el):
                        if len(it) == 0 and it.text and HAN.search(it.text):
                            en = pick("%s[%d]" % (el.get("name"), i), it.text)
                            if en: it.text = aapt_escape(en); stats["replaced"] += 1; changed = True
                            else: stats["kept"] += 1
            if changed:
                tree.write(p, encoding="utf-8", xml_declaration=True)
    print("Text replaced: %(replaced)d (machine-translated here: %(machine)d). Left as is: %(kept)d." % stats)

    out = os.path.join(root, "english"); shutil.rmtree(out, ignore_errors=True); mk(out)
    unsigned = os.path.join(root, "unsigned.apk")
    run(apktool_cmd() + ["b", "-o", unsigned, src])
    sign(unsigned, os.path.join(out, os.path.basename(base)))
    for s in splits:
        sign(s, os.path.join(out, os.path.basename(s)))
    print("English APKs: " + out)
    if not args.install:
        print("Built only. Add --install to replace the app on the phone.")
        return
    if not args.yes:
        a = input("Installing removes %s and ALL its data (logins, chats, settings). It won't auto-update after this. Type YES to continue: " % pkg)
        if a.strip() != "YES": die("cancelled, nothing changed on the phone.")
    adb("uninstall", pkg, check=False)
    files = sorted(glob.glob(os.path.join(out, "*.apk")))
    r = adb(*(["install-multiple"] + files), check=False) if len(files) > 1 else adb("install", files[0], check=False)
    if r.returncode != 0:
        print("Install failed: " + (r.stderr or r.stdout)[-400:])
        print("Putting the original back...")
        cmd_restore(args); sys.exit(1)
    print("Done. Open the app to check it. If it refuses to run, use: he_tool.py restore --package " + pkg)

def cmd_restore(args):
    adb = Adb(args.serial)
    orig = os.path.join(WORK, args.package, "original")
    files = sorted(glob.glob(os.path.join(orig, "*.apk")))
    if not files: die("no saved original for " + args.package)
    adb("uninstall", args.package, check=False)
    adb(*(["install-multiple"] + files)) if len(files) > 1 else adb("install", files[0])
    print("Original app restored (its old data is gone).")

def cmd_pull(args):
    adb = Adb(args.serial)
    dest = mk(os.path.join(WORK, "exports"))
    src = EXPORT_ON_PHONE + ("/" + args.package + ".json" if args.package else "/.")
    adb("pull", src, dest)
    print("Saved in " + dest)

def mk(p):
    os.makedirs(p, exist_ok=True); return p

def xml_text(s):
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

def xml_attr(s):
    return xml_text(s).replace('"', "&quot;")

def main():
    ap = argparse.ArgumentParser(description="Englishify computer helper")
    sub = ap.add_subparsers(dest="cmd", required=True)
    def common(p, need_pkg=True):
        if need_pkg: p.add_argument("--package", required=True)
        p.add_argument("--serial"); p.add_argument("--dict"); p.add_argument("--apk-dir")
        p.add_argument("--install", action="store_true"); p.add_argument("--yes", action="store_true")
        p.add_argument("--translator", choices=["none", "argos"], default="none")
        p.add_argument("--no-dict", action="store_true", help="edit without the phone's translation file")
    p = sub.add_parser("probe"); p.add_argument("--apk", required=True)
    common(sub.add_parser("rro")); common(sub.add_parser("edit")); common(sub.add_parser("restore"))
    p = sub.add_parser("pull"); p.add_argument("--package"); p.add_argument("--serial")
    a = ap.parse_args()
    {"probe": cmd_probe, "rro": cmd_rro, "edit": cmd_edit, "restore": cmd_restore, "pull": cmd_pull}[a.cmd](a)

if __name__ == "__main__":
    main()
