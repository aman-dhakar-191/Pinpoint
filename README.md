# Pinpoint

A map app for Android, built on Google's
[Navigation SDK](https://developers.google.com/maps/documentation/navigation/android-sdk), which
also draws the map.

![A dropped pin with Start, friends sharing live with a stop, and the meetup planner](docs/images/screens.jpg)

<p align="center">
  <img src="docs/images/regroup.gif" alt="Friends heading to the leader's stop until everyone is here" width="300">
</p>

The pictures are drawn from the app's Compose code and strings on a plain sketch map, not taken
on a phone (the real app shows Google's map); names, places and distances in them are made up.
For the full product overview (who it's for, every feature, architecture, permissions and
privacy, known limits) see **[PRODUCT.md](PRODUCT.md)**.

- Shows where you are (blue dot, re-center button), asking for location permission.
- Search for a place, tap a named place on the map, or long-press anywhere to drop a pin. The pin
  shows the place's name, address and distance; **Start** gives turn-by-turn navigation.
- Recent destinations show when you open search (kept on the phone only).
- **Saved places**: Home, Work and places of your own, saved from a pin (**Save**) or by searching
  from **Add home** / **Add work**. They show at the top of search; the arrow starts navigation in
  one tap, and the menu renames, changes or removes them. Kept on the phone only.
- **Travel mode**: Car, Two-wheeler or Walk, picked on the pin card before **Start** and
  remembered. Cycling is left out because Google doesn't offer cycling routes in India.
- **Live Updates**: on Android 16, navigation (next turn, distance to it, time left) and live
  sharing show as Live Updates, a chip in the status bar. Older Android shows them as ordinary
  ongoing notifications. Whether a phone maker's own island (such as Xiaomi's) picks them up is
  up to the phone.
- **Friends**: start sharing for 15 minutes, 1 hour or 4 hours and send the link (it opens
  Pinpoint when tapped, in WhatsApp too), show a QR code to someone next to you, or scan or enter
  a code a friend sent. A group can have up to 10 people, and everyone sees everyone on the map.
  Each row shows how far away that person is, when they'll arrive where they're heading, and
  when you'll reach them. You can **Follow** anyone, **Meet in the middle** (a point that moves
  as the group moves), or navigate to a place; the others see where you're heading and your
  route, and can **Go there too**.
  - **Stops**: anyone can put up a stop (where they are or at the pin, with a reason such as
    Fuel), and everyone sees it on the map and gets a notification. The leader's stop (the
    person who started the group) shows who has reached it, in the order they got there, and who
    is still coming, with a notification as each person arrives. The leader can mark a stop as
    the last one, and the group then ends by itself 2 minutes after everyone is in.
  - **Max gap**: the leader can pick how far anyone may drift (500 m to 10 km). When someone goes
    further from the leader than that, both of them get a notification.
  - **Regroup**: once anyone is heading to a place, or the leader has a stop up, **Meet halfway**
    becomes **Regroup**. It takes you to the leader's stop; with no stop yet, the leader puts one
    up where they are, and anyone else asks them to.
  - **Routes**: everyone sees everyone else's route and destination, the leader included, each
    person in their own colour (the dot by their name in the card).
  - **Status**: a one-tap line such as "5 min away" or "Stuck in traffic", or your own words, that
    the group sees for 30 minutes.
  - **Battery**: everyone sees each other's battery level, and the group is told when someone's
    phone drops to 15% while not charging.
  - **SOS**: once at least one friend has joined, the sharing card shows a **Hold for SOS**
    button. Hold it for 2 seconds to pin where you are for the whole group with an urgent
    notification (a short tap only shows a hint). It only alerts the group, not emergency services.
  - Gap alerts, arrivals and the rest are worked out on each phone from what it already
    receives, and they work with Pinpoint in the background while you share.
- **Meetup**: plan where to meet without anyone sharing their location. Add where each friend
  is coming from (search, a saved place, the dropped pin, or a long-press on the map), pick a
  café, restaurant, mall or park, and Pinpoint shows the best three near the middle: picked so
  nobody has much further to go than the others, with well-rated places winning close calls,
  and each person's distance as the crow flies. **Show** draws each person's road route to that
  spot in their own colour, with their travel time in the card's travel mode. **Go** navigates
  there, **Share** sends it.
- **Saved places** also show as chips under the search bar: a tap shows the place, Start goes.
- Package: `io.github.amandhakar.pinpoint`
- Kotlin, Jetpack Compose, Navigation SDK 7.9 (8.x needs AGP 9)
- Android 8.0 (API 26) or newer

The Navigation SDK replaces the Maps SDK, so the app must not also depend on
`play-services-maps` (the build excludes it everywhere).

## Google Maps API key

The map needs a key from Google Cloud. The key is never committed: builds read it from
`MAPS_API_KEY`, and the app shows a "No Maps API key in this build" card when a build has none.

1. In the [Google Cloud console](https://console.cloud.google.com/), create a project (or pick
   one) and **turn on billing** for it. The Maps SDK doesn't serve maps without billing, even
   within the free monthly allowance.
2. Enable **Maps SDK for Android** and **Navigation SDK** (*APIs & Services → Library*).
3. Create an API key (*APIs & Services → Credentials → Create credentials → API key*).
   Restrict it to *Android apps*, package `io.github.amandhakar.pinpoint` with the SHA-1 of
   the release signing key (and of your debug key if you build locally), and to the
   *Maps SDK for Android* and *Navigation SDK* APIs. Without the Navigation SDK on the key, the
   map shows but **Start** says the key isn't allowed to navigate.

### Navigation cost

Google bills the Navigation SDK per destination: every time the app sets a destination (each
**Start**) is one billable request, including "no route found". Starting guidance and rerouting
on the way are free. As of November 2026 the first 1,000 destinations a month are free, then
US$25 per 1,000 (see Google's
[Navigation SDK billing page](https://developers.google.com/maps/documentation/navigation/android-sdk/pricing)).
The first **Start** shows Google's Navigation terms, which have to be accepted on the phone.
### Place search

Search uses **Places API (New)** with the same key. Enable it in the Cloud project and add it to
the key's API restrictions. Typing sends autocomplete requests and picking a result asks only for
its location (Place Details Essentials); as of November 2026 each has 10,000 free requests a
month. Without Places on the key, search falls back to Android's built-in geocoder, which is free
but finds fewer shops and landmarks. Pin names and addresses always come from Android's geocoder,
and tapping a named place on the map costs nothing.

Meetup spots use Places Nearby Search, once when you tap **Find spots** (twice if the first
search finds fewer than three places). It asks for
ratings, which Google bills as Nearby Search Enterprise, with fewer free requests a month than
search (1,000 as of November 2026). Without Places on the key, meetup spots say so and the rest
of the app works as before.

Meetup routes use the **Routes API**, Compute Routes Essentials only (10,000 free a month as of
November 2026): one request per person each time you tap **Show** on a spot or settle on a new
travel mode on its card, with no traffic, waypoints or tolls. Two-wheeler routing is an Enterprise
feature (1,000 free), so two-wheeler uses car routes unless you turn on exact two-wheeler routes.
Answers are kept while the app is open. Enable the Routes API in the Cloud project and add it to
the key's API restrictions. Without it, the card says so and everything else works.

To keep costs down, the Meetup sheet's Settings turn spot suggestions and routes off, and each
phone stops for the day after 10 spot searches and 60 route requests. As a backstop, set daily
quotas in the Cloud console (Routes API and Places API (New), *Quotas & system limits*): about
300 route requests and 30 nearby searches a day keep both inside their free monthly allowance.

4. Use it:
   - **Releases:** add it to this repo as the secret `MAPS_API_KEY`
     (*Settings → Secrets and variables → Actions*). The Release workflow stops if it's missing.
   - **Local builds:** add `MAPS_API_KEY=your-key` to `local.properties` (git ignores that file).

## Firebase (Friends)

Live locations go through Firebase: anonymous sign-in and a Realtime Database. Nothing is shared
until someone taps **Start and send code** or **Join and share**, a notification with a Stop
button shows while it's on, and it stops by itself when the time runs out.

1. Create a Firebase project and add an Android app with package `io.github.amandhakar.pinpoint`.
2. *Authentication → Sign-in method*: enable **Anonymous**.
3. *Realtime Database → Create database* (Singapore), in locked mode, then paste
   [`firebase/database.rules.json`](firebase/database.rules.json) into its **Rules** tab and
   publish. The rules let only someone with a session's code read it, only until it ends, and
   let each person write only their own location, plan (where they're heading, the route and
   their arrival time), stop, arrival, status and SOS, and let only the leader change the
   group's settings or set a last stop. Publish them again whenever this file changes: Pinpoint
   0.7 needs the version with `arrivals`, `status` and `sos`, and says so when starting or
   joining if the database still has older rules.
4. Download `google-services.json` and add its whole contents as the repo secret
   `GOOGLE_SERVICES_JSON`. Never commit the file (git ignores it). Builds without it leave the
   person button out; the Release workflow stops if it's missing.

Each code is 10 random characters and is the only way into a session. When the person who
started it stops, the session is deleted. Sessions that end by running out stay in the database
but can't be read any more; delete old ones in the console if you like.

### Live navigation cost

Following a friend or a meeting point sets a new destination when the target moves, and each
one is a billable Navigation SDK destination. Pinpoint only moves the route when the target has
moved at least 100 m and at least 2 minutes have passed, and at most 30 times in one trip. When
both people follow each other or meet halfway, both phones navigate, so both count. Firebase stays within its free Spark
plan for this kind of use.

## Releases

Releases work like the other apps in
[private-app-store](https://github.com/aman-dhakar-191/private-app-store): GitHub Releases is the
backend, and the store picks up new versions from here.

### One-time setup

Create the signing key with
[android-keystore-generator](https://github.com/aman-dhakar-191/android-keystore-generator)
(private). Go to *Actions → Generate signing key → Run workflow* and set `target_repo` to
`aman-dhakar-191/Pinpoint`. This writes the four secrets the Release workflow reads straight
into this repo:

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | the keystore, base64 |
| `KEYSTORE_PASSWORD` | the keystore password |
| `KEY_ALIAS` | the key alias |
| `KEY_PASSWORD` | the key password |

`target_repo` needs that repo's `TARGET_REPO_TOKEN` to have *Secrets: read and write* on
Pinpoint. Without it, add the values from `secrets.txt` here by hand. Download the encrypted
archive from the run within a day and back it up: every update must be signed with the same key,
so losing it means everyone has to uninstall and reinstall.

Also add `MAPS_API_KEY` (above). Optionally add `STORE_DISPATCH_TOKEN` (see the store's
[publishing guide](https://github.com/aman-dhakar-191/private-app-store/blob/main/docs/publishing-an-app.md))
so a release shows in the store right away instead of at the next index run.

### Each release

**Actions → Release → Run workflow** on `main`, then pick **patch**, **minor** or **major**.
The workflow finds the latest `vX.Y.Z` tag, runs the tests, builds a signed APK, and publishes
the release. The first release starts from `0.0.0`, so pick **minor** to get `0.1.0`.
`versionCode` is `major × 1000000 + minor × 1000 + patch`.

The [Android workflow](.github/workflows/android.yml) runs lint, the unit tests and a debug build
on every pull request and on `main`, and keeps the debug APK as a build artifact.

## Building locally

Needs JDK 17 and the Android SDK.

```sh
./gradlew lintDebug testDebugUnitTest assembleDebug
```
