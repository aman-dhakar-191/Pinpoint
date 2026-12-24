#!/usr/bin/env python3
"""Builds Tell the driver's offline road landmarks for one city from an OpenStreetMap extract.

Reads a .osm.pbf (already cut to the city's box) and writes the same JSON shape the Overpass API
answers with ({"elements": [...]}), so the app reads it with the same code (Landmarks.parseOverpass).
Keeps what the app's Overpass query asks for: roads whose name says flyover/bridge/underpass or that
have a bridge:name, stations, bus stations and stops, police stations, named junctions and signals,
and named places linked to Wikidata.

    python3 scripts/build-landmarks.py city.osm.pbf out.json --bbox 17.20,78.20,17.65,78.75 --name Hyderabad
"""
import argparse
import datetime
import json
import re
import sys

import osmium

ROAD_WORDS = re.compile(r"flyover|fly over|bridge|\bROB\b|\bRUB\b|underpass|skyway", re.I)
KEEP_TAGS = {
    "name", "name:en", "name:te", "name:hi", "bridge:name", "bridge:name:en", "bridge:name:te", "bridge:name:hi",
    "highway", "railway", "public_transport", "station", "subway", "network", "operator", "bus", "train",
    "amenity", "junction", "wikidata", "wikipedia", "religion", "shop", "leisure", "tourism", "historic",
}


# A metro pillar as OpenStreetMap writes it: "Pillar A1080", "Metro Pillar No. C1450", or a bare "B123" ref.
PILLAR = re.compile(r"pillar|పిల్లర్|^\s*[ABC]\s*[-.]?\s*\d{1,4}\s*$", re.I)


def wanted(tags, is_way):
    t = {k: v for k, v in tags}
    if any(PILLAR.search(t.get(k, "")) for k in ("name", "name:en", "ref")) or t.get("bridge:support") in ("pillar", "pier"):
        t["x-pillar-survey"] = "yes"
        return t
    name = t.get("name")
    highway = t.get("highway")
    if is_way and highway and (("bridge:name" in t) or (name and ROAD_WORDS.search(name))):
        return t
    if not name:
        return None
    if t.get("railway") == "station" or t.get("public_transport") == "station":
        return t
    if t.get("amenity") in ("bus_station", "police"):
        return t
    if not is_way and (highway in ("bus_stop", "traffic_signals") or "junction" in t):
        return t
    if "wikidata" in t and not highway and "place" not in t and not (is_way and ("boundary" in t or "landuse" in t)):
        return t
    return None


def slim(t):
    if "x-pillar-survey" in t:
        return t
    return {k: v for k, v in t.items() if k in KEEP_TAGS}


class Handler(osmium.SimpleHandler):
    def __init__(self):
        super().__init__()
        self.elements = []

    def node(self, n):
        t = wanted(n.tags, False)
        if t is None or not n.location.valid():
            return
        self.elements.append({"type": "node", "lat": round(n.location.lat, 6), "lon": round(n.location.lon, 6), "tags": slim(t)})

    def way(self, w):
        t = wanted(w.tags, True)
        if t is None:
            return
        geometry = []
        for nd in w.nodes:
            if nd.location.valid():
                geometry.append({"lat": round(nd.location.lat, 6), "lon": round(nd.location.lon, 6)})
        if not geometry:
            return
        self.elements.append({"type": "way", "geometry": geometry[:200], "tags": slim(t)})


def main():
    p = argparse.ArgumentParser()
    p.add_argument("pbf")
    p.add_argument("out")
    p.add_argument("--bbox", required=True, help="south,west,north,east")
    p.add_argument("--name", required=True)
    a = p.parse_args()
    s, w, n, e = (float(x) for x in a.bbox.split(","))
    h = Handler()
    h.apply_file(a.pbf, locations=True)
    out = {
        "name": a.name,
        "bbox": [s, w, n, e],
        "built": datetime.date.today().isoformat(),
        "source": "OpenStreetMap contributors, ODbL",
        "elements": h.elements,
    }
    with open(a.out, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
    kinds = {}
    for el in h.elements:
        tg = el["tags"]
        k = "road" if el["type"] == "way" and "highway" in tg else (tg.get("highway") or tg.get("railway") or tg.get("amenity") or "wikidata")
        kinds[k] = kinds.get(k, 0) + 1
    print(f"{len(h.elements)} landmarks: {kinds}", file=sys.stderr)


if __name__ == "__main__":
    main()
