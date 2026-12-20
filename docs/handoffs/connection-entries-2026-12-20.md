# Launcher shortcuts and connection tile

The launcher offers Diagnosis, Ping, LAN scan and Speed test. Each static
shortcut targets MainActivity in the installed variant and carries an existing
netlens://feature route with no query. Launching a shortcut never requests an
active test. Diagnosis reads Android’s passive network evidence when opened.

Check connection is the second tile. The other tile reports the last security
score, a different question. Opening Quick Settings or tapping the new tile
reads the same passive evidence as Diagnosis off the main thread. A sign-in
page or missing validation takes precedence over VPN status. No endpoint test
or network name. Android 13+ users can request the tile after the passive check
finishes. Only tapping Add triggers the system UI. The offer is hidden for the
current saved screen after success and may reappear on a later visit. Android
can report an already installed tile.

LauncherShortcutsTest parses packaged intents for the app variant. The tile
test covers all passive states. Removing the portal branch failed that test,
then git checkout restored it. The Diagnosis UI test checks the offer and tap.
No phone use. Two launchers, real icon rendering, Quick Settings refresh and
the system add dialog remain unverified on hardware.
