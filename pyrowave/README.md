# PyroWave (Vibepollo's codec) for Pocket Nexus

* `vendor/` — [PyroWave](https://github.com/Themaister/pyrowave) (MIT, Hans-Kristian Arntzen) at
  commit `186f0393`, the bitstream Vibepollo encodes (`PYROWAVE_BITSTREAM_ID`), with the Granite
  subset it links (MIT), exactly as Nonary's moonlight-qt vendors it (its patches in
  `vendor-patches/`, none of which change the bitstream; `vendor/VENDOR.txt`).
* `src/main/cpp/pw_framing.*` — a frame's records for the decoder, ported from Nonary's
  moonlight-qt `pyrowaveframing.cpp` (GPLv3) for whole frames.
* `src/main/cpp/pw_session.*` — our own: a Vulkan 1.3 device shared with PyroWave, the decode into
  three planes, and the YCbCr-to-RGB draw to a swapchain on the stream's surface (never
  pre-rotated, as the built-in Lossless Scaling).
* `src/main/cpp/shaders/` — that draw's shaders; `present_spv.h` is generated from them with
  glslang (`glslang -V --target-env vulkan1.1`).

The negotiation lives in the vendored moonlight-common-c (app/src/main/jni/moonlight-core/
moonlight-common-c/POCKET_NEXUS.md).
