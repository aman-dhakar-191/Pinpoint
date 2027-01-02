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
- **From**: a pin's card has a start for the route preview (My location, a saved or recent place,
  or a search). **Preview route** draws the road route and shows its time and distance, without
  live traffic; each new one counts against Meetup's 60 routes a day. Turn-by-turn still guides
  from where the phone is.
- Recent destinations show when you open search (kept on the phone only).
- **Saved places**: Home, Work and places of your own, saved from a pin (**Save**) or by searching
  from **Add home** / **Add work**. They show at the top of search; the arrow starts navigation in
  one tap, and the menu renames, changes or removes them. Kept on the phone only.
- **Travel mode**: Car, Two-wheeler or Walk, picked on the pin card before **Start** and
  remembered. Cycling is left out because Google doesn't offer cycling routes in India.
- **Spoken turns** with the distance ("In 130 metres, turn left onto Road No. 2", then "Turn left
  now"), in the phone's language, with the lane to keep to where Google knows it. The **mute** button on the navigation screen turns the voice off
  for this and later trips, and shows **Muted** while it's off.
- **Mini window**: going home or to another app while navigating shrinks Pinpoint to a
  picture-in-picture window with the next turn, its distance and the time left.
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
  - **SOS (experimental, off by default)**: turn it on under **SOS (beta)** in the sharing card.
    Once at least one friend has joined, the card shows a **Hold for SOS** button. Hold it for 2
    seconds to pin where you are for the whole group with an alarm-style alert that sounds even
    with the ringer on silent (a short tap only shows a hint). You see how many of the group's
    phones it reached. With no internet it goes out once you're back online, and Pinpoint texts
    up to 5 people you pick (by itself in the private store build, through your messaging app in
    a Play build). It only alerts the group and those people, never emergency services. See
    [Experimental SOS](#experimental-sos).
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
- **Map links**: Pinpoint is in Android's "Open with" list for `geo:` links, like an event's
  location in Google Calendar. The place opens with its pin card, ready for **Start**; an address
  with no spot is searched and the best match opens. Google Maps web links (`maps.google.com`,
  `google.com/maps`, `maps.app.goo.gl`) work too, but Android opens those in Google Maps unless
  you add them under *Android settings → Apps → Pinpoint → Open by default*.
- **Tell the driver**: on any pin card, for an auto, Rapido or cab driver who asks "where
  exactly?". Pinpoint finds the best-known spot within 450 m (a flyover, bridge, metro or railway
  station, mall, theatre, temple or named junction) and a ready line such as *"Balanagar Flyover,
  then 200 m left, Maithri Theatre"* in English, Telugu or Hindi. **Show big** puts it full screen
  for the driver to read, **Speak** reads it out (needs a text-to-speech voice for the language),
  **Copy** copies it. Left and right assume you reach the landmark from where you are now; with no
  location it says north, east and so on. Up to three other landmarks are listed to pick from.
  **Mark a landmark on the map** (long-press it, or tap a named place, then name it) keeps it for
  good: it comes first for any destination within 450 m, with the way from it worked out like any
  other. Your saved places near the destination are offered too, and you can still type what to
  say for one place ("Behind Ratnadeep supermarket"). A landmark you show or say to a driver ranks
  first near there next time. See [Landmarks](#landmarks-tell-the-driver).
- **Metro pillar numbers**: search "pillar C1440" (or just "C1440") to drop a pin on that pillar,
  and Tell the driver offers the nearest pillar for places along a metro line, first when it's
  within 60 m. Pillars come from Google Places, which lists many Hyderabad pillars but not all;
  OpenStreetMap has none. A number Google doesn't have isn't guessed: mark it on the map as your
  own landmark and search finds it.
- **AI agents** (off by default, gear in the search bar): agent apps can find places, list and
  save places (`save_place`), get travel time and distance (`route_eta`, no live traffic; it
  counts against Meetup's 60 routes a day), get the landmark and line to tell a driver
  (`landmark_for`), look up a place's rating, hours, phone, website and reviews (`place_details`),
  find food, chai, fuel, toilets or a stay on the way (`find_stops`, counts against the 20 stop
  searches a day), plan through stops (`route_eta` with `stops`), get navigation ready with or
  without stops, say where you are and text your location.
- **Place photos and details**: a known place's card (a tapped place on the map, a search result,
  a meetup spot or a place saved from one) shows its photos (tap for full screen) and rating, open
  now and closing time, with **More about this place** for the description, hours, phone, website,
  price and recent reviews. See [Place details](#place-details).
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
but finds fewer shops and landmarks. Dropped pins are named by Android's geocoder, which is free;
a known place's card also asks for its details (see [Place details](#place-details)).

Meetup spots use Places Nearby Search, once when you tap **Find spots** (twice if the first
search finds fewer than three places). It asks for
ratings, which Google bills as Nearby Search Enterprise, with fewer free requests a month than
search (1,000 as of November 2026). Without Places on the key, meetup spots say so and the rest
of the app works as before.

### Place details

When a known place's card opens, one Place Details request asks for what the card shows: rating,
hours, phone, website, price, description, reviews and photo references, with a field mask. The
description and reviews make it bill as **Place Details Enterprise + Atmosphere** (1,000 free a
month as of December 2026). Each photo on screen is one **Place Photo** request, billed as Place
Details Photos (1,000 free a month), fetched once at a size that serves both the card and full
screen. Nothing is fetched for search results or dropped pins, each place and photo is kept in
memory while the app runs, and Pinpoint caps both at 30 a day per phone (under 1,000 a month).
Google's terms don't allow keeping these on the phone, so nothing is saved; only place ids are.

Meetup routes use the **Routes API**, Compute Routes Essentials only (10,000 free a month as of
November 2026): one request per person each time you tap **Show** on a spot or settle on a new
travel mode on its card, with no traffic, waypoints or tolls. Two-wheeler routing is an Enterprise
feature (1,000 free), so two-wheeler uses car routes unless you turn on exact two-wheeler routes.
Answers are kept while the app is open. Enable the Routes API in the Cloud project and add it to
the key's API restrictions. Without it, the card says so and everything else works.

### Landmarks (Tell the driver)

Two sources, asked side by side:

- **Places Nearby Search** (popular malls, theatres, temples, stations, hospitals, colleges, parks
  within 650 m), ranked by review count, since a place with 20,000 reviews is one drivers know.
  It asks for review counts, so it bills as Nearby Search Enterprise like Meetup spots; each phone
  stops after 20 a day.
- Google names lose an advert after a bar ("RNC Hospitals | Best Hospital in…" becomes "RNC
  Hospitals"). Police stations and petrol pumps count as landmarks too.
- **OpenStreetMap** through the public [Overpass API](https://wiki.openstreetmap.org/wiki/Overpass_API)
  (free, no key): flyovers, bridges and underpasses (roads whose name says so, or with a
  `bridge:name`), metro and railway stations, bus stations and stops, named junctions and
  signals, and anything linked to Wikidata. Its Telugu and Hindi names are used in those lines.

The public Overpass servers are often full or broken (seen from a phone in December 2026: one at
capacity, two with a missing database), so for **Hyderabad** the road landmarks ship inside the app
(`app/src/main/assets/landmarks/hyderabad.json`, about 1,700 landmarks, 0.5 MB) and Overpass is
only asked about places outside it. The file is built from Geofabrik's OpenStreetMap extract by
the **Landmarks data** workflow (*Actions → Landmarks data → Run workflow*), which commits it to
the branch it runs on; run it now and then to pick up map edits. Another city needs its box and
name added to the workflow. Data © OpenStreetMap contributors, ODbL.

Each answer covers a grid cell of about 220 m and is kept on the phone for 30 days, so going to
the same place, or one close by, asks neither again. The public Overpass server limits requests;
when it says it's busy Pinpoint tries a mirror and leaves it alone for a minute. A slow answer
keeps loading for up to 30 seconds after the screen or agent stops waiting, and fills the cache
for the next ask. A landmark
scores its fame (review count, or a fixed score for a flyover or station, plus a bit for a
Wikidata link) minus one point per 200 m from the destination; ones you've shown a driver and
your saved places get three more, and landmarks you marked five more. The destination itself is left out by name.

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
   joining if the database still has older rules. Pinpoint 0.8's SOS needs the version with
   `sosSeen` and `flags`; with older rules the SOS still reaches the group, but can't show how
   many phones it reached.
4. Download `google-services.json` and add its whole contents as the repo secret
   `GOOGLE_SERVICES_JSON`. Never commit the file (git ignores it). Builds without it leave the
   person button out; the Release workflow stops if it's missing.

Each code is 10 random characters and is the only way into a session. When the person who
started it stops, the session is deleted. Sessions that end by running out stay in the database
but can't be read any more; delete old ones in the console if you like.

### Experimental SOS

SOS is behind two switches, so it can be turned off without touching the rest of the app:

- **Your own switch**, off by default: *sharing card → SOS (beta) → Show the SOS button*. Each
  person turns it on for their own phone. Getting a friend's SOS doesn't need it.
- **A switch for everyone**: in the Firebase console, *Realtime Database → Data*, add
  `flags/sos` = `false` to hide the SOS button on every phone (the next time each one opens a
  group). Delete it, or set `true`, to give it back. With no `flags/sos`, each person's own
  switch decides.

How it works: the SOS is written to the group's session, and every phone in the group gets it
through the connection the sharing service already keeps open, then shows it on the SOS
notification channel (alarm sound and vibration, on the lock screen). Each phone that gets it
writes a confirmation, so the sender sees "It reached N of M phones". There's no Firebase Cloud
Messaging push: a friend whose sharing was stopped by the phone only sees it the next time
Pinpoint opens, within an hour.

With no internet, the database keeps the SOS and sends it the moment the phone is back online.
If it hasn't got through after 10 seconds:

- **privateStore build** (the one released to the store): texts the SOS contacts by itself, as
  normal SMS from your phone. It declares `SEND_SMS` and asks for it when you add the first
  contact.
- **play build**: doesn't declare `SEND_SMS`, which Google Play restricts. **Text** opens the
  messaging app with the contacts and your location filled in, for you to send.

SOS contacts are picked with the phone's contact picker (no contacts permission) and stay on
the phone. On Xiaomi, Redmi and POCO phones, everyone in the group should set *App info →
Battery saver → No restrictions* and turn on *Autostart*, or alerts can arrive late; the SOS
dialog links there.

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

The release is the **privateStore** build. There's also a **play** build of the same app
without the `SEND_SMS` permission (see [Experimental SOS](#experimental-sos)); it isn't released.

The [Android workflow](.github/workflows/android.yml) runs lint, the unit tests and debug builds
of both on every pull request and on `main`, checks the play build has no SMS permission, and
keeps the debug APKs as build artifacts.

## Building locally

Needs JDK 17 and the Android SDK.

```sh
./gradlew lintPrivateStoreDebug testPrivateStoreDebugUnitTest assemblePrivateStoreDebug
# The Play build, without the SMS permission:
./gradlew assemblePlayDebug
```
