# Third-party source notices

## LibreTube playback integration

- Upstream: https://github.com/libre-tube/LibreTube
- Pinned source revision: fdaac35017df039df00f74571d5375d9e0d9c6e8
- License: GNU General Public License v3.0 (GPL-3.0)
- Source: `third_party/LibreTube` Git submodule
- License text: https://github.com/libre-tube/LibreTube/blob/fdaac35017df039df00f74571d5375d9e0d9c6e8/LICENSE

The experimental native player uses NewPipe Extractor and AndroidX Media3, following the extraction and playback architecture used by LibreTube. The pinned upstream source remains available as a submodule reference.

This is an initial integration slice: NewPipe Extractor resolves a muxed stream and Media3 plays it. LibreTube's complete SABR/UMP pipeline, advanced adaptive track selection, captions, and SponsorBlock playback integration are not yet connected.

Retain upstream notices and comply with GPL-3.0 requirements for distributed combined or derivative work.
