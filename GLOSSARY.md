# Multibox

Multibox is a local-first and Telegram-backed personal media hub spanning Music, Video (Movies, Shows, Anime), and Readings (Manga, Webtoons, Comics, Novels).

## Language

**Bot Binding**:
The persisted link between the user's Telegram account, one chosen Multibox Telegram bot, and that bot's assigned channels.
_Avoid_: Bot config, bot token, music bot binding

**Assigned Channel**:
A Telegram channel granted by the connected bot and tagged with one media purpose (`music`, `movies`, `shows`, `anime`, `readings`, `video`, `audio`, `subtitle`).
_Avoid_: Selected chat, target group

**Channel Index**:
The locally stored catalog rows derived from Telegram channel messages (`media_titles`, `media_episodes`, `telegram_media_streams`, `telegram_track_variants`, `reading_series`, `reading_chapters`), cleared on bot disconnect while keeping offline downloads.
_Avoid_: Remote cache, message mirror

**Library**:
Titles or series whose media files exist in at least one Assigned Channel or on local device storage.
_Avoid_: Collection, catalog (when contrasting uploaded items with unuploaded search hits)

**Online Preview**:
An ephemeral detail view constructed from external metadata providers for a title not yet present in the Library.
_Avoid_: Stub model, search sheet

**Stream Bundle**:
A chosen triplet of video, audio, and subtitle streams selected for playback of one Movie, Episode, or Extra.
_Avoid_: Playback variant, media group

**Expected Sequence**:
The ordered list of positive integer chapters or episodes combining Library uploads with dimmed missing entries inferred from gaps or external metadata counts.
_Avoid_: Placeholder list, gap list
