TIBEB Offline Craft Video Directory
===================================

The bundled offline cultural-heritage and craft videos reside at:
  - /videos/cultural-heritage/tibeb-bg-1080.mp4 (1920x1080 H.264/AVC MP4, ~13.7 MB)
  - /videos/crafts/woodwork/gamo-wood-carving.mp4 (Gamo People traditional wood carving H.264/AVC + AAC MP4, ~8.2 MB)
  - /videos/crafts/pottery/pottery-decorating-clay.mp4 (Ethiopian pottery decorating clay H.264/AVC + AAC MP4, ~13.9 MB)

Architectural notes:
1. Application startup and HomeScreen intentionally keep zero automatic video decoding to guarantee sub-second cold boot and low memory consumption.
2. Users can play heritage media on demand in Story Access via an offline non-blocking modal dialog backed by `HomeVideoCatalog` (lazy extraction to `%LOCALAPPDATA%\TIBEB\cache\videos\`).
3. JavaFX Media on Windows requires H.264/AVC Baseline/Main/High profile `.mp4` streams; third-party Wikimedia `.webm` (VP8/VP9) videos checked during research (`ET_Bahir_Dar_asv2018-02_coffee_roasting_video.webm` [146 MB, FAL] and `Axum 1969.webm` [34 MB]) were deliberately excluded to avoid unsupported native playback errors and bloated installers.
4. External H.264 `.mp4` files with verified reuse licenses may be placed inside `%LOCALAPPDATA%\TIBEB\cache\videos\` without modifying the installer.
