#!/usr/bin/env python3
"""Validate the Immich response fixtures used by the DTO parsing tests against Immich's OpenAPI spec.

The Kotlin tests (ImmichV4ParsingTest) prove the app can parse the fixtures. This script proves the
fixtures still look like what the server sends. Run it against a newer Immich release to see which
fixtures (and so which DTOs) a server upgrade affects:

    pip install jsonschema==4.26.0
    python3 scripts/check_immich_fixtures.py --ref v4.0.0          # a tag or branch of immich-app/immich
    python3 scripts/check_immich_fixtures.py --spec path/to/immich-openapi-specs.json
    python3 scripts/check_immich_fixtures.py --ref v4.0.0 --dir /tmp/immich-live  # captured responses

Needs an OpenAPI 3.1 spec (Immich v4 or later).
"""
import argparse
import json
import sys
import urllib.request
from pathlib import Path

from jsonschema import Draft202012Validator
from referencing import Registry, Resource
from referencing.jsonschema import DRAFT202012

FIXTURES = Path(__file__).resolve().parent.parent / "app/src/test/resources/immich-v4"
SPEC_URL = "https://raw.githubusercontent.com/immich-app/immich/{ref}/open-api/immich-openapi-specs.json"

# fixture file -> response schema ("[]" = JSON array of that schema)
SCHEMAS = {
    "server-ping.json": "ServerPingResponse",                     # GET  /api/server/ping
    "auth-validate-token.json": "ValidateAccessTokenResponseDto", # POST /api/auth/validateToken
    "albums.json": "AlbumResponseDto[]",                          # GET  /api/albums
    "album-detail.json": "AlbumResponseDto",                      # GET  /api/albums/{id}
    "timeline-buckets.json": "TimeBucketsResponseDto[]",          # GET  /api/timeline/buckets
    "timeline-bucket.json": "TimeBucketAssetResponseDto",         # GET  /api/timeline/bucket
    "asset-detail-image.json": "AssetResponseDto",                # GET  /api/assets/{id}
    "asset-detail-video.json": "AssetResponseDto",
    "memories.json": "MemoryResponseDto[]",                       # GET  /api/memories
    "people.json": "PeopleResponseDto",                           # GET  /api/people
    "search-metadata.json": "SearchResponseDto",                  # POST /api/search/metadata
    "search-smart.json": "SearchResponseDto",                     # POST /api/search/smart
    "search-explore.json": "SearchExploreResponseDto[]",          # GET  /api/search/explore
    "search-suggestions-city.json": "string[]",                   # GET  /api/search/suggestions
}


def drop_regex_patterns(node):
    # Immich's spec uses JS-only regex syntax (e.g. \p{...}) that Python's re rejects; formats and
    # types are still checked.
    if isinstance(node, dict):
        if isinstance(node.get("pattern"), str):
            del node["pattern"]
        for value in node.values():
            drop_regex_patterns(value)
    elif isinstance(node, list):
        for value in node:
            drop_regex_patterns(value)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--ref", help="immich-app/immich tag or branch, e.g. v4.0.0")
    source.add_argument("--spec", type=Path, help="local immich-openapi-specs.json")
    parser.add_argument("--dir", type=Path, default=FIXTURES,
                        help="folder of responses to check (default: the test fixtures)")
    args = parser.parse_args()
    folder = args.dir

    if args.spec:
        spec = json.loads(args.spec.read_text())
    else:
        with urllib.request.urlopen(SPEC_URL.format(ref=args.ref), timeout=60) as resp:
            spec = json.load(resp)
    print(f"Immich spec version {spec['info']['version']}")
    drop_regex_patterns(spec)
    registry = Registry().with_resource("urn:immich", Resource.from_contents(spec, default_specification=DRAFT202012))
    schemas = spec["components"]["schemas"]

    unlisted = sorted(p.name for p in folder.glob("*.json") if p.name not in SCHEMAS)
    if unlisted:
        print(f"Fixtures with no schema mapping in {Path(__file__).name}: {', '.join(unlisted)}")
        return 1

    failures = 0
    for name, schema_name in SCHEMAS.items():
        if not (folder / name).exists():
            print(f"skip {name}: not in {folder}")
            continue
        base = schema_name.removesuffix("[]")
        if base != "string" and base not in schemas:
            print(f"FAIL {name}: schema {base} no longer exists")
            failures += 1
            continue
        item = {"type": "string"} if base == "string" else {"$ref": f"urn:immich#/components/schemas/{base}"}
        schema = {"type": "array", "items": item} if schema_name.endswith("[]") else item
        errors = list(Draft202012Validator(schema, registry=registry).iter_errors(json.loads((folder / name).read_text())))
        if errors:
            failures += 1
            print(f"FAIL {name} ({schema_name})")
            for err in errors[:10]:
                print(f"     at {'/'.join(map(str, err.absolute_path)) or '<root>'}: {err.message[:300]}")
        else:
            print(f"ok   {name}")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
