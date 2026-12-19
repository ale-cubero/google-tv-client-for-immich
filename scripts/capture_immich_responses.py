#!/usr/bin/env python3
"""Capture real responses from an Immich server for every endpoint the app calls.

The output files have the same names as the fixtures in app/src/test/resources/immich-v4, so they
can be checked against the spec and decoded by the app's DTOs:

    python3 scripts/capture_immich_responses.py --server https://demo.immich.app \\
        --email demo@immich.app --password demo --out /tmp/immich-live
    python3 scripts/check_immich_fixtures.py --ref v4.0.0 --dir /tmp/immich-live
    ./gradlew testDebugUnitTest -Pimmich.responses.dir=/tmp/immich-live

Only use an account you can afford to expose: the login token is held in memory only. Every call
is a read; the POSTs are login plus the same read-only search/validate calls the app makes.
"""
import argparse
import datetime
import json
import sys
import urllib.parse
import urllib.request
from pathlib import Path


def main() -> int:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--server", required=True)
    p.add_argument("--email", required=True)
    p.add_argument("--password", required=True)
    p.add_argument("--out", type=Path, required=True)
    a = p.parse_args()
    base = a.server.rstrip("/") + "/api/"
    a.out.mkdir(parents=True, exist_ok=True)
    token = None

    def call(method, path, body=None, query=None):
        url = base + path + ("?" + urllib.parse.urlencode(query) if query else "")
        req = urllib.request.Request(url, method=method, data=None if body is None else json.dumps(body).encode())
        req.add_header("Accept", "application/json")
        if body is not None:
            req.add_header("Content-Type", "application/json")
        if token:
            req.add_header("Authorization", f"Bearer {token}")
        with urllib.request.urlopen(req, timeout=60) as r:
            return json.load(r)

    def save(name, data):
        (a.out / name).write_text(json.dumps(data, indent=2) + "\n")
        print(f"saved {name}")

    print("server version:", call("GET", "server/version"))
    token = call("POST", "auth/login", {"email": a.email, "password": a.password})["accessToken"]

    save("server-ping.json", call("GET", "server/ping"))
    save("auth-validate-token.json", call("POST", "auth/validateToken"))
    albums = call("GET", "albums")
    save("albums.json", albums)
    if albums:
        save("album-detail.json", call("GET", f"albums/{albums[0]['id']}"))
    buckets = call("GET", "timeline/buckets")
    save("timeline-buckets.json", buckets)
    if buckets:
        save("timeline-bucket.json", call("GET", "timeline/bucket", query={"timeBucket": buckets[0]["timeBucket"]}))
    images = call("POST", "search/metadata", {"type": "IMAGE", "size": 5})
    videos = call("POST", "search/metadata", {"type": "VIDEO", "size": 5})
    save("search-metadata.json", images)
    for name, res in (("asset-detail-image.json", images), ("asset-detail-video.json", videos)):
        items = res["assets"]["items"]
        if items:
            save(name, call("GET", f"assets/{items[0]['id']}"))
    save("search-smart.json", call("POST", "search/smart", {"query": "beach", "size": 5}))
    save("memories.json", call("GET", "memories", query={"for": datetime.date.today().isoformat()}))
    save("people.json", call("GET", "people", query={"size": 50}))
    save("search-explore.json", call("GET", "search/explore"))
    save("search-suggestions-city.json", call("GET", "search/suggestions", query={"type": "city"}))
    return 0


if __name__ == "__main__":
    sys.exit(main())
