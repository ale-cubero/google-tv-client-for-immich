# Immich v4 response fixtures

Sample responses for every endpoint the app calls, used by `ImmichV4ParsingTest`. They are written
by hand to the **Immich v4.0.0** OpenAPI spec (not captured from a live server) and include the
v4 edge cases the app has to survive: `null` person names and thumbnail paths, `null` album
descriptions, integer-millisecond `duration`, `nextCursor` in search results, birthday memories.

`scripts/check_immich_fixtures.py` checks these files against the spec; CI runs it against v4.0.0
on every push and against the latest Immich release every week.

When a new Immich release breaks that check: update the failing fixture to the new shape, then
run `./gradlew testDebugUnitTest` to see whether the app's DTOs still parse it.
