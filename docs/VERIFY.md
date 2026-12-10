# Manual Accuracy Verification Checklist

Use this checklist to spot-check the Compass app against independent published references:
- **Sun & Moon rise/set & azimuth**: NOAA Solar Calculator (`gml.noaa.gov/grad/solcalc/`) or `timeanddate.com`
- **Panchang (Tithi, Nakshatra, Yoga, Karana, Sunrise/Moonrise, Rahu Kaal)**: Drik Panchang (`drikpanchang.com`) and a printed Kashi / regional panchang
- **Prayer Times**: Official method timetable (Karachi, ISNA, MWL, Umm al-Qura, etc.)
- **Geodesy & Qibla**: GeographicLib / Karney geodesic calculator (`geographiclib.sourceforge.io`)

## Recommended Test Matrix (3 Cities × 3 Dates)

Pick three diverse cities and three astronomically distinct dates:

### Cities
1. **Varanasi, India** (`25.3176° N, 82.9739° E`, UTC+5:30, elevation ~80 m)
2. **Mumbai, India** (`19.0760° N, 72.8777° E`, UTC+5:30, elevation ~14 m)
3. **London, UK** (`51.5074° N, 0.1278° W`, UTC+0:00 / BST UTC+1:00, elevation ~11 m)

### Dates
1. **Vernal Equinox** (e.g., March 20 — Sun crosses `0°`, equal-day check)
2. **June Solstice** (e.g., June 20/21 — maximum northern declination, high-latitude London check)
3. **Full Moon / Purnima or New Moon / Amavasya** (e.g., Kartika Purnima or Chaitra Shukla Pratipada — Tithi transition, Amanta vs Purnimanta, Samvat rollover check)

---

## 1. Sun & Twilight Verification

Tolerance: Sunrise/Sunset within **1 min** (normal latitudes); Sun azimuth/altitude within **0.05°**.

| City | Date | Metric | App Value | Reference (NOAA / timeanddate) | Difference | Pass? |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| Varanasi | Equinox | Sunrise / Sunset | | | | [ ] |
| Varanasi | Solstice | Sunrise / Sunset | | | | [ ] |
| Varanasi | Full/New Moon | Sunrise / Sunset | | | | [ ] |
| Mumbai | Equinox | Sunrise / Sunset | | | | [ ] |
| Mumbai | Solstice | Sunrise / Sunset | | | | [ ] |
| Mumbai | Full/New Moon | Sunrise / Sunset | | | | [ ] |
| London | Equinox | Sunrise / Sunset | | | | [ ] |
| London | Solstice | Sunrise / Sunset | | | | [ ] |
| London | Full/New Moon | Sunrise / Sunset | | | | [ ] |

---

## 2. Panchang Verification (Drik Panchang & Printed Kashi Panchang)

Set Ayanamsa = **Lahiri**, Month System = **Purnimanta** (for Kashi / North India) or **Amanta** (for Mumbai / Maharashtra).
Tolerance: Tithi, Nakshatra, Yoga, Karana end times within **5–10 min** of Drik Panchang.

| City | Date | Element | App Value & End Time | Reference (Drik / Kashi Panchang) | Difference | Pass? |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| Varanasi | Equinox | Tithi / Nakshatra | | | | [ ] |
| Varanasi | Solstice | Tithi / Nakshatra | | | | [ ] |
| Varanasi | Full/New Moon | Month, Paksha, Samvat | | | | [ ] |
| Mumbai | Equinox | Tithi / Nakshatra | | | | [ ] |
| Mumbai | Solstice | Yoga / Karana | | | | [ ] |
| Mumbai | Full/New Moon | Month (Amanta) | | | | [ ] |
| London | Equinox | Tithi / Rahu Kaal | | | | [ ] |
| London | Solstice | Moonrise / Moonset | | | | [ ] |
| London | Full/New Moon | Dishashool (before vs after sunrise) | | | | [ ] |

---

## 3. Prayer Times Verification

Select the matching method (e.g., **Karachi** for India, **MWL / ISNA** for London) and Asr school (**Hanafi** or **Shafi**).
Tolerance: within **1–2 min** of the method's exact definition (with 0-minute manual adjustments).

| City | Date | Method / Asr | Fajr (App / Ref) | Dhuhr (App / Ref) | Asr (App / Ref) | Maghrib (App / Ref) | Isha (App / Ref) | Pass? |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| Varanasi | Equinox | Karachi / Hanafi | | | | | | [ ] |
| Mumbai | Solstice | Karachi / Shafi | | | | | | [ ] |
| London | Solstice | MWL / Shafi | | | | | | [ ] |

---

## 4. Physical Device & Sensor Checks (Outdoor)

- [ ] **In-app Self-check**: Open **Settings > About > Self-check** and confirm all checks report `PASS` in `< 500 ms`.
- [ ] **Compass Heading**: Outdoors away from metal/vehicles, calibrate with figure-8 motion, point at a known distant landmark or rising/setting Sun, and verify heading agrees within `±5°` (True North mode).
- [ ] **Level 2-Position Calibration**: Place phone flat on a slightly sloped table, run **Level > Calibrate level** (Position 1 → rotate 180° horizontally → Position 2), then flip 180° again and confirm the calibrated reading is symmetric (`+θ` and `-θ` within `0.3°`).
- [ ] **Qibla & Waypoints**: Verify bearing & distance to Kaaba from Varanasi (`~274°`, `~4,400 km`) and Mumbai (`~280°`, `~3,420 km`) against GeographicLib.
- [ ] **Trip / Backtrack**: Walk a known `200 m–500 m` straight track outdoors with open sky and check that the recorded distance falls within the displayed `±Xm GPS` uncertainty band.

---

## 5. Optional Online Verification & Map Picker Checks

- [ ] **Consent Gate**: On a fresh install, confirm **Settings > Online features** is OFF and tapping **Verify data online** or **Choose on map** shows the consent notice before any network call is made.
- [ ] **Verify Data Online**: Enable **Online features**, tap **Check all**, and verify Clock, Altitude (MSL), Sun times, Prayer times & Hijri, and Sky positions (Sun, Moon, Jupiter) each display our value, the online value, difference, status badge, and source name.
- [ ] **Choose on Map**: Open **Choose on map** from Active Location, Places, Panchang, Dishashool Travel Check, Birthday Sky, Sky Map, and Planner (both Observer and Target), search a place, move the pin, and verify the confirmation note *"Using a point you chose on the map"* appears.

