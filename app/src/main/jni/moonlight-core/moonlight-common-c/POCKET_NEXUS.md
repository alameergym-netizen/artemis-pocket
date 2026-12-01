moonlight-common-c, vendored for Pocket Nexus

- Base: ClassicOldSong/moonlight-common-c c999436 (Artemis), enet cgutman/enet 115a10b.
- Added: PyroWave negotiation from Nonary/moonlight-common-c 57def66 ("feat: negotiate the
  PyroWave codec", the protocol of Vibepollo, docs/pyrowave-protocol.md there), with one
  change: a host advertising another PyroWave bitstream revision than PYROWAVE_BITSTREAM_ID
  is not offered PyroWave (the stream uses the usual codecs instead of decoding garbage).
