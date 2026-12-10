# Compass App — Accuracy Targets & Limits

All calculations in this app run directly on your device using a single shared WGS-84 geodesy module (`GeoUtils`) and a single shared Meeus astronomy core (`PlannerAstronomy`). You can optionally cross-check clock offset, elevation, sun times, prayer times, and sky positions via **Settings > Online features > Verify data online**.

## Accuracy Targets

| Module / Feature | Target Accuracy | Mathematical Model Used | Primary Real-World Limit |
| :--- | :--- | :--- | :--- |
| **Sun position** | `< 0.02°` | Meeus Ch. 25 apparent longitude/latitude with nutation, aberration, true obliquity, and Espenak & Meeus Delta T (1900–2150) | Clock offset / refraction near horizon |
| **Moon position (topocentric)** | `< 0.1°` | Meeus Ch. 47 (60 longitude/distance + 45 latitude terms) with nutation + WGS-84 ellipsoidal topocentric parallax (`ρ sin φ'`, `ρ cos φ'`) | Local horizon refraction near 0° altitude |
| **Planets** | `~1°` | JPL Standish Keplerian elements (1800–2050) + light-time & Meeus Ch. 25 Earth position | Approximate outside 1900–2050 (marked `*`) |
| **Sunrise & sunset** | Within `~1 min` (normal latitudes) | Upper-limb (`-0.833°`) converged bisection (`< 1 s` solver tolerance) with optional elevation horizon dip | Local terrain/buildings & atmospheric pressure/temperature |
| **Panchang (Tithi, Nakshatra, Yoga, Karana)** | Within `5–10 min` (`< 1%` of tithi length) | Sidereal `tropical − ayanamsa` (Lahiri / Raman / KP / True Citra) over Meeus Sun & Moon with converged transition root-finding | Choice of regional ayanamsa & Surya Siddhanta vs Drik convention |
| **Prayer times (Namaz)** | Within `1–2 min` of method definition | Converged Meeus solar-altitude root finding for Fajr/Isha angles, shadow-factor Asr (Shafi/Hanafi), and high-latitude rules | User/local mosque minute adjustments & local horizon |
| **Distance, bearing, Qibla, Trip & Backtrack** | Math error `< 0.01%` | WGS-84 ellipsoid Vincenty inverse & direct formulas (with deterministic antipodal fallback) | **Dominated by GPS** (`~5–15 m` outdoors, more indoors / urban canyons) |
| **Compass heading** | `~2–5°` after calibration | Android Rotation Vector (or tilt-compensated gravity + optional sphere-fit bias-corrected magnetometer) + WMM declination | **Phone magnetometer** & nearby steel, magnets, vehicles, wiring |
| **Bubble level** | `~0.2–0.5°` (`~±0.3°` after calibration) | Gravity / low-pass accelerometer pitch & roll with guided 2-position (180°) zero-offset calibration | Phone chassis flatness & MEMS accelerometer thermal drift |
| **Magnetic declination** | `~0.2–0.5°` | Android OS built-in `GeomagneticField` (World Magnetic Model) using GPS lat, lon, altitude, and current date | **Depends on Android OS WMM table updates** |
| **Metal / EMF detector** | Relative signal only | 3-axis magnetometer magnitude delta & optional 3D sphere-fit hard-iron offset removal | Cannot measure target depth, alloy, or non-ferrous metals |

## Hardware & Environment Dependencies

1. **Phone Magnetometer & Nearby Iron**: Compass headings are displayed in whole degrees with a live `±X°` uncertainty estimate. Even well-calibrated phone magnetometers are limited to roughly `2–5°` in clean outdoor environments and degrade sharply near cars, rebar, speakers, or magnetic phone cases.
2. **GPS Fix Accuracy**: Geodesic math on the WGS-84 ellipsoid is accurate to well under `0.01%`, so real-world distance, bearing, Qibla, Trip, and Backtrack errors are dominated by the phone's GPS receiver (typically `5–15 m` outdoors under open sky, and `20–100+ m` indoors).
3. **Android OS World Magnetic Model**: True North declination is computed on your device via Android's `GeomagneticField`. Its accuracy depends on the WMM epoch bundled with the device's Android OS version.
4. **Atmospheric Refraction & Terrain**: Sunrise, sunset, moonrise, moonset, and photographer alignments assume standard sea-level atmospheric refraction (`1010 hPa`, `10°C`) and a flat geometric/sea horizon. Mountains, buildings, or temperature inversions can shift observed events by several minutes.
5. **Historical Time Zones**: For dates before 1947 (or wartime DST periods such as 1942–1945 in India), historical UTC offsets differed from modern standard zones. Enter the exact UTC offset used at that time when known.
