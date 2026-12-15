# Testing, Diagnostics, and Demo Day Playbook

## 1. Numeric Pass/Fail Criteria
- **3-hop SOS delivery latency:** `<= 10 seconds` end-to-end across `A -> B -> C -> D` (verified via Judge Inspector `Time to Delivery` and exported `mesh_log.jsonl`).
- **Forged signature rejection rate:** `100%` dropped (`droppedInvalidSignature` increments, zero forged entries in Room DB).
- **Replay rejection rate:** `100%` dropped (`droppedReplay` increments).
- **Flood resilience:** `50`-message burst capped at `<= 5` messages accepted before sender key is muted (`mutedKeysCount >= 1`), and pre-existing verified SOS remains at top of priority list.
- **BLE fallback failover:** Switching to BLE GATT fallback in Diagnostics re-establishes neighbor discovery within `15 seconds` when Nearby Connections is disabled/flaky.

---

## 2. Manual Hardware Test Matrix (5 Phones)

| Test Case | Topology / Setup | Action | Expected Result |
|---|---|---|---|
| **Line Multi-Hop (A-B-C-D-E)** | Separate phones across rooms/corridors so A only sees B, B sees A+C, etc. | A sends SOS. | Reaches E with `hopCount == 4`, `hopPath` showing relay chain, valid Ed25519 sig. |
| **Star Topology** | Phone C in center, A/B/D/E around C (`MAX_CONCURRENT_LINKS = 3` cap). | A, B, D publish alerts simultaneously. | Links stay within 3-peer cap; C relays all alerts via periodic 12s resync. |
| **Ring Topology & Dedupe** | 5 phones arranged in loop `A-B-C-D-E-A`. | A publishes `ROAD_BLOCKED`. | Each phone stores exactly 1 copy; `droppedDuplicate > 0` without broadcast storm. |
| **Middle Node Death & Rejoin** | Line `A-B-C`. Kill app / toggle BT off on B. | A sends `MEDICAL_NEED`, wait 15s, re-enable B. | B misses initial wave, pulls missing summary vector on rejoin, forwards to C. |
| **Clock Skew (+4m / -48h)** | Set one phone +4m ahead (acceptable) and test -48h stale replay. | Inject both messages. | +4m accepted; -48h dropped (`droppedReplay`). |
| **Adversarial Flood** | Trigger `50-Msg Flood` in Demo & Trust tab. | Observe Diagnostics & Map. | Sender muted after 5 msgs; SOS stays top-ranked. |

---

## 3. 30-Minute Pre-Demo Checklist
1. **Battery:** All 5 Android phones `>= 70%` charged; disable battery optimization (`Unrestricted`) for *Kotamangalam Mesh* on each phone.
2. **Airplane Mode + Radios:** Enable **Airplane Mode ON** on all 5 phones, then manually turn **Bluetooth ON** and **Wi-Fi ON** (no Wi-Fi AP connection needed).
3. **Permissions:** Open the app on all 5 phones and verify `PermissionGate` passes straight to the Map screen (Nearby, Bluetooth, Location, Notifications granted).
4. **Clean Slate:** Open **Demo & Trust -> Reset Store** and **Diagnostics -> Clear Logs** on all 5 phones.
5. **Pre-Flight Ping:** Walk phones to demo positions, confirm `peers >= 1` in the green `AIRPLANE ON` top bar, and send one test `SAFE` ping then reset store.
6. **Backup:** Keep a screen-recorded 3-minute backup video ready in case venue RF interference saturates 2.4 GHz.

---

## 4. 60-Second Judge Pitch
> "When floods hit Kotamangalam, cell towers lose power in hours—leaving citizens stranded and responders blind. Existing walkie-talkie or chat apps fail in two ways: low-priority chatter floods the channel, and rumors like 'bridge open' cause fatal mistakes.
>
> **Kotamangalam Mesh** turns ordinary Android phones into a zero-internet, airplane-mode rescue network. Messages hop phone-to-phone over Bluetooth and Wi-Fi Direct using store-carry-forward gossip. Unlike flat chat apps, every alert is **automatically priority-scored**—so a verified SOS always beats routine check-ins—and **cryptographically hardened** with Ed25519 signatures, local corroboration quorums, and QR-anchored responder verification. No servers, no towers, works on ₹8,000 Android phones today."

---

## 5. 3-Minute Live Demo Script

- **0:00–0:20 | Setup & Airplane Mode Proof:** Hold up the 5 phones showing the green `AIRPLANE ON • BT:ON • WiFi:ON` status bar and connected peer counts.
- **0:20–0:50 | T+0 SOS + Multi-Hop (Phone A -> B -> C -> E):** On Phone A (Resident), tap SOS ("4 trapped on flooded roof"). Walk/point out hop propagation to Phone E (Responder). Tap the red SOS pin on Phone E to show the **Judge Inspector** (`Hop Count`, `Hop Path`, `Time to Delivery`, `Ed25519 VERIFIED`).
- **0:50–1:25 | T+1 Roadblock + Corroboration (Phone B & C):** Phone B reports *Kotamangalam bridge submerged* (dashed pin = `Unverified`). Phone C taps **Confirm** — pin turns solid (`Corroborated`) and priority score jumps.
- **1:25–1:50 | T+2 & T+3 Shelter Update & Responder Dispatch (Phone D & E):** Phone D posts shelter capacity `80/100` -> `98/100`. Phone E toggles **Responder Mode**, sees per-type counts, and taps **Verify** on the SOS -> pin gains the gold double-ring (`Responder Verified`) and locks above all other traffic.
- **1:50–2:30 | T+4 False-Alert Resistance (Attacker):** On Attacker phone, tap **Bad Signature** (dropped silently, Diagnostics `Dropped Invalid Sig` increments) and **50-Msg Flood** (rate-limiter mutes attacker key after 5 msgs; verified SOS stays #1).
- **2:30–3:00 | T+5 Safe + Future Work:** Resident posts `I'm Safe` (green pin). Close with limits & roadmap: battery duty-cycling, LoRa/Meshtastic gateways, satellite SOS uplink, and KSDMA/NDMA deployment.

---

## 6. Top 10 Judge Questions & Concise Answers
1. **Range?** 10–100 m per hop (BT/Wi-Fi Direct), extended arbitrarily by multi-hop store-carry-forward across moving pedestrians/boats.
2. **Battery drain?** Current prototype runs continuous discovery (~6–10%/hr); production adds adaptive duty-cycling (wake 5s every 30s) and accelerometer-triggered sync.
3. **Scalability?** Sparse topology cap (`MAX_CONCURRENT_LINKS = 3`), byte-bounded sync rounds (32 KB), priority eviction, and Bloom/IBLT summary compression as future optimization.
4. **Sybil attacks?** No central authority means a user can mint keys; we isolate Sybils by anchoring `RESPONDER_VERIFIED` strictly to offline QR-signed responder certificates and capping civilian corroboration weight.
5. **Privacy?** Only ephemeral public keys + short IDs are broadcast (no phone numbers, IMEIs, or Aadhaar). Sensitive victim details can be encrypted to responder public keys in v2.
6. **Adoption?** Zero-install friction can be solved via APK sharing over Nearby/Bluetooth Share and pre-loading by Kudumbashree/resident associations before monsoon season.
7. **Cost?** ₹0 infrastructure cost; runs on existing Android 8+ smartphones (`minSdk 26`).
8. **vs Bridgefy / Briar / Zello?** Zello needs internet/towers; Briar requires mutual friend pairing and lacks disaster priority scoring/map triage; Bridgefy is closed-source proprietary BLE without open responder QR PKI or eviction-safe SOS priority.
9. **Real-world NDMA / KSDMA deployment?** District Collector / SDMA holds the offline root key, signs responder QR badges at emergency briefings, and pre-packages district OSMDroid tile packs.
10. **Mid-demo disconnect recovery plan?** (a) Wait 5–10s for exponential-backoff reconnect; (b) Tap the manual **Sync** icon in the top bar; (c) Switch to **BLE Fallback** in Diagnostics; (d) If venue RF fails completely, run the single-device **Demo & Trust -> Run Full Demo** timeline + show hardware test logs.
