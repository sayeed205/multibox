# MultiBox Telegram Bot Specification

MultiBox supports connecting to **any self-hosted or custom Telegram bot** that implements the DM handshake and channel-brokering protocol described below. Once connected, MultiBox streams and indexes media directly from the Telegram channels via TDLib—the bot itself only handles authorization, channel discovery, and temporary channel invites.

---

## 1. Purpose & Design Principles

- **Access control:** Maintain an allowlist of authorized Telegram user IDs / usernames and one or more admins.
- **Channel registry:** Map negative private channel IDs (`-100...`) to MultiBox channel purposes (`music`, `video`, `audio`, `subtitle`, etc.).
- **Zero-clutter ephemeral invites:** Issue short-lived join-request invite links (`creates_join_request: true`, e.g. 5-minute TTL), auto-approve matching `chat_join_request` updates, revoke links immediately after use, and scrub invite DMs.
- **Channel permissions:** Promote the bot as an administrator with **"Invite Users via Link"** permission in each registered private channel.
- **Stay out of channels:** Ignore all non-private messages (`chat.type != "private"`) so media channels are never polluted by bot replies.

---

## 2. MultiBox Client Handshake (`MULTIBOX_CONFIG`)

When a user enters a bot `@username` in MultiBox:

1. MultiBox resolves the username (`ChatTypePrivate` backed by a `UserTypeBot`) and sends `/connect` in private DM.
2. MultiBox waits (~12 seconds) for an incoming reply from the bot (`BotHandshakeConfigParser`) and parses one of three outcomes:

### Connected (`MULTIBOX_CONFIG:` Marker)
The reply must include `MULTIBOX_CONFIG:` followed by a JSON object listing all enabled channels:

```text
MULTIBOX_CONFIG:{"channels":[{"id":-1001234567890,"purpose":"video","title":"Movies"},{"id":-1001234567891,"purpose":"audio","title":"Audio"}]}
```

- If the user is not yet a member of one or more channels, include one-time join-request invite URLs (`https://t.me/+...` or `https://telegram.me/+...`) anywhere in the same reply.
- MultiBox automatically:
  1. Submits join requests (`JoinChatByInviteLink`) for every invite link in the reply.
  2. Waits briefly for the bot's `chat_join_request` handler to approve access.
  3. Deletes both the `/connect` command and the bot reply from the DM (`DeleteMessages` with `revoke = true`).
  4. Mutes joined channels permanently and adds the bot + channels into a Telegram **`Multibox`** chat folder.

### Unauthorized
Replies containing `"access denied"` or `"no admin is set yet"` (case-insensitive) trigger MultiBox's unauthorized state, showing the user's Telegram numeric ID and username so an admin can grant access.

### Empty Channels
Replies containing `"no channels are registered"` or `"not configured any media channels"` (case-insensitive) notify the user that the admin has not added any channels yet.

---

## 3. Expected Bot Commands

### User Commands

| Command | Expected Behavior |
| --- | --- |
| `/connect` *(and `/start`)* | Verify caller is authorized. If no channels exist, return an empty-channels notice (`"no channels are registered"`). Otherwise check membership in each registered channel, generate one-time `creates_join_request` invite links only for channels the user hasn't joined, and reply with those links + `MULTIBOX_CONFIG:{"channels":[...]}`. |
| `/cleanup` | Delete previously sent invite prompt messages in the user's DM and revoke any unused invite links. |
| `/whoami` | Return the caller's numeric Telegram ID, `@username`, and role (`admin`, `user`, or `unauthorized`). |
| `/ping` | Reply `"pong"` for quick availability checks. |
| `/help` | List user commands (and admin commands if the caller is an admin). |

### Admin Commands

| Command | Expected Behavior |
| --- | --- |
| `/claimadmin` | Claims initial admin ownership **only when no admin exists yet**; reject subsequent callers. |
| `/allow <user_id\|@username> [admin]` | Authorize a user by numeric ID or `@username` (resolving pending username on first DM if needed), optionally with `admin` role. |
| `/revoke <user_id\|@username>` | Revoke user access (and optionally revoke pending links / remove channel membership). |
| `/users` | List active authorized users and admins. |
| `/addchannel <chat_id> <purpose> [title]` | Verify the bot is a channel admin with invite-link rights, save/update `(chat_id, purpose, title)`, and notify active users with refreshed `MULTIBOX_CONFIG:` if desired. **Convenience form:** allow forwarding any channel message with caption `/addchannel <purpose>` so `<chat_id>` and `<title>` come from `forward_origin.chat` / `forward_from_chat`. |
| `/removechannel <chat_id>` | Unregister/disable a channel by ID. |
| `/channels` | List currently registered channels (`id`, `purpose`, `title`). |

---

## 4. `chat_join_request` Handler

To keep private storage channels locked down:

1. Generate invite links with `creates_join_request: true` and short expiration (e.g., 5 minutes), storing `(invite_link, chat_id, user_id, prompt_msg_id)`.
2. On incoming `chat_join_request`:
   - Confirm the user matches an active allowlisted user and the stored `(invite_link, chat_id, user_id)` pair.
   - Approve (`approveChatJoinRequest`) on match; decline (`declineChatJoinRequest`) if unauthorized or mismatched.
   - Immediately revoke the used invite link (`revokeChatInviteLink`).
   - Delete the DM invite prompt once all links in that prompt are consumed.

---

## 5. Supported Channel Purposes (`TelegramChannelPurpose`)

| Wire Value | Accepted Aliases | Intended Content |
| --- | --- | --- |
| `music` | — | Tagged music tracks (see [CAPTIONS.md](CAPTIONS.md)) |
| `video` | `videos` | Generic split video streams |
| `audio` | `audios` | Generic split audio streams |
| `subtitle` | `sub`, `subs`, `subtitles` | Generic subtitle streams (`.mks`, `.ass`, `.srt`, `.vtt`, `.sup`) |
| `movie_video` | `movies_video` | Movie video streams |
| `movie_audio` | `movies_audio` | Movie audio streams |
| `movie_subtitle` | `movie_subs`, `movie_sub`, `movie_subtitles`, `movies_subtitle` | Movie subtitle streams |
| `show_video` | `shows_video` | TV show video streams |
| `show_audio` | `shows_audio` | TV show audio streams |
| `show_subtitle` | `show_subs`, `show_sub`, `show_subtitles`, `shows_subtitle` | TV show subtitle streams |
| `anime_video` | — | Anime video streams |
| `anime_audio` | — | Anime audio streams |
| `anime_subtitle` | `anime_subs`, `anime_sub`, `anime_subtitles` | Anime subtitle streams |
| `readings` | `reading`, `manga`, `manhwa`, `manhua`, `webtoon`, `novel`, `light_novel` | Readings channel (manga, comics, webtoons, light novels, CBZ/EPUB) |
