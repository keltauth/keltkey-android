"""adb helpers of emulator-checks (emulator-checks M17, T6), standard library only.

The screens are read from `uiautomator dump` and recorded as screenshots, colours are sampled from raw `screencap`
frames, and the whole log is kept with each line's uid. Chrome is driven through its DevTools socket for reading what
webauthn.io sent and received. Every file goes below $EVIDENCE.
"""

import base64
import hashlib
import json
import os
import re
import socket
import struct
import subprocess
import threading
import time
import xml.etree.ElementTree as ET

ADB = os.path.join(os.environ.get("ANDROID_HOME", ""), "platform-tools", "adb")
EVIDENCE = os.environ.get("EVIDENCE", "evidence")
PIN = "1111"


def adb(*args, check=True, timeout=120, binary=False):
    r = subprocess.run([ADB, *args], capture_output=True, timeout=timeout)
    if check and r.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)}: {r.returncode} {r.stdout[-500:]!r} {r.stderr[-500:]!r}")
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def sh(cmd, check=False, timeout=120):
    return adb("shell", cmd, check=check, timeout=timeout)


def path(*parts):
    # The artifact upload refuses names with : < > | * ? " and line breaks; a tag may come from a link.
    *folders, name = parts
    name = re.sub(r'[\\/:<>|*?"\r\n]', "-", name)
    p = os.path.join(EVIDENCE, *folders, name)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    return p


# ---------------------------------------------------------------- log

class Logcat:
    """The whole log of the job in logcat.txt, each line with its uid (`-v threadtime,uid`, the third field); markers
    through `log -t CHECKS`."""

    def __init__(self):
        self.file = path("logcat.txt")
        adb("logcat", "-c", check=False)
        self.proc = subprocess.Popen([ADB, "logcat", "-v", "threadtime,uid"], stdout=open(self.file, "wb"),
                                     stderr=subprocess.DEVNULL)
        self.n = 0

    def mark(self, name):
        self.n += 1
        m = f"MARK{self.n:03d} {name}"
        sh(f"log -t CHECKS '{m}'")
        time.sleep(0.5)
        return m

    def lines(self, since=None, until=None, tag="KeltKey"):
        time.sleep(1.0)
        with open(self.file, encoding="utf-8", errors="replace") as f:
            all_lines = f.read().splitlines()
        start, end = 0, len(all_lines)
        if since:
            for i, ln in enumerate(all_lines):
                if since in ln:
                    start = i
        if until:
            for i, ln in enumerate(all_lines):
                if until in ln and i >= start:
                    end = i
                    break
        out = all_lines[start:end]
        if tag:
            out = [ln for ln in out if f" {tag}" in ln and re.search(rf"\s[VDIWEF] {re.escape(tag)}\s*:", ln)]
        return out

    def excerpt(self, name, since, until=None, tag="KeltKey"):
        lines = self.lines(since, until, tag)
        with open(path("logs", f"{name}.txt"), "w") as f:
            f.write("\n".join(lines) + "\n")
        return lines

    def all(self):
        """Every line of the log so far."""
        time.sleep(1.0)
        with open(self.file, encoding="utf-8", errors="replace") as f:
            return f.read().splitlines()

    def stop(self):
        self.proc.terminate()


def grep(lines, pattern):
    return [ln for ln in lines if re.search(pattern, ln)]


# ---------------------------------------------------------------- screen

class Node:
    def __init__(self, el, depth, index):
        a = el.attrib
        self.el = el
        self.depth = depth
        self.index = index
        self.text = a.get("text", "")
        self.desc = a.get("content-desc", "")
        self.cls = a.get("class", "")
        self.pkg = a.get("package", "")
        self.rid = a.get("resource-id", "")
        self.clickable = a.get("clickable") == "true"
        self.checked = a.get("checked") == "true"
        self.checkable = a.get("checkable") == "true"
        self.enabled = a.get("enabled") == "true"
        self.focused = a.get("focused") == "true"
        self.selected = a.get("selected") == "true"
        self.long_clickable = a.get("long-clickable") == "true"
        self.password = a.get("password") == "true"
        self.hint = a.get("hint", "")
        m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", a.get("bounds", "[0,0][0,0]"))
        self.x1, self.y1, self.x2, self.y2 = map(int, m.groups())

    @property
    def cx(self):
        return (self.x1 + self.x2) // 2

    @property
    def cy(self):
        return (self.y1 + self.y2) // 2

    @property
    def label(self):
        return self.text or self.desc

    def __repr__(self):
        return f"<{self.cls.split('.')[-1]} t={self.text[:60]!r} d={self.desc[:60]!r} [{self.x1},{self.y1}][{self.x2},{self.y2}]{' C' if self.clickable else ''}>"


class Screen:
    def __init__(self, xml):
        self.xml = xml
        self.nodes = []
        try:
            root = ET.fromstring(xml)
        except ET.ParseError:
            root = None
        if root is not None:
            self._walk(root, 0)

    def _walk(self, el, depth):
        # A dump of all windows nests each window's nodes in displays, display and window elements.
        for child in el:
            if child.tag == "node":
                self.nodes.append(Node(child, depth, len(self.nodes)))
                self._walk(child, depth + 1)
            else:
                self._walk(child, depth)

    def find(self, text=None, contains=None, regex=None, desc=None, desc_contains=None, cls=None, pkg=None,
             clickable=None, rid=None):
        """The nodes that match every given criterion. rid is a test tag the app publishes as resource id
        (emulator-checks M18)."""
        out = []
        for n in self.nodes:
            if rid is not None and n.rid != rid:
                continue
            if text is not None and n.text != text:
                continue
            if contains is not None and contains not in n.text and contains not in n.desc:
                continue
            if regex is not None and not (re.search(regex, n.text) or re.search(regex, n.desc)):
                continue
            if desc is not None and n.desc != desc:
                continue
            if desc_contains is not None and desc_contains not in n.desc:
                continue
            if cls is not None and not n.cls.endswith(cls):
                continue
            if pkg is not None and n.pkg != pkg:
                continue
            if clickable is not None and n.clickable != clickable:
                continue
            out.append(n)
        return out

    def first(self, **kw):
        r = self.find(**kw)
        return r[0] if r else None

    def has(self, **kw):
        return bool(self.find(**kw))

    def texts(self):
        return [n.label for n in self.nodes if n.label]

    def packages(self):
        return sorted({n.pkg for n in self.nodes})


def dump(tag=None, tries=4, windows=False):
    """The current accessibility tree; saved as ‹tag›.xml when tagged. It is the active window's, or with windows
    every window's (`uiautomator dump --windows`): a popup such as the text toolbar is a window of its own that never
    becomes the active one."""
    xml = ""
    for i in range(tries):
        out = sh(f"uiautomator dump {'--windows ' if windows else ''}/sdcard/window_dump.xml", timeout=60)
        if "dumped to" in out:
            xml = adb("exec-out", "cat /sdcard/window_dump.xml", check=False)
            if xml.strip().startswith("<?xml"):
                break
        time.sleep(1 + i)
    if tag:
        with open(path("dumps", f"{tag}.xml"), "w") as f:
            f.write(xml)
    return Screen(xml)


def screenshot(tag):
    png = adb("exec-out", "screencap -p", binary=True, check=False)
    with open(path("screens", f"{tag}.png"), "wb") as f:
        f.write(png)
    return png


def capture(tag, windows=False):
    """A screenshot and a dump under the same tag."""
    screenshot(tag)
    return dump(tag, windows=windows)


def wait(pred, timeout=30, interval=1.0, tag=None):
    """Dumps until pred(screen) is true; returns the screen, or None after timeout (the last screen saved as tag)."""
    end = time.time() + timeout
    s = None
    while time.time() < end:
        s = dump()
        try:
            if pred(s):
                if tag:
                    capture(tag)
                return s
        except Exception:
            pass
        time.sleep(interval)
    if tag and s is not None:
        capture(tag + "-timeout")
    return None


# Whether TalkBack is on (set where the harness turns it on and off). A touchscreen tap then only moves TalkBack's
# focus, so ui.tap refuses: G9 chooses its TalkBack activation or g9.tap_past_talkback explicitly.
TALKBACK_ON = [False]


def tap(n_or_x, y=None, wait=1.2):
    """A tap through the emulator's virtual touchscreen (finger down and up), then wait seconds."""
    if n_or_x is None:
        raise RuntimeError("tap: element not found")
    if y is None:
        x, y = n_or_x.cx, n_or_x.cy
    else:
        x = n_or_x
    if TALKBACK_ON[0]:
        raise RuntimeError("tap: TalkBack is on, so a touchscreen tap would only move its focus")
    touch(x, y)
    time.sleep(0.08)
    touch(x, y, down=False)
    time.sleep(wait)


def tap_text(screen, **kw):
    n = screen.first(**kw)
    if n is None:
        return False
    tap(n)
    return True


def press_keys(*codes):
    """Key presses (Android key codes), one after the other, without a wait: the harness's one way to press keys.
    They go through `input keyevent`, not the emulator console as touches do: on these images the console's
    EV_KEY events reach no input device (key probes 49380417792 and 49383527769 on API 34 and 37: named and
    numeric codes accepted with OK, BACK and HOME did not act, getevent saw the console's touches but no key)."""
    sh("input keyevent " + " ".join(str(c) for c in codes))


def key(code):
    press_keys(code)
    time.sleep(1.0)


def key_combo(modifier, code):
    """A chord, for example Ctrl+A (113, 29), through `input keycombination` (see press_keys)."""
    sh(f"input keycombination {modifier} {code}")


def type_text(t):
    # `input text` takes spaces as %s; only plain words and digits are typed here.
    esc = t.replace(" ", "%s")
    sh(f"input text '{esc}'")
    time.sleep(0.8)


# The user rotation kk.rotate set: 1 and 3 are landscape, where width and height swap.
ROTATION = [0]


class Console:
    """The emulator's console (localhost:5554, with the runner's ~/.emulator_console_auth_token). Its touch events
    enter through the emulator's virtual touchscreen, as a finger's do: TalkBack's touch exploration sees them
    (`input` and the monkey inject their events past it, and shell may not write /dev/input, SELinux), and a fast
    swipe arrives as a fling (in the swipe trial, run 49307903595, `input swipe … 150` missed 67 of 3,173 swipes on
    a list row, this flick none of 3,173)."""

    def __init__(self, port=5554):
        self.sock = socket.create_connection(("127.0.0.1", port), timeout=10)
        self.buf = b""
        self.read()
        tok = os.path.expanduser("~/.emulator_console_auth_token")
        if os.path.exists(tok):
            self.cmd("auth " + open(tok).read().strip())

    def read(self):
        while not re.search(rb"(^|\n)(OK|KO[^\n]*)\r?\n", self.buf):
            chunk = self.sock.recv(4096)
            if not chunk:
                break
            self.buf += chunk
        out, self.buf = self.buf.decode(errors="replace"), b""
        return out

    def cmd(self, c):
        self.sock.sendall((c + "\n").encode())
        return self.read()


CONSOLE = [None]


def console():
    """The one console connection of the job."""
    if CONSOLE[0] is None:
        CONSOLE[0] = Console()
    return CONSOLE[0]


def physical(x, y):
    """Screen pixels of the current rotation -> the touchscreen's pixels, which stay those of the portrait
    orientation (the console's event mouse); Android's ROTATION_90 shows the portrait's top edge at the left."""
    m = re.search(r"(\d+)x(\d+)", sh("wm size")) if PHYS[0] is None else None
    if m:
        PHYS[0] = (int(m.group(1)), int(m.group(2)))
    w, h = PHYS[0]
    r = ROTATION[0]
    if r == 1:
        return w - 1 - y, x
    if r == 3:
        return y, h - 1 - x
    if r == 2:
        return w - 1 - x, h - 1 - y
    return x, y


PHYS = [None]


def touch(x, y, down=True):
    """One event of the touchscreen at (x, y) of the current rotation: the finger down (or moved) or up."""
    px, py = physical(x, y)
    return console().cmd(f"event mouse {px} {py} 0 {1 if down else 0}")


def drag(x1, y1, x2, y2, ms, moves=10, hold=None, lift=True):
    """A gesture through the emulator's virtual touchscreen (every swipe of the harness): the finger down at
    (x1, y1), moves evenly spread over ms milliseconds to (x2, y2) (with moves=0 it rests there for ms: a long
    press), then hold() while it is still down (its result is returned), then up unless lift is False."""
    t0 = time.monotonic()
    touch(x1, y1)
    for k in range(1, moves + 1):
        wait_s = t0 + k * ms / 1000 / moves - time.monotonic()
        if wait_s > 0:
            time.sleep(wait_s)
        touch(x1 + (x2 - x1) * k // moves, y1 + (y2 - y1) * k // moves)
    if moves == 0:
        time.sleep(ms / 1000)
    out = hold() if hold is not None else None
    if lift:
        touch(x2, y2, down=False)
    return out


def flick(x1, y, x2, ms, moves=10, hold=None):
    """A horizontal swipe from (x1, y) to (x2, y) through the emulator's touchscreen (drag)."""
    return drag(x1, y, x2, y, ms, moves, hold)


def long_press(x, y, ms=900):
    drag(x, y, x, y, ms, moves=0)


def size():
    """The screen's width and height in the current rotation."""
    m = re.search(r"(\d+)x(\d+)", sh("wm size"))
    w, h = int(m.group(1)), int(m.group(2))
    return (h, w) if ROTATION[0] in (1, 3) else (w, h)


def outside():
    """A point of the scrim above a centred dialog, below the status bar."""
    w, h = size()
    return w // 2, int(h * 0.12)


_density = []


def density():
    """Pixels per dp, from `wm density` (read once)."""
    if not _density:
        m = re.findall(r"density: (\d+)", sh("wm density"))
        _density.append(int(m[-1]) / 160 if m else 2.625)
    return _density[0]


def dp(n):
    return int(round(n * density()))


def swipe_up(fraction=0.5):
    w, h = size()
    # In landscape the bottom navigation bar starts at about 0.75 of the height, so the swipe starts above it.
    y1 = int(h * (0.62 if ROTATION[0] in (1, 3) else 0.75))
    y2 = max(0, y1 - int(h * fraction))
    drag(w // 2, y1, w // 2, y2, 400, moves=20)
    time.sleep(1.0)


def swipe_down(fraction=0.5):
    w, h = size()
    y1 = int(h * 0.3)
    y2 = int(h * (0.3 + fraction))
    drag(w // 2, y1, w // 2, y2, 400, moves=20)
    time.sleep(1.0)


def scroll_to(timeout_swipes=12, up=True, **kw):
    """Swipes until a node matching kw is on screen; returns (screen, node) or (screen, None)."""
    s = dump()
    for _ in range(timeout_swipes):
        n = s.first(**kw)
        if n is not None:
            return s, n
        if up:
            swipe_up(0.35)
        else:
            swipe_down(0.35)
        s = dump()
    return s, s.first(**kw)


def focus():
    out = sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'")
    return out.strip()


def top_package():
    out = sh("dumpsys window | grep mCurrentFocus")
    m = re.search(r"u0 ([\w.]+)/", out)
    return m.group(1) if m else out.strip()


# ---------------------------------------------------------------- pixels

def raw_frame():
    """(width, height, bytes RGBA) from `screencap` without -p."""
    data = adb("exec-out", "screencap", binary=True, check=False)
    if len(data) < 12:
        return 0, 0, b""                    # Android 14 gives no frame at all while a secure window shows
    w, h, fmt = struct.unpack_from("<III", data, 0)
    header = len(data) - w * h * 4
    return w, h, data[header:]


def pixel(frame, x, y):
    w, h, px = frame
    i = (y * w + x) * 4
    return px[i], px[i + 1], px[i + 2]


def region_colours(frame, x1, y1, x2, y2, step=6):
    """The colours of the region, sampled on a grid, most frequent first: [((r,g,b), share), ...]."""
    counts = {}
    total = 0
    for y in range(max(0, y1), min(frame[1], y2), step):
        for x in range(max(0, x1), min(frame[0], x2), step):
            c = pixel(frame, x, y)
            counts[c] = counts.get(c, 0) + 1
            total += 1
    ranked = sorted(counts.items(), key=lambda kv: -kv[1])
    return [(c, round(n / max(total, 1), 3)) for c, n in ranked[:5]]


def red_pixels(frame, x1, y1, x2, y2, dark=False):
    """How many pixels of the region are red (every pixel is read)."""
    n = 0
    for y in range(max(0, y1), min(frame[1], y2)):
        for x in range(max(0, x1), min(frame[0], x2)):
            if is_red(pixel(frame, x, y), dark):
                n += 1
    return n


def is_red(c, dark=False):
    r, g, b = c
    if dark:
        # The dark theme's error colour is a light, desaturated red (for example #F2B8B5 or #FFB4AB).
        return r >= 200 and r - g >= 40 and r - b >= 40
    return r >= 140 and g <= 110 and b <= 110 and r - max(g, b) >= 70


def is_reddish(c):
    """A red tint, as the light and dark error containers (#F9DEDC, #8C1D18) and the error colours."""
    r, g, b = c
    return r - max(g, b) >= 20


def is_primary(c):
    """A saturated colour that is not red: the theme's primary (for example a checked box or the check circle)."""
    r, g, b = c
    return max(r, g, b) - min(r, g, b) >= 60 and not (r > g and r > b)


def drawn(frame, x1, y1, x2, y2, step=3):
    """The share of the region's sampled pixels that differ from its most frequent colour."""
    cols = region_colours(frame, x1, y1, x2, y2, step)
    return round(1 - cols[0][1], 3) if cols else 0.0


def xs_of(frame, x1, y1, x2, y2, pred, step=2):
    """The x positions of the region's pixels for which pred(colour) holds."""
    out = []
    for y in range(max(0, y1), min(frame[1], y2), step):
        for x in range(max(0, x1), min(frame[0], x2), step):
            if pred(pixel(frame, x, y)):
                out.append(x)
    return out


def hexc(c):
    return "#%02X%02X%02X" % c


# ---------------------------------------------------------------- devices

def finger():
    adb("emu", "finger", "touch", "1", check=False)
    time.sleep(0.5)
    adb("emu", "finger", "remove", "1", check=False)
    time.sleep(1.0)


def answer_prompt(tag=None, timeout=40, use_finger=True):
    """Answers a BiometricPrompt of System UI with a fingerprint touch, or its PIN screen with the PIN; returns
    'fingerprint', 'pin' or None when no prompt showed."""
    end = time.time() + timeout
    how = None
    touches = 0
    while time.time() < end:
        s = dump()
        sysn = [n for n in s.nodes if n.pkg == "com.android.systemui"]
        prompt = [n for n in sysn if re.search(r"(?i)fingerprint|sensor|use pin|screen lock|enter your pin|biometric", n.label)]
        pin = [n for n in sysn if n.password or "lockPassword" in n.rid or n.cls.endswith("EditText")]
        # Android 17's PIN view of the prompt: a digit pad without a text field.
        pad = {n.text: n for n in sysn if len(n.text) == 1 and n.text.isdigit()}
        if len(pad) == 10 and not pin:
            if tag:
                capture(tag)
                tag = None
            for d in PIN:
                tap(pad[d])
            enter = [n for n in sysn if n.desc == "Enter" or n.text == "Enter"]
            tap(enter[0]) if enter else key(66)
            how = "pin"
            time.sleep(2)
            continue
        if not prompt and not pin:
            if how:
                return how
            time.sleep(1)
            continue
        if tag:
            capture(tag)
            tag = None
        if pin:
            tap(pin[0])
            type_text(PIN)
            key(66)
            how = "pin"
            time.sleep(2)
            continue
        if use_finger and touches < 3:
            finger()
            touches += 1
            how = "fingerprint"
            time.sleep(2)
            continue
        use_pin = [n for n in sysn if re.fullmatch(r"(?i)use pin", n.label.strip())]
        if use_pin:
            tap(use_pin[0])
            continue
        time.sleep(1)
    return how


# ---------------------------------------------------------------- Chrome DevTools

class Cdp:
    """A minimal DevTools Protocol client over a WebSocket, for one page target."""

    def __init__(self, ws_url):
        m = re.match(r"ws://([^/:]+):(\d+)(/.*)", ws_url)
        host, port, rpath = m.group(1), int(m.group(2)), m.group(3)
        self.sock = socket.create_connection((host, port), timeout=60)
        key = base64.b64encode(os.urandom(16)).decode()
        req = (f"GET {rpath} HTTP/1.1\r\nHost: {host}:{port}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
               f"Sec-WebSocket-Key: {key}\r\nSec-WebSocket-Version: 13\r\n\r\n")
        self.sock.sendall(req.encode())
        resp = b""
        while b"\r\n\r\n" not in resp:
            chunk = self.sock.recv(4096)
            if not chunk:
                raise RuntimeError("DevTools handshake closed")
            resp += chunk
        head, self.buf = resp.split(b"\r\n\r\n", 1)
        if b" 101 " not in head.split(b"\r\n")[0]:
            raise RuntimeError(f"DevTools handshake: {head[:200]!r}")
        self.id = 0
        self.lock = threading.Lock()

    def _send(self, text):
        payload = text.encode()
        hdr = bytearray([0x81])
        n = len(payload)
        if n < 126:
            hdr.append(0x80 | n)
        elif n < 65536:
            hdr.append(0x80 | 126)
            hdr += struct.pack(">H", n)
        else:
            hdr.append(0x80 | 127)
            hdr += struct.pack(">Q", n)
        mask = os.urandom(4)
        hdr += mask
        masked = bytes(b ^ mask[i % 4] for i, b in enumerate(payload))
        self.sock.sendall(bytes(hdr) + masked)

    def _read(self, n):
        while len(self.buf) < n:
            chunk = self.sock.recv(65536)
            if not chunk:
                raise RuntimeError("DevTools socket closed")
            self.buf += chunk
        out, self.buf = self.buf[:n], self.buf[n:]
        return out

    def _recv(self):
        msg = b""
        while True:
            b0, b1 = self._read(2)
            n = b1 & 0x7F
            if n == 126:
                n = struct.unpack(">H", self._read(2))[0]
            elif n == 127:
                n = struct.unpack(">Q", self._read(8))[0]
            if b1 & 0x80:
                mask = self._read(4)
                data = bytes(b ^ mask[i % 4] for i, b in enumerate(self._read(n)))
            else:
                data = self._read(n)
            op = b0 & 0x0F
            if op in (0x1, 0x0, 0x2):
                msg += data
                if b0 & 0x80:
                    return msg.decode("utf-8", "replace")
            elif op == 0x8:
                raise RuntimeError("DevTools socket closed by Chrome")
            # pings and pongs are ignored

    def call(self, method, **params):
        with self.lock:
            self.id += 1
            my = self.id
            self._send(json.dumps({"id": my, "method": method, "params": params}))
            while True:
                m = json.loads(self._recv())
                if m.get("id") == my:
                    if "error" in m:
                        raise RuntimeError(f"{method}: {m['error']}")
                    return m.get("result", {})

    def eval(self, expr, await_promise=True):
        r = self.call("Runtime.evaluate", expression=expr, returnByValue=True, awaitPromise=await_promise,
                      userGesture=True)
        if "exceptionDetails" in r:
            raise RuntimeError(f"JS: {r['exceptionDetails']}")
        return r.get("result", {}).get("value")

    def close(self):
        try:
            self.sock.close()
        except OSError:
            pass


def http_get(port, rpath):
    s = socket.create_connection(("127.0.0.1", port), timeout=20)
    s.sendall(f"GET {rpath} HTTP/1.1\r\nHost: 127.0.0.1:{port}\r\nConnection: close\r\n\r\n".encode())
    data = b""
    # Chrome keeps the connection open: read the headers, then Content-Length bytes.
    while b"\r\n\r\n" not in data:
        c = s.recv(65536)
        if not c:
            break
        data += c
    head, _, body = data.partition(b"\r\n\r\n")
    m = re.search(rb"(?i)content-length:\s*(\d+)", head)
    if m:
        while len(body) < int(m.group(1)):
            c = s.recv(65536)
            if not c:
                break
            body += c
    s.close()
    if b"chunked" in head.lower():
        out, rest = b"", body
        while rest:
            ln, _, rest = rest.partition(b"\r\n")
            k = int(ln.strip() or b"0", 16)
            if k == 0:
                break
            out += rest[:k]
            rest = rest[k + 2:]
        body = out
    return body.decode("utf-8", "replace")


def chrome_page(url_part, port=9222):
    adb("forward", f"tcp:{port}", "localabstract:chrome_devtools_remote", check=False)
    pages = json.loads(http_get(port, "/json/list") or "[]")
    for p in pages:
        if p.get("type") == "page" and url_part in p.get("url", ""):
            return Cdp(p["webSocketDebuggerUrl"].replace("localhost", "127.0.0.1")), p
    return None, pages


# ---------------------------------------------------------------- CBOR and WebAuthn

def cbor(data, i=0):
    """Decodes one CBOR item at i; returns (value, next index). Enough for attestation objects."""
    ib = data[i]
    major, info = ib >> 5, ib & 0x1F
    i += 1
    if info < 24:
        val = info
    elif info == 24:
        val = data[i]; i += 1
    elif info == 25:
        val = struct.unpack(">H", data[i:i + 2])[0]; i += 2
    elif info == 26:
        val = struct.unpack(">I", data[i:i + 4])[0]; i += 4
    elif info == 27:
        val = struct.unpack(">Q", data[i:i + 8])[0]; i += 8
    else:
        raise ValueError("indefinite CBOR not supported")
    if major == 0:
        return val, i
    if major == 1:
        return -1 - val, i
    if major == 2:
        return data[i:i + val], i + val
    if major == 3:
        return data[i:i + val].decode(), i + val
    if major == 4:
        out = []
        for _ in range(val):
            v, i = cbor(data, i)
            out.append(v)
        return out, i
    if major == 5:
        out = {}
        for _ in range(val):
            k, i = cbor(data, i)
            v, i = cbor(data, i)
            out[k] = v
        return out, i
    if major == 7:
        return {20: False, 21: True, 22: None}.get(val, val), i
    raise ValueError(f"CBOR major {major}")


def auth_data(ad):
    out = {"rpIdHash": ad[:32].hex(), "flags": ad[32], "signCount": struct.unpack(">I", ad[33:37])[0]}
    f = ad[32]
    out["UP"], out["UV"], out["BE"], out["BS"], out["AT"], out["ED"] = (
        bool(f & 1), bool(f & 4), bool(f & 8), bool(f & 16), bool(f & 64), bool(f & 128))
    if f & 64:
        g = ad[37:53].hex()
        out["aaguid"] = f"{g[:8]}-{g[8:12]}-{g[12:16]}-{g[16:20]}-{g[20:]}"
        n = struct.unpack(">H", ad[53:55])[0]
        out["credentialIdLength"] = n
    return out


def attestation(att_b64):
    raw = base64.b64decode(att_b64)
    obj, _ = cbor(raw)
    ad = auth_data(obj["authData"])
    stmt = obj.get("attStmt", {})
    return {"fmt": obj.get("fmt"), "attStmtKeys": sorted(map(str, stmt.keys())),
            "x5c": len(stmt.get("x5c", [])) if isinstance(stmt, dict) else 0, "authData": ad}


def sha256_hex(s):
    return hashlib.sha256(s.encode()).hexdigest()
