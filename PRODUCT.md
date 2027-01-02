# Pinpoint: product overview

![A dropped pin with Start, friends sharing live with a stop, and the meetup planner](docs/images/screens.jpg)

Pinpoint is a personal map and navigation app for Android, built on Google's Navigation SDK.
Next to the everyday map things (search, a dropped pin, turn-by-turn directions, saved places) it
has two group features: **Friends**, live location sharing for a ride or a trip with stops,
regrouping and SOS, and **Meetup**, which finds a fair place to meet without anyone sharing their
location. It's installed from the private app store
([private-app-store](https://github.com/aman-dhakar-191/private-app-store)).

> The pictures here are illustrations drawn from the app's Compose code and strings on a plain
> sketch map, not screenshots from a phone; the real app shows Google's map. Names, places and
> distances in them are made up.

## Who it's for

- **One person getting around**, mostly in India: car, two-wheeler or walking directions, with
  Home, Work and favourite places one tap away.
- **A group on the move**, such as friends riding together: everyone sees everyone, the leader
  can put up stops and set how far anyone may drift, and the group knows when someone is low on
  battery or needs help.
- **Friends planning to meet**: pick a café, restaurant, mall or park that's fair for everyone.

## Features

### Map and navigation
- Your location as a blue dot, with a re-centre button.
- **Search** for a place, tap a named place on the map, or long-press anywhere to drop a pin.
  The pin card shows the name, address and distance.
- Drag the card down to keep only the name, the time and **Start**, with the map in view; drag
  up or tap the handle to bring it back.
- **Start** gives turn-by-turn navigation in the chosen **travel mode**: Car, Two-wheeler or
  Walk (cycling is left out because Google doesn't route cycling in India).
- **Spoken turns** say how far each turn is ("In 130 metres, turn left onto Road No. 2"): an
  early warning about a minute before the turn at your speed (never under 500 m) that adds "Keep
  left" or "Keep right", one at 2 km too on fast roads, again at 300 m (200 m walking), and "Turn
  left now" at the turn. Where Google knows which lanes lead to the turn, they're named instead
  ("Keep to the left lane").
  Google's voice keeps only its traffic and new-route alerts. A **mute** button on the navigation
  screen silences both, shows **Muted** in red, and is remembered for later trips.
- **Mini window**: leaving Pinpoint while navigating shrinks it to a picture-in-picture window
  with the next turn's arrow, distance and words, and the time left.
- **Recent destinations** in search, and **saved places** (Home, Work and your own) as chips
  under the search bar; kept on the phone only.
- **Live Updates** on Android 16: navigation and live sharing show as a status bar chip; older
  Android shows ordinary ongoing notifications.

### Stops on the way
- After **Preview route** (car or two-wheeler), one card suggests a stop for that drive, with
  Google's rating, how far from the start it is and about how many minutes it adds: **Add stop**,
  **Others** or **No**. Added stops show their distance, and **Skip stop** shows how far the next is.
- What it suggests: food when a mealtime falls in a drive of 45 minutes or more, a fuel and toilet
  break from 2 hours (riders get a chai break from 90 minutes), and a stay only on drives of 6 hours or more that run into the night.
- **Add a stop** lists places for Food, Chai, Fuel, Toilet and (on long drives) Stay. A kind is searched
  only when you pick it. Up to 3 stops; the preview and turn-by-turn go through them in order, and
  **Skip stop** leaves the next one out while navigating.
  While navigating, each stop has an orange pin, the next one named, the destination keeps its red pin, and
  the time and distance to the destination show above Google's bar, which counts only to the stop.
- **Reroute log:** each time Google reroutes because it thinks you've left the route, the phone saves
  the place and the GPS accuracy, speed and heading. It stays on the phone; the settings screen shows
  the app version and the log, with **Copy log**.
- Picking a stop first **shows it on the map** with the route unchanged, and what it adds; it joins the
  trip only on **Add to route**, and **Cancel** goes back to the list. With a stop ahead, the road past it
  is drawn again in a lighter blue, and the spoken arrival says "your stop".
- While navigating, **+ Stop** offers Food, Chai, Fuel, Toilets or Search. A pick is added to the trip,
  which reroutes from where you are and carries on to the destination. It isn't offered while
  following friends.
- Capped at 20 stop searches a day on each phone.

### Tell the driver
- On any pin card: the best-known spot near the destination (flyover, bridge, metro or railway
  station, mall, theatre, temple, named junction) and a line to read out or show an auto or cab
  driver, like "Balanagar Flyover, then 200 m left, Maithri Theatre", in English, Telugu or Hindi.
- **Show big** (full screen for the driver), **Speak** and **Copy**; other nearby landmarks to pick
  from. Mark your own landmark on the map once and it comes first for every place near it; saved
  places nearby are offered too. The one you show a driver ranks first next time.
- From Google Places (by review count) and OpenStreetMap (flyovers, junctions, stations, Wikidata
  links), kept on the phone for 30 days per area. Agents get the same through `landmark_for`.

### Place photos and details
- A known place's card (tapped on the map, found by search, a meetup spot, or saved from one of
  those) shows a swipeable row of its photos, tap for full screen with who took each, plus its
  rating, open now and when it closes or opens.
- **More about this place**: Google's description, type, price, phone (tap to dial), website, the
  week's hours and up to 5 recent reviews, and a link to see it on Google Maps.
- Fetched only when the card opens, once per place while the app runs, capped at 30 places and 30
  photos a day. Agents get the same through `place_details`.

### Friends (live location sharing)
- Share for 15 minutes, 1 hour or 4 hours: send a link or code, or show a QR code to someone
  next to you. Up to 10 people per group, everyone sees everyone.
- Each person's distance, where they're heading and when they'll arrive, in their own colour.
- **Follow** anyone, **Meet in the middle** (a point that moves with the group), or navigate
  somewhere and let others **Go there too**.
- **Stops** with a reason (Fuel, Food, Break), an arrival board for the leader's stop, and a
  last stop that ends the group once everyone is in.
- **Max gap** (500 m to 10 km): a notification when someone drifts too far from the leader.
- **Regroup** at the leader's stop, **status** lines ("5 min away", "Stuck in traffic"),
  **battery** levels with a low-battery alert, and **SOS (experimental, off by default)**: once
  turned on under **SOS (beta)** and at least one friend has joined, the sharing card has a
  **Hold for SOS** button; holding it for 2 seconds pins where you are for the group with an
  alarm-style alert, and shows how many of their phones it reached. With no internet it goes out
  once you're back online, and up to 5 people you pick are texted your location. It alerts the
  group and those people, never emergency services. A `flags/sos` switch in the database turns
  it off for everyone. Details in the [README](README.md#experimental-sos).
- Alerts are worked out on each phone from what it already receives, and keep working with the
  app in the background while you share.

![Friends heading to the leader's stop until everyone is here](docs/images/regroup.gif)

### Meetup
- Add where each person is coming from (search, a saved place, the dropped pin or a long-press);
  nobody has to share their location.
- Pick a kind of place, and Pinpoint suggests the best three near the middle: chosen so nobody
  travels much further than the others, with ratings deciding close calls.
- **Show** draws each person's road route and travel time; **Go** navigates; **Share** sends it.
- Settings in the sheet turn spot suggestions and routes off, and daily caps on each phone keep
  Google's paid APIs inside their free allowance.

## How it works

```
MainActivity ── Compose UI: MapScreen, SearchPanel, LiveViews, MeetupViews, SavedViews
  └─ PinpointMap ── Navigation SDK (it draws the map too; there is no separate Maps SDK)
nav/ ── Guide (start and stop guidance), TravelMode, NavNotification (Live Updates), VoiceGuide + Turns (spoken turns)
places/ ── PlaceSearch (Places API (New), Android geocoder fallback), Recent and Saved places
location/ ── LocationFinder, LocationAccess
live/ ── LiveCloud (Firebase Realtime Database), LiveShareService (foreground location service),
         GroupWatch (stops, gaps, arrivals, battery, SOS), Meetup + MeetupRoutes, DailyQuota,
         RerouteThrottle, ShareCode, QrImage
firebase/database.rules.json ── who may read and write a sharing session
```

- **Sharing sessions** live in a Firebase Realtime Database under a random 10-character code,
  with anonymous sign-in. The rules let only people with the code read a session while it's on,
  each person write only their own data, and only the leader change the group's settings.
- **Cost control**: following a moving target reroutes only after it moved 100 m and 2 minutes
  passed, at most 30 times a trip; Meetup spot searches and routes have daily caps per phone.

## Tech stack

| Part | Choice |
| --- | --- |
| Language and UI | Kotlin, Jetpack Compose, Material 3 (follows the phone's wallpaper colours) |
| Map and navigation | Google Navigation SDK 7.9 |
| Search and meetup | Places API (New), Routes API, Android geocoder |
| Live sharing | Firebase Anonymous Auth and Realtime Database |
| Package | `io.github.amandhakar.pinpoint`, Android 8.0 (API 26) or newer |
| Builds | `privateStore` (released; can text an SOS by itself) and `play` (no `SEND_SMS`) |
| CI | GitHub Actions: lint, unit tests and debug builds of both on every PR and on `main`; signed release workflow |

## Setup, build and release

- **Maps API key**: a Google Cloud key restricted to the app, with Maps SDK for Android,
  Navigation SDK, and optionally Places API (New) and the Routes API. Builds read it from
  `MAPS_API_KEY` (a repository secret for releases, `local.properties` locally); it is never
  committed. Step by step, with the costs, in the [README](README.md#google-maps-api-key).
- **Firebase**: anonymous sign-in, a Realtime Database with the rules from
  [`firebase/database.rules.json`](firebase/database.rules.json), and `google-services.json` as a
  repository secret. See the [README](README.md#firebase-friends).
- **Releases**: the Release workflow builds a signed APK and publishes a GitHub release that the
  private app store picks up. See the [README](README.md#releases).

## Permissions and privacy

| Permission | Why |
| --- | --- |
| Location (precise and approximate) | The blue dot, navigation and live sharing |
| Foreground location service | Keeping a live share going in the background |
| Notifications, promoted notifications | Navigation and sharing notifications, Live Updates, group alerts |
| Internet | Maps, search, routes and sharing |
| Send SMS (privateStore build only) | Texting your SOS contacts when an SOS can't get through online |

- Nothing is shared until you tap **Start and send code** or **Join and share**; a notification
  with Stop shows while it's on, and it ends by itself when the time runs out.
- The session code is the only way in. When the person who started it stops, the session is
  deleted.
- Recent and saved places stay on the phone, and so do Tell the driver's own landmarks and the
  ones you showed a driver. Its searches send Google and the Overpass server the area around the
  destination, not your location.
- Meetup needs nobody's location; distances on the spot cards are straight-line.
- SOS only reaches the group and the SOS contacts you picked, never emergency services. SOS
  contacts are chosen with the contact picker (no contacts permission) and stay on the phone.

## Known limits

- The map is blank in a build without a Maps API key.
- Google bills each navigation destination, each place search and each route beyond a free
  monthly allowance, so the app limits how often it asks.
- Two-wheeler times in Meetup use car routes unless exact two-wheeler routes are turned on
  (they cost more).
- Tell the driver ranks by review counts and map tags, a rough stand-in for what drivers know;
  OpenStreetMap is thinner in side lanes, and left or right is worked out from where you are, so
  it can be wrong when the route comes from another side.
- Whether a phone maker's own island shows the Live Updates is up to the phone.
- Navigation SDK 8.x needs a newer Android Gradle Plugin, so the app stays on 7.9 for now.
- SOS is experimental. It reaches friends through their sharing service, not a push service, so
  a phone that stopped Pinpoint in the background gets it late. Texting by itself needs the
  privateStore build; the play build opens the messaging app instead.

## Roadmap

No planned features are written down in the repo; recent work has been the group features
(stops, regroup, status, battery, SOS) and Meetup.
