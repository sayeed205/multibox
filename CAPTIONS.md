# MultiBox Telegram Captions & Formats

Reference for all Telegram message captions, supported containers/codecs, and channel metadata schemas recognized by MultiBox (`MediaStreamCaptionParser`, `TrackCaptionParser`, `TelegramChannelPurpose`, `TdlibMediaCatalogGateway`, and `VideoCatalogRepository`).

---

## 1. Split-Media Video Catalog (`MediaStreamCaptionParser`)

Split-media uploads (Video, Audio, Subtitles, Extras) attach a compact JSON object in the Telegram message caption (within Telegram's 1,024-character limit). The parser scans balanced JSON `{...}` blocks (ignoring stray braces in surrounding prose and unknown JSON keys) and uses lenient JSON parsing.

### Common Fields

| Key | Required | Accepted Values / Aliases | Notes |
| --- | --- | --- | --- |
| `type` | Yes | `"movie"` (`"movies"`, `"film"`), `"show"` (`"shows"`, `"tv"`, `"series"`), `"anime"` | Determines canonical ID priority and episodic grouping. |
| `kind` | Yes | `"video"` (`"v"`), `"audio"` (`"a"`, `"dub"`), `"sub"` (`"subs"`, `"subtitle"`, `"subtitles"`, `"s"`) | Determines stream role. |
| `ids` | Yes | Object (or top-level keys) with ≥ 1 of: `tmdb`, `imdb`, `anilist`, `mal`, `tvdb` | Values may be integers or strings (`"tt0903747"` lowercased). Overlapping ID sets merge to the same title. |
| `s` | Episodic | Integer (`season` alias accepted) | Season number (`0` forced for movies). Defaults to `1` if `e` or `extra` is set on shows/anime without `s`. |
| `e` | Regular Episodes | Integer (`episode` alias accepted) | Episode number (`0` forced for movies and extras). Episodic uploads without `extra` must include `s` or `e`. |
| `cut` | Movies (Optional) | String (`edition` alias accepted, e.g. `"Extended Cut"`, `"Director's Cut"`) | Groups distinct movie cuts/editions cleanly so audio & subtitle streams never cross-match between editions. |
| `extra` | Extras Only | `{"cat": "<category>", "name": "<title>", "id": "<slug>"}` | Marks attachment as an Extra instead of a regular episode. |
| `group` | No | String (e.g. `"ReleaseGroup"`) | Release/fansub group displayed in quality/track labels. |

#### Canonical ID Priority (`MediaExternalIds.canonicalTitleKey`)
- **`anime`:** `anilist` → `mal` → `tmdb` (`tv`) → `imdb` → `tvdb`
- **`show`:** `tmdb` (`tv`) → `imdb` → `anilist` → `tvdb` → `mal`
- **`movie`:** `tmdb` (`movie`) → `imdb` → `anilist` → `tvdb` → `mal`

#### `extra.cat` Categories (`MediaExtraCategory`)
`"featurette"` · `"deleted_scene"` · `"interview"` · `"behind_the_scenes"` · `"trailer"` · `"short"` · `"gag_reel"` · `"other"` (unknown values map to `"other"`).
`extra.name` is required inside `extra`; `extra.id` links the Video, Audio, and Subtitle uploads of the same extra (falls back to a slugified `name` if omitted).

---

### `kind: "video"` Fields

| Key | Required | Values / Notes |
| --- | --- | --- |
| `res` | No | Resolution label such as `"2160p"`, `"1440p"`, `"1080p"`, `"720p"` (falls back to video height or filename). |
| `codec` | No | `"hevc"` (`h265`, `x265` → `HEVC`), `"h264"` (`avc`, `x264` → `H.264`), `"av1"`, `"vp9"`. Still-image codecs (`mjpeg`, `png`, `webp`, `bmp`, `gif`, `tiff`) are skipped. |
| `bit` | No | Integer bit depth; values `>= 10` display as `10-bit`, `12-bit`, etc. |
| `hdr` | No | Dynamic range tag: `"DV"`, `"HDR10+"`, `"HDR10"`, `"HLG"`. |
| `seg` | No | Intro/outro skip segments map (ignored on non-video streams and extras): `{"<type>": [startSec, endSec]}`. |

#### Supported `seg` Keys (`MediaSegmentKind`)
Each entry maps a segment key to `[startSec, endSec]` (`0 <= startSec < endSec`):
- `"op"` — Intro *(skippable)*
- `"ed"` — Outro *(skippable)*
- `"recap"` — Recap *(skippable)*
- `"preview"` — Preview *(skippable)*
- `"credits"` — Credits *(skippable)*
- `"post"` — Post-Credits *(shown, not auto-skipped)*

---

### `kind: "audio"` Fields

| Key | Required | Values / Notes |
| --- | --- | --- |
| `lang` | Recommended | ISO 639-1/639-2 code (`eng`, `jpn`, `hin`, `spa`, `por`, `fre`/`fra`, `ger`/`deu`, `ita`, `rus`, `ara`, `kor`, `zho`/`chi`, `ben`, etc.). `"und"` is omitted in UI labels. |
| `codec` | Recommended | `"opus"` (`Opus`), `"aac"` (`AAC`), `"eac3"` (`DDP`), `"ac3"` (`AC3`), `"dts"`/`"dca"` (`DTS`), `"truehd"`/`"mlp"` (`TrueHD`), `"flac"` (`FLAC`), `"vorbis"` (`Vorbis`), etc. |
| `ch` | No | String (`"2.0"`, `"5.1"`, `"7.1"`) or channel count integer (`1`→`"1.0"`, `2`→`"2.0"`, `3`→`"2.1"`, `4`→`"4.0"`, `5`→`"5.0"`, `6`→`"5.1"`, `7`→`"6.1"`, `8`→`"7.1"`, others→`"Nch"`). |
| `title` | No | Track note such as `"Commentary"` or `"English Dub"`. Including `"commentary"` marks the track as commentary (sorted last, skipped for default auto-pick). |

---

### `kind: "sub"` Fields

| Key | Required | Values / Notes |
| --- | --- | --- |
| `lang` | Recommended | Primary ISO language code (defaults from `langs[0]` if omitted). |
| `title` | No | Track title for single-track uploads (e.g. `"Full"`, `"Signs-Songs"`, `"English (SDH)"`, `"Commentary"`). Titles containing `"commentary"` sort last and are skipped for default auto-pick; `"N subs, M fonts"` placeholders are ignored. |
| `langs` | No | Array of distinct language codes for multi-language `.mks` bundles (e.g. `["eng","spa","por"]`). |
| `subs` | No | Array of bundled subtitle track descriptors (e.g. `["ENG: Signs-Songs","ENG: Full"]`). MultiBox displays up to 3 entries + `(+N)`. |

### Examples

```json
// TV Show Video with segments
{"type":"show","ids":{"tmdb":1396,"imdb":"tt0903747","tvdb":81189},"s":1,"e":1,"kind":"video","res":"1080p","codec":"hevc","bit":10,"group":"GroupA","seg":{"recap":[0,42.5],"op":[43,80]}}

// Anime Video with segments
{"type":"anime","ids":{"anilist":16498,"mal":16498,"tmdb":1429,"imdb":"tt2560140","tvdb":267440},"s":1,"e":1,"kind":"video","res":"1080p","codec":"hevc","bit":10,"group":"GroupB","seg":{"op":[92.1,182.1],"ed":[1330,1420]}}

// Audio (dialogue and commentary)
{"type":"show","ids":{"tmdb":1396,"imdb":"tt0903747","tvdb":81189},"s":1,"e":1,"kind":"audio","lang":"eng","codec":"dts","ch":"5.1"}
{"type":"show","ids":{"tmdb":1396,"imdb":"tt0903747","tvdb":81189},"s":1,"e":1,"kind":"audio","lang":"eng","codec":"aac","ch":"2.0","title":"Commentary","group":"GroupA"}

// Single-track and multi-track .mks Subtitles
{"type":"show","ids":{"tmdb":1396,"imdb":"tt0903747","tvdb":81189},"s":1,"e":1,"kind":"sub","lang":"eng","title":"English"}
{"type":"anime","ids":{"anilist":16498,"mal":16498},"s":1,"e":1,"kind":"sub","lang":"eng","group":"GroupB","subs":["ENG: Full","ENG: Signs-Songs"]}

// Movie & Alternate Cut / Featurette
{"type":"movie","ids":{"tmdb":27205,"imdb":"tt1375666"},"kind":"video","res":"2160p","codec":"hevc","bit":10,"hdr":"HDR10"}
{"type":"movie","ids":{"tmdb":603,"imdb":"tt0133093"},"cut":"Extended Cut","kind":"video","res":"1080p","codec":"hevc"}
{"type":"show","ids":{"tmdb":1396,"imdb":"tt0903747","tvdb":81189},"s":1,"extra":{"cat":"deleted_scene","name":"Extended Opening","id":"ext_opening"},"kind":"video","res":"1080p","codec":"hevc","bit":10}
```

---

## 2. Music Catalog (`TrackCaptionParser`)

Used in `MUSIC` Telegram channels on `MessageAudio` or audio `MessageDocument` uploads:

```json
{"codec":"alac","track_id":"1738291045"}
```

| Key | Required | Accepted Values |
| --- | --- | --- |
| `track_id` | Yes | Apple Music track ID string or number matching `^[A-Za-z0-9._-]{1,64}$` (`trackId` alias accepted). |
| `codec` | Yes | Normalized forms: `"alac"` → `alac`; `"ec-3"`, `"ec3"`, `"e-ac-3"`, `"eac3"`, `"atmos"`, `"dolby"`, `"dolby-atmos"` → `ec-3`; `"aac"`, `"m4a"` → `aac`; any non-blank string (e.g. `"flac"`) preserved lowercased. |

---

## 3. Supported Container & Document Formats (`TdlibMediaCatalogGateway`)

Documents uploaded as `MessageDocument`, `MessageVideo`, or `MessageAudio` are picked up when their caption contains `"kind"`, their MIME type starts with `video/` or `audio/`, or their extension matches:

- **Video:** `.mkv`, `.mp4`, `.webm`, `.mov`, `.avi`, `.m4v`, `.ts` *(Matroska `.mkv` with front-loaded `Cues` recommended)*
- **Audio:** `.mka` *(recommended for all codecs—losslessly stores front-loaded Matroska `Cues` & block timestamps)*, `.m4a`, `.aac`, `.eac3`, `.ec3`, `.ac3`, `.flac`, `.opus`, `.ogg`, `.mp3` *(also raw `.dts` supported for playback, though raw VBR `.dts` lacks seek tables)*
- **Subtitles:** `.mks` *(Matroska subtitle bundle with embedded fonts + `.ass`/`.ssa`/`.srt`/`.vtt`/`S_HDMV/PGS`)*, `.ass`, `.ssa`, `.srt`, `.vtt`, `.sup`

---

## 4. Channel Purposes (`TelegramChannelPurpose`)

Channel `purpose` values accepted in any self-hosted bot config (`MULTIBOX_CONFIG:` JSON payload) or channel mapping:

`music` · `video` · `audio` · `subtitle` (`sub`, `subs`) · `movie_video` · `movie_audio` · `movie_subtitle` · `show_video` · `show_audio` · `show_subtitle` · `anime_video` · `anime_audio` · `anime_subtitle` · `comics`
