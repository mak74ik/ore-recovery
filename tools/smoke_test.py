"""In-world smoke test for one build of the mod, driven over RCON.

    python3 tools/smoke_test.py neoforge-1.21.1        (or fabric-1.21.1, forge-1.20.1, ...)

Starts `./gw -p <build> runServer` on a fresh world (seed 12345), runs the scenario, stops the server,
starts it again to check that data survived, and prints PASS/FAIL per check. Exit code 1 on any FAIL.
"""
import os, re, shutil, socket, struct, subprocess, sys, time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BUILD = sys.argv[1]
RUN = os.path.join(ROOT, BUILD, "run")
LOG = os.path.join(ROOT, BUILD, "build", "smoke-server.log")
PORT, PASSWORD = 25599, "smoke"
results = []


def check(name, ok, detail=""):
    results.append((name, bool(ok), detail))
    print(("PASS " if ok else "FAIL ") + name + (f"  [{detail}]" if detail else ""), flush=True)


# ---------- server ----------
def start_server(append=False):
    os.makedirs(RUN, exist_ok=True)
    open(os.path.join(RUN, "eula.txt"), "w").write("eula=true\n")
    open(os.path.join(RUN, "server.properties"), "w").write(
        "online-mode=false\nlevel-seed=12345\nenable-rcon=true\n"
        f"rcon.port={PORT}\nrcon.password={PASSWORD}\nbroadcast-rcon-to-ops=false\nspawn-protection=0\n")
    os.makedirs(os.path.dirname(LOG), exist_ok=True)
    log = open(LOG, "a" if append else "w")
    start_at = os.path.getsize(LOG) if append else 0
    proc = subprocess.Popen([os.path.join(ROOT, "gw"), "-p", BUILD, "runServer", "--console=plain"],
                            cwd=ROOT, stdin=subprocess.DEVNULL, stdout=log, stderr=subprocess.STDOUT)
    deadline = time.time() + 900
    while time.time() < deadline:
        text = open(LOG, errors="replace").read()[start_at:]
        if "RCON running" in text:
            return proc
        if "BUILD FAILED" in text or proc.poll() is not None:
            break
        time.sleep(2)
    print(open(LOG, errors="replace").read()[-3000:])
    raise SystemExit("server did not start")


def stop_server(proc):
    try:
        rcon("stop")
    except Exception:
        pass
    try:
        proc.wait(timeout=120)
    except subprocess.TimeoutExpired:
        proc.kill()


class Rcon:
    def __init__(self):
        self.s = socket.create_connection(("127.0.0.1", PORT), timeout=60)
        self._send(1, 3, PASSWORD)
        self._read()

    def _send(self, i, t, body):
        d = struct.pack("<ii", i, t) + body.encode() + b"\0\0"
        self.s.sendall(struct.pack("<i", len(d)) + d)

    def _read(self):
        n = struct.unpack("<i", self._exact(4))[0]
        return self._exact(n)[8:-2].decode("utf-8", "replace")

    def _exact(self, n):
        b = b""
        while len(b) < n:
            chunk = self.s.recv(n - len(b))
            if not chunk:
                raise ConnectionError("rcon closed")
            b += chunk
        return b

    def cmd(self, c):
        self._send(2, 2, c)
        return self._read()


_conn = None


def rcon(c):
    global _conn
    if _conn is None:
        _conn = Rcon()
    try:
        return _conn.cmd(c)
    except (ConnectionError, OSError):
        _conn = None
        raise


def daylight(on):
    """The rule was renamed in 1.21.11 (doDaylightCycle -> advance_time); send both, one of them is unknown."""
    v = "true" if on else "false"
    rcon(f"gamerule doDaylightCycle {v}")
    rcon(f"gamerule advance_time {v}")


def at(x, z, c, dim=None):
    pre = f"execute in {dim} positioned {x} 0 {z} run " if dim else f"execute positioned {x} 0 {z} run "
    return rcon(pre + "orerecovery " + c)


def ore(x, z, dim=None):
    m = re.search(r"ore now / original: (\d+) / (\d+)", at(x, z, "info", dim))
    return (int(m.group(1)), int(m.group(2))) if m else (0, 0)


def group(x, z, g):
    # vanilla (Fabric) RCON joins lines without newlines, NeoForge keeps them: don't rely on line starts
    m = re.search(rf"\b{g}: (\d+) / (\d+)", at(x, z, "info"))
    return (int(m.group(1)), int(m.group(2))) if m else (0, 0)


def placed(out):
    m = re.search(r"(\d+) ore block\(s\) placed", out)
    return int(m.group(1)) if m else -1


def buried(dim=None):
    """Every recently placed ore must have rock on all six sides."""
    out = rcon((f"execute in {dim} run " if dim else "") + "orerecovery last")
    pos = [tuple(map(int, p)) for p in re.findall(r"(-?\d+) (-?\d+) (-?\d+)\s+[a-z0-9_]+", out.split(":", 1)[-1])]
    exposed = 0
    for x, y, z in pos:
        for dx, dy, dz in [(1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)]:
            for b in ("#minecraft:air", "minecraft:water", "minecraft:lava"):
                c = f"if block {x + dx} {y + dy} {z + dz} {b}"
                r = rcon((f"execute in {dim} " if dim else "execute ") + c)
                if "passed" in r:
                    exposed += 1
    return len(pos), exposed


# ---------- scenario ----------
def main():
    shutil.rmtree(os.path.join(RUN, "world"), ignore_errors=True)
    proc = start_server()
    try:
        daylight(False)
        rcon("time set 1000")
        rcon("forceload add 96 96 191 191")  # chunks 6..11, kept loaded for the midnight check
        time.sleep(4)

        stats = rcon("orerecovery stats")
        check("mod loaded, command works", "Ore Recovery in minecraft:overworld" in stats)
        prof = rcon("orerecovery profiles")
        check("learned vanilla ores (stone + deepslate)", "minecraft:coal_ore" in prof and "deepslate_iron_ore" in prof)

        # midnight rule
        A = (104, 104)
        base = ore(*A)[1]
        at(*A, "strip all 30")
        before = ore(*A)[0]
        p = placed(at(*A, "night 3"))
        after = ore(*A)[0]
        expect = 3 * max(2, round(base / 100))
        check("night restores ~1%/night", p > 0 and after == before + p and p <= expect, f"base {base}, placed {p}, max {expect}")
        n, exp = buried()
        check("restored ore is buried on all sides", n > 0 and exp == 0, f"{n} blocks, {exp} exposed sides")

        # full-moon rule: gone ore, first neighbours still have it, then not
        C = (152, 152)  # chunk 9,9
        at(*C, "strip iron")
        check("gone ore with neighbours: not restored", placed(at(*C, "fullmoon")) == 0)
        for dx in (-16, 0, 16):
            for dz in (-16, 0, 16):
                at(C[0] + dx, C[1] + dz, "strip iron")
        p = placed(at(*C, "fullmoon"))
        check("gone ore everywhere near: returns on full moon", p > 0 and group(*C, "iron")[0] == p, f"placed {p}")

        # real midnight on a loaded chunk
        D = (120, 168)  # chunk 7,10
        at(*D, "strip all 40")
        d_before = ore(*D)[0]
        rcon("time set 17950")
        daylight(True)
        time.sleep(8)
        daylight(False)
        d_after = ore(*D)[0]
        logged = "midnight #0 done" in open(LOG, errors="replace").read()
        check("real midnight restores ore by itself", d_after > d_before and logged, f"{d_before} -> {d_after}")

        # nether
        rcon("execute in minecraft:the_nether run forceload add 0 0 15 15")
        time.sleep(4)
        nprof = rcon("execute in minecraft:the_nether run orerecovery profiles")
        check("learned nether ores (netherrack)", "nether_quartz_ore" in nprof and "netherrack" in nprof)
        at(8, 8, "strip all 40", "minecraft:the_nether")
        p = placed(at(8, 8, "night 3", "minecraft:the_nether"))
        n, exp = buried("minecraft:the_nether")
        check("nether restore, buried", p > 0 and exp == 0, f"placed {p}, exposed {exp}")

        saved = ore(*A)
        rcon("save-all flush")
    finally:
        stop_server(proc)

    # persistence
    global _conn
    _conn = None
    proc = start_server(append=True)
    try:
        time.sleep(4)
        check("data survives restart", ore(*A) == saved, f"{saved} -> {ore(*A)}")
    finally:
        stop_server(proc)

    errors = [l for l in open(LOG, errors="replace").read().splitlines()
              if re.search(r"Exception|/ERROR\]", l) and "LanServerPinger" not in l]
    check("no errors in server log", not errors, errors[0][:160] if errors else "")
    bad = [r for r in results if not r[1]]
    print(f"\n{BUILD}: {len(results) - len(bad)}/{len(results)} passed")
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
