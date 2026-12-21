# X2 browser share previews

On a Pixel 8 Pro running API 37, Vanadium shared a single valid URL in
EXTRA_TEXT with a URI in its single ClipData item. The original handler
rejected the whole share and opened a blank form. A temporary diagnostic
build confirmed that the text parsed, with no stream or nested intent.
The diagnostic logging was removed before testing the fix.

Allow a content URI on the single item without opening it, reading it or
coercing it to text. Only EXTRA_TEXT can supply the host and port. Keep
rejecting other URI schemes, nested intents, streams, data and multi-item
shares. No changes to parsing, navigation or confirmation.

ShareChooserTest.browserPreviewNeverSuppliesTheDestination failed on the
original code and when the old URI rejection was restored. It passed with
the fix, including missing or invalid text and a different preview authority.

## Device check

Used the isolated FOSS phonecheck8 build. Shared a synthetic loopback page
through Vanadium's Share menu and Android's sheet. The chooser showed the
host and explicit TLS port, dropped the path and left Ping history empty.
One tap on Run sent four loopback pings with four replies. History contained
one row before and after rotating to landscape and back. Closed the test tab,
removed the temporary loopback forwarding rule and cleared phonecheck8
without uninstalling it. Verified Private DNS and proxy remained null and
auto-rotation was enabled. No screenshots retained.

No physical runs of DNS, TLS, Traceroute or WHOIS, other browsers or GPlay.
