# ئاراستەی P2P (P2P Aim)

Android app for pointing a point-to-point radio or a camera at a far place that cannot be seen.

- **Links**: both ends of a pair of devices, saved on the phone with a note. Months later, at either end, the app recognises where it is and points to the other. Everything can be written to a file and read back.
- **Places**: measured on the spot with averaged GPS, picked on satellite pictures, or read from a map link shared from WhatsApp or Google Maps.
- **Camera**: shows where the other device is, how many degrees left/right and up/down, with an optional beep. "On the antenna" mode is for holding the phone flat against the dish.
- **Correction**: a phone compass is easily 5 to 15 degrees off near steel. Point the camera at the sun, or at something found on the map, and the app follows the gyroscope from there instead of the compass.
- **Map**: the line between both ends over satellite pictures, to aim by houses and roads.
- **Between two points**: pick any two places and see whether a hill or building stands between them, how much higher the link has to go, and where it runs so low that an ordinary building could reach it. Counts terrain, earth curvature, the Fresnel zone (2.4 to 60 GHz) and buildings from OpenStreetMap, where many are missing; buildings can be added by hand. No trees.
- **Altitude**: metres above sea level of the phone, the saved places and any place on the map; antenna height measured with the phone's barometer, if it has one.

Data: Esri World Imagery; Terrain Tiles on AWS and OpenStreetMap buildings through Overpass (kept on the phone after the first use).

## Build

    ./gradlew testDebugUnitTest assembleRelease

Set `P2P_KEYSTORE` and `P2P_KEYSTORE_PASSWORD` to sign with the real key (alias `p2paim`); it is not in the repository.
An APK signed with another key does not install over an earlier one. `P2P_SHOTS=<folder>` makes the tests save a picture of each screen.
