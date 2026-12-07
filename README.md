# Tunnel Bridge (prototype)

An Android foreground service that exposes a password-protected SOCKS5 TCP proxy on a detected private Wi-Fi/hotspot IPv4 address. It does not create a VPN or provide internet access by itself. Outbound sockets are left to Android's active network routing, so they may use an existing VPN only when that VPN includes this app's traffic.

## Use

1. Connect the phone's VPN and enable its Wi-Fi hotspot.
2. Start Tunnel Bridge. It displays the hotspot-side address, port `1080`, username `pc`, and a random password.
3. Connect the Windows computer to the phone's hotspot.
4. Configure a SOCKS5 proxy in a browser that supports SOCKS5 (for example Firefox). Do not use Windows' HTTP proxy screen for this SOCKS5 endpoint.
5. Test only with sites permitted by the active connection and data plan. This project does not convert or expand a carrier plan.

## Prototype limits

- TCP `CONNECT` only; no UDP relay, transparent system-wide routing, DNS proxy, or automatic hotspot control.
- The app binds only to a detected private Wi-Fi interface address. Some Android vendors hide or rename hotspot interfaces; in that case the server will report that it could not find a hotspot address.
- Whether traffic goes through another VPN app depends on that app's per-app routing and Android's active VPN rules. If the companion app is excluded, traffic may fail or use the ordinary network.
- The app cannot attach to or modify IzOne Max's private tunnel. It can only use Android's normal routing for its own outbound sockets.

## Build

Open this folder in Android Studio (JDK 17+), allow Gradle sync, then build the debug APK. This workspace has no Android SDK or Gradle installation, so an APK could not be built here.
