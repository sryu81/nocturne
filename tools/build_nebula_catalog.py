#!/usr/bin/env python3
"""Builds the app's bundled nebula catalogue asset from VizieR tables.

KStars on the rig ships only OpenNGC (NGC + IC), so Sharpless, Lynds, van den Bergh and Barnard
objects are bundled in the APK instead (app/src/main/assets/catalogs/nebulae.tsv) and searched,
timed and slewed to on the phone (see BundledCatalog.kt).

Run on the laptop, never on the Pi (rig uplink is a metered SIM):

    python3 tools/build_nebula_catalog.py --download <raw-dir>   # fetch the five VizieR tables
    python3 tools/build_nebula_catalog.py <raw-dir>              # write the asset

Sources (J2000 positions computed by VizieR, `_RAJ2000`/`_DEJ2000`):
    VII/20   Sharpless 1959, HII regions          -> "Sh2-155"   type 5 (gaseous nebula)
    VII/9    Lynds 1965, bright nebulae           -> "LBN 437"   type 5
    VII/21   van den Bergh 1966, reflection neb.  -> "vdB 142"   type 5
    VII/220A Barnard 1927, dark objects           -> "B 33"      type 15 (dark nebula)
    VII/7A   Lynds 1962, dark nebulae             -> "LDN 1622"  type 15

Types are KStars SkyObject::TYPE values, so the app's type chips treat them like KStars objects.

Output: tab-separated, one object per line, no header:
    id  aliases(;-separated)  type  ra_deg  dec_deg  size_arcmin  cross_id
"""
import math
import pathlib
import sys
import urllib.request

# cdsarc/vizier.cds.unistra.fr refuses scripted asu-tsv queries; the CfA mirror serves the same data.
MIRROR = "https://vizier.cfa.harvard.edu/viz-bin/asu-tsv"
TABLES = {"sh2": "VII/20", "lbn": "VII/9", "vdb": "VII/21", "barnard": "VII/220A", "ldn": "VII/7A"}
OUT = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/catalogs/nebulae.tsv"


def download(raw: pathlib.Path) -> None:
    raw.mkdir(parents=True, exist_ok=True)
    for key, source in TABLES.items():
        url = f"{MIRROR}?-source={source}&-out.all&-out.add=_RAJ2000,_DEJ2000&-out.max=unlimited&-oc.form=d"
        (raw / f"{key}.tsv").write_bytes(urllib.request.urlopen(url, timeout=120).read())
        print("fetched", key)


def rows(path: pathlib.Path):
    """Rows of the first table in a VizieR asu-tsv file, as dicts keyed by column name."""
    header = None
    seen_units = 0
    for line in path.read_text(encoding="latin-1").splitlines():
        if line.startswith("#"):
            if header is not None and line.startswith("#Table"):
                return  # a second table (e.g. Barnard's notes) follows: stop
            continue
        if not line.strip():
            continue
        cells = [c.strip() for c in line.split("\t")]
        if header is None:
            header = cells
            continue
        if seen_units < 2:  # units line, then the dashes line
            seen_units += 1
            continue
        yield dict(zip(header, cells))


def num(s: str):
    try:
        return float(s)
    except (TypeError, ValueError):
        return None


def fmt(x) -> str:
    return "" if x is None else f"{x:.1f}"


def build(raw: pathlib.Path) -> list[str]:
    out = []

    def add(oid, aliases, typ, r, size, cross=""):
        ra, de = num(r.get("_RAJ2000")), num(r.get("_DEJ2000"))
        if ra is None or de is None or not oid.split(" ")[-1].split("-")[-1]:
            return  # no position, or an unnumbered appendix entry (LDN has a few)
        if size is not None and size <= 0:
            size = None
        out.append("\t".join([oid, ";".join(aliases), str(typ), f"{ra:.4f}", f"{de:.4f}", fmt(size), cross]))

    for r in rows(raw / "sh2.tsv"):
        n = r["Sh2"]
        add(f"Sh2-{n}", [f"Sh 2-{n}", f"SH2 {n}"], 5, r, num(r.get("Diam")))
    for r in rows(raw / "lbn.tsv"):
        n = r["Seq"]
        cross = r.get("Name", "")
        cross = cross if cross.split(" ")[0] in ("NGC", "IC") else ""
        add(f"LBN {n}", [], 5, r, num(r.get("Diam1")), cross)
    for r in rows(raw / "vdb.tsv"):
        n = r["VdB"]
        rad = num(r.get("BRadMax"))
        add(f"vdB {n}", [f"VdB {n}"], 5, r, None if rad is None else 2 * rad)
    for r in rows(raw / "barnard.tsv"):
        n = r["Barn"]
        add(f"B {n}", [f"Barnard {n}"], 15, r, num(r.get("Diam")))
    for r in rows(raw / "ldn.tsv"):
        n = r["LDN"]
        area = num(r.get("Area"))  # square degrees -> equal-area circle's diameter in arcmin
        add(f"LDN {n}", [f"L {n}"], 15, r, None if area is None else 2 * math.sqrt(area / math.pi) * 60)
    return out


def main() -> None:
    if len(sys.argv) == 3 and sys.argv[1] == "--download":
        download(pathlib.Path(sys.argv[2]))
        return
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    lines = build(pathlib.Path(sys.argv[1]))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"{len(lines)} objects -> {OUT}")


if __name__ == "__main__":
    main()
