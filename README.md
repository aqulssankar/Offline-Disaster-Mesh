# Kotamangalam Offline-First Disaster Mesh

Android (Kotlin + Jetpack Compose) prototype for the **"When the Network Goes Down"** hackathon challenge. Works in **airplane mode** with Bluetooth and Wi-Fi enabled—no internet, no cell towers, no central server.
its still a prototype idea and need a bigger mesh for contacting its now only available in p2p basis
## Implemented Architecture

1. **Permissions & Foreground Service** ([PermissionConfig.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/permissions/PermissionConfig.kt), [PermissionScreen.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/permissions/PermissionScreen.kt))
   - Handles Android 8–11 (`ACCESS_FINE_LOCATION`, install-time legacy BT), Android 12 (`BLUETOOTH_SCAN`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT`), Android 13+ (`NEARBY_WIFI_DEVICES`, `POST_NOTIFICATIONS`), and Android 14+ `connectedDevice` foreground service.
   - `PermissionState` sealed class handles denial and permanent denial with App Settings deep-link.

2. **Message Schema & Local Room SQLite** ([MeshModels.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/data/model/MeshModels.kt), [Entities.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/data/local/Entities.kt), [MeshDao.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/data/local/MeshDao.kt))
   - Entities: `MessageEntity`, `EndorsementEntity`, `PeerEntity`, `PeerStatsEntity` with indexes on `id`, `type`, `createdAt`, `priorityScore`, and `expiresAt`.
   - `CanonicalSerializer` serializes immutable fields (excluding mutable `hopCount`) so Ed25519 signatures remain valid across multi-hop relays.

3. **Transport Layer** ([NearbyTransportManager.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/transport/NearbyTransportManager.kt), [BleFallbackTransport.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/transport/BleFallbackTransport.kt), [InMemoryMeshTransport.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/transport/InMemoryMeshTransport.kt))
   - Google Nearby Connections `Strategy.P2P_CLUSTER` with deterministic tie-breaking, max 3 concurrent links, exponential backoff reconnect, and 4-byte length-prefixed framing.
   - Switchable BLE GATT fallback and deterministic in-memory simulator transport.

4. **Epidemic Gossip Sync Engine** ([GossipSyncEngine.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/gossip/GossipSyncEngine.kt))
   - `HELLO -> SUMMARY -> REQUEST -> DELIVER` protocol with 12-second periodic re-sync, 32 KB per-round byte cap, descending priority forwarding, split-horizon loop avoidance (`lastReceivedFromPeerId`), and TTL enforcement.

5. **Priority Scoring & Security** ([PriorityScorer.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/scoring/PriorityScorer.kt), [CryptoManager.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/security/CryptoManager.kt), [ResponderRegistry.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/security/ResponderRegistry.kt), [CorroborationEngine.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/security/CorroborationEngine.kt), [RateLimiter.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/security/RateLimiter.kt))
   - Pure JVM BouncyCastle Ed25519 keys wrapped in Android Keystore AES-256-GCM (`KeyStoreKeyStorage`).
   - Hard priority floor for responder-verified unexpired SOS; property-tested eviction policy.
   - Token-bucket rate limiter (5 msgs/min + mute) and replay guard.

6. **Offline OSMDroid Map, Scenario Runner & Diagnostics** ([MapDashboardScreen.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/ui/MapDashboardScreen.kt), [ScenarioAndTrustScreen.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/ui/ScenarioAndTrustScreen.kt), [DiagnosticsScreen.kt](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/app/src/main/java/com/disastermesh/app/ui/DiagnosticsScreen.kt))
   - Offline OSMDroid map centered on Kotamangalam (`10.0602, 76.6285`) with bundled schematic offline tiles (plus automatic import of any `.sqlite` / `.zip` OSMDroid tile archive placed in `app/src/main/assets/osmdroid/`).
   - Color & confidence-outline pins, low-zoom clustering, Responder Mode, Judge Message Inspector, QR Responder onboarding, Fake-Alert Injector, and JSONL log export.

## Opening and Building in Android Studio

1. Open `c:\Users\AQUL\Desktop\offline disaster mesh` in **Android Studio** (Ladybug or newer) with JDK 17 and Android SDK 35 installed.
2. Let Android Studio sync Gradle (if prompted to generate the Gradle wrapper JAR, accept or run `gradle wrapper`).
3. Run unit tests:
   ```powershell
   .\gradlew.bat testDebugUnitTest
   ```
4. Build & install debug APK onto 5 Android 8+ phones:
   ```powershell
   .\gradlew.bat assembleDebug
   ```
5. Read [THREAT_MODEL.md](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/docs/THREAT_MODEL.md) and [TEST_AND_DEMO_PLAYBOOK.md](file:///c:/Users/AQUL/Desktop/offline%20disaster%20mesh/docs/TEST_AND_DEMO_PLAYBOOK.md) before demo day.
