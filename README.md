# Wake-on-LAN (Android)

An Android Jetpack Compose utility for waking servers on a local network or over VPN using Wake-on-LAN (WoL) Magic Packets, complete with per-target TCP boot verification, local activity logging, and strict on-device privacy/security controls.

## Tech Stack & Compatibility

- **Package**: `com.example.wakeonlan`
- **Minimum SDK**: Android 11 (`minSdk = 30`)
- **Target / Compile SDK**: Android 17 (`targetSdk = 37`, `compileSdk = 37`)
- **UI**: Jetpack Compose + Material 3
- **Language & Build**: Kotlin `2.2.10`, Android Gradle Plugin `9.5.3`, R8 release optimization enabled

## Purpose and Usage:
I developed this app because of the lack of open source WoL apps available on Google Play. The purpose of this app is to securly establish a connection and wake an edge device/server.

### Usage
1. Setup OpenVPN or WireGuard server on your router, and attach it to a DNS provided by the router vendor (e.g myDNS.tplinkdns.com).
2. Export the **.ovpn** file from the router after establishing the OpenVPN server.
3. Import this **.ovpn** file into the OpenVPN android app.
4. Establish the connection (it has to be from a foreign network, otherwise OpenVPN won't connect).
5. Go the the Wake-On-Lan app, and enter the target edge device details to wwake it up.

**Important Note** When trying to wake up the target server while the phone is connected to the same LAN of the target server, then use the broadcast address **192.168.1.255** . Howver, when trying to wake up the target server from another network, then enter the exact ip address of the target in the broadcast field. For more details, refer to [TP-Link Router Limitation](#tp-link-router-limitation)

## Main Features

### 1. Wake-on-LAN Magic Packet Dispatch
- **Standard 102-Byte Magic Packet**, which creates a 6-byte `0xFF` header followed by 16 repetitions of the target's 6-byte Ethernet MAC adress.
- **Broadcast UDP Transport**, sends the Magic Packet over UDP with `broadcast = true` on the targeet port (default UDP port `9`).
- **Smart Network & VPN Routing** configured in place:
  - Tracks active Wi-Fi and Ethernet interfaces via `ConnectivityManager.NetworkCallback`.
  - Prioritizes subnet-matching LAN interfaces (`Network.bindSocket()`) which allowing LAN wake packets to succeed even when Cellular or a local VPN is active.
  - Preserves default VPN routing (`default-vpn`) when connected via VPN (e.g., OpenVPN over Cellular) without a matching local LAN.
  - Falls back cleanly across remaining LAN networks and local Wi-Fi/Ethernet interfaces.
- **Android 17 Local Network Permission Support**:
  - Declares and requests `ACCESS_LOCAL_NETWORK` at runtime on Android 17+ (`API 37`).
  - Maps missing-permission `EPERM`/`EACCES` failures to an actionable error snackbar with a direct **Settings** shortcut.

### 2. Multi-Target Server Management

### 3. Per-Target Boot Verification (TCP Health Probe)
- **Live Boot Polling**
  - After a Magic Packet is sent, polls the configured `serverIp` and TCP `probePort` every `3` seconds (`1,500 ms` connect timeout) until the configured timeout (`5–600s`, default `60s`).
  - Binds TCP probes to the matching LAN `Network` when available (and uses default routing over VPN).
  - Isolates probe jobs and status pills (`Idle`, `Checking`, `Online`, `Offline`) per target so switching or editing targets does not leak state.

### 4. Activity Logs & Power-Saving Sleep Mode
  - Records Magic Packet sends, failures (with underlying cause details), boot verification starts, individual health-check attempts, server-online elapsed times, probe timeouts, target edits/reorders/selections, and sleep transitions.
  - Supports one-tap clearing from the Logs toolbar.
- **Automatic Inactivity Sleep Mode**
  - Cancels active background TCP probes and transitions cleanly after `5` minutes of user inactivity (`IDLE_SLEEP_TIMEOUT`).

## Security & Data Safety
 - **No Cloud Backup / Device Transfer**
 - **Minimal Permissions**:  declares only `INTERNET`, `ACCESS_NETWORK_STATE`, and `ACCESS_LOCAL_NETWORK`. It does **not** request location permissions or collect Wi-Fi SSIDs/BSSIDs, device identifiers, analytics, or telemetry.
 - **LAN Broadcast Spam Protection** | Enforces a `2`-second per-target cooldown (`MIN_WAKE_INTERVAL`) and ignores duplicate taps while `WakeStatus.Sending` is active.
 - **Safe Local Persistence** use `Context.MODE_PRIVATE` `SharedPreferences` and app-private `filesDir/activity_logs.json` with coroutine `Mutex` locking, reflection-free `org.json` serialization, atomic temp-file rename writes, a `2 MB` max file read limit, and automatic log reset at `1,000` entries.
 - **Release Build & R8 Hardening**
 - **Socket & Lifecycle Hygiene**, where all `DatagramSocket` and `Socket` instances are closed via `.use { }`, unregisters `ConnectivityManager.NetworkCallback` in `WolViewModel.onCleared()`, and rethrows `CancellationException` cleanly.
 

## TP-Link Router Limitation
the majority TPLink consumer router's built-in OpenVPN server runs in **layer-3** routed mode (TUN) on a seperate 10.8.0.0/24 VPN subnet rather than placing the phone dicrectly in 192.168.1.0/24 .. As such, when establishing a connection with the router via OpenVPN, it leaves only 192.168.1.1 reachable.
The reason to that is: 
- subnet broadcatst at 192.168.1.255 are dropped at the router, as layer-2 subnet broadcast packets do not cross cross the **TUN** layer.
- The traffic is arriving from a foriegn subnet as it seems to other LAN devices. In other words, LAN devices will see the phone that is connected to this TP-Link router via OpenVPN as 10.8.0.x rather than 192.168.1.x

The workaround to this is to send the wake-on-lan's **magic packet** as a *unicast* directly to the server rather than broadcasting the packet to all network hosts.

A prerequisite to this is that we need to bind the server/edge device's IP and lock its MAC address in the router's ARP table so the router knows which Ethernet port to forward it to after shutdown. We should also keep the DHCP reservation.

Then, in the Wake-on-Lan app, when entering the target details, use the unicast address (which is server's IP address), as in the example below:

<img width="266" height="575" alt="image" src="https://github.com/user-attachments/assets/bd5d7f5c-6ac5-42e1-afe3-27153ab3dad6" />



## Project Structure (`app/src/main`)

- `domain/` — Immutable models 
- `data/` — Local persistence
- `network/` — for connection and packet sending
- `ui/wol/` — Compose screens, dialogs, custom vector icons, and `WolViewModel`
- `ui/theme/` — Material 3 dark theme colors and typography
- `keepRules/rules.keep` — R8 keep rules for persisted enum names

