HaGeZi Multi PRO attribution

mYouTube downloads the Adblock-format HaGeZi Multi PRO list from:
https://github.com/hagezi/dns-blocklists

The build converts only plain host-anchored rules (||domain^) into a local
host list for WebView subrequest filtering. Filter options, exceptions,
cosmetic rules, and other advanced syntax are not imported.

The original HaGeZi DNS public resolver service is documented at:
https://github.com/hagezi/dns-servers

This app does not send DNS queries to that public resolver. It applies the
compatible host rules locally because Android WebView does not provide a
per-app DNS resolver API.

The HaGeZi blocklist is licensed under GNU GPL v3.0. See LICENSE.
