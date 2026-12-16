# SoUrCe NaVa Telegram Bot

Arabic Telegram bot for group and channel moderation, welcome messages, required-channel membership, media tools, and owner controls.

## Run

1. Use Python 3.13 or newer.
2. Install dependencies with `python3 -m pip install -r requirements.txt`.
3. Provide the bot token securely as `TELEGRAM_BOT_TOKEN` through the host's secret manager. Do not put it in this archive, source code, or a committed `.env` file.
4. Set `TELEGRAM_OWNER_ID` to the numeric Telegram ID of the person who should control the owner panel. It is required; this project does not assign owner access to a bundled account.
5. Start with `python3 -u bot-26.py`.
6. For voice playback, open **Owner Control → إعداد Telegram API** in the bot's private chat and set the API ID and API Hash. The owner-panel values are saved in `bot_state.json` (file permissions are restricted); legacy `VOICE_API_ID` and `VOICE_API_HASH` environment settings remain supported as fallbacks. Then connect the assistant account from the owner's private bot panel. The account session is not included in this archive.

When a playback command is requested, the assistant account tries to join that chat automatically. Public chats use their username; private chats require the bot to be able to provide an invite link. Any temporary invite link is revoked after the join attempt. The bot cannot bypass private-chat access restrictions.

## Channel moderation through the assistant account

Channel promotion, demotion, bans, unbans, administrator post-muting, and automatic anti-purge recovery/sanctions are executed by the connected assistant account through Pyrogram. Before acting, the bot checks that this account is connected, is an administrator in the selected channel, and has the required rights: **Add New Admins** for promotion/demotion and **Ban Users** for ban/unban. Banning an administrator requires both rights. The bot does not fall back to performing these actions with the Bot API if the assistant is missing or lacks rights.

Add the linked assistant account to the channel and grant those rights manually. In the bot's private chat, select the channel and send `فحص الحساب المساعد` to check its current status. If someone posts a channel command while the assistant is not an admin, the bot replies to that command with the assistant's automatically detected, clickable `@username` and asks for the required promotion. For channel commands posted inside the channel, the bot account still needs permission to post messages so it can receive/respond to commands and publish alerts.

For protected channels, title/photo monitoring polls at a 1-second interval for up to 10 configured channels and increases the interval (up to 5 seconds) as the number of protected channels grows to limit API load. When an admin-log change is detected, the saved title/photo is restored before actor sanctions are processed. Telegram API and network latency still apply, so this is not hard real-time.

The `منع الإباحية` filter is automatically enabled for each group or channel the bot discovers; an administrator can later disable it for an individual chat from the protection panel. It uses the local [NudeNet detector](https://pypi.org/project/nudenet/) and samples up to 30 evenly spaced video frames locally with OpenCV; media is not sent to a moderation API. Lower-confidence detections of exposed genitalia/anus and lower thresholds for exposed breasts/buttocks are treated as nudity and deleted with a warning; only high-confidence genitalia/anus detections trigger an automatic ban for non-admin group members. Owner and administrator media is also scanned and deleted when flagged, but those accounts are not automatically banned. The filter checks image/video media, not text or destination URLs, and only scans media that the Bot API can download within 20,000,000 bytes. If scanning fails, the media is left in the chat and the owner is notified once per chat; if the bot lacks delete rights, Telegram prevents the filter from enforcing deletion.

## Progressive sanctions and join-raid protection

Both protections are **off by default** for each group. Enable them from that group's protection panel or with `تفعيل العقوبات التدريجية` and `تفعيل حماية الانضمام الجماعي`. Bulk **تفعيل الكل** deliberately does not enable these automatic actions.

With progressive sanctions enabled, ordinary content-filter violations retain the existing warning behavior and use a separate strike counter per group, user, and filter. Strikes expire after 30 days. The default is a timed mute at strike 3 (1 hour) and a ban at strike 6. Set group-wide thresholds with `حدود العقوبات 3 6 1` (mute strike, ban strike, mute hours), or override one filter with a command such as `حدود العقوبات spam 3 6 1`. Filter keys include `links`, `spam`, `buttons`, `stickers`, `photos`, `videos`, `voice`, `documents`, `gifs`, `forward`, `usernames`, `english`, and `other`. Values are bounded to prevent accidental extreme settings. The profanity filter keeps its existing, separate warning/punishment controls.

Join-raid protection defaults to 10 new human members within 60 seconds. Set another limit with `حد حماية الانضمام 10 60` (member count, window in seconds). When the limit is reached, the bot attempts to stop member messages and invitations, stores emergency mode, and alerts the group and configured owner; it does **not** demote or punish an admin. After reviewing the event, an authorized group admin can use `الغاء طوارئ` to reopen the group. The bot needs administrator rights that allow changing group permissions. Telegram's Bot API does not expose account-creation dates, so this guard does not use account age as a signal.

The existing link filter checks visible URLs, Telegram link entities, and hidden text links, including shortener domains; the existing spam filter also detects duplicate messages and message bursts.

## Profanity filter, warnings, and punishment

The per-chat `منع السب` filter checks message text and media captions. Its local dictionary matcher normalizes Arabic diacritics and letter variants, tatweel, zero-width/bidi characters, repeated letters, punctuation/space inserted between letters, common Arabic affixes, selected Greek/Cyrillic lookalikes, and common Arabizi digits in Latin text. It uses Unicode word boundaries to avoid arbitrary substring matches. This improves evasion resistance, but it remains a finite word/phrase dictionary, not a semantic AI classifier; it can miss new spellings and can still flag listed insults used non-abusively.

In the protection panel, tap the `منع السب` name to open its controls; the controls are available only after the filter itself is enabled. The main protection list stays focused on each filter's name and on/off switch.

Warnings and automatic punishment have separate toggles for each chat. The defaults are warnings enabled, punishment disabled, and 3 violations before punishment; the threshold can be set from 1 to 20. Counts are per user and chat and survive restarts. To limit warning spam, the bot normally sends at most one warning per user every 8 seconds, but still counts every detected violation. Turning warnings off does not stop counting if punishment is enabled. A successful punishment resets that user's counter for the chat.

In each group, the bot owner or the user who added that group can choose the automatic punishment from the protection panel: permanent mute (until manually unmuted), a timed mute from 1 to 8,760 hours (default 1 hour), or a permanent group ban. The choice is saved separately for each group and is applied after the configured warning threshold. In channels, where publishers are administrators, the connected assistant demotes and bans the identified author after the threshold; this requires the assistant's **Add New Admins** and **Ban Users** rights. Channel profanity posts can still be deleted when the signature does not identify an author, but that unknown author cannot accrue a counter or be punished. The bot needs delete-message rights to remove profanity; group mutes require restrict-member rights, while group bans require ban-member rights. Group administrators and the configured bot owner retain their existing protection exemptions.

If YouTube blocks a search with a sign-in check, the owner can upload a Netscape-format YouTube Cookies document from **Owner Control → Cookies YouTube** in the bot's private chat. Keep that file private; it is excluded from this archive.

The command `كشف @username` (or `كشف username`) resolves a public Telegram username through the active assistant account and returns only the display name, username, account ID, and profile link. Phone numbers, bios, and last-seen details are not returned.

## Owner panel

The owner opens the private owner panel with `/m`; it is available only to the configured owner ID. Use **Mandatory Subscription** there to select a group and configure its required channels, and **إعداد Telegram API** to set the voice API credentials.

## Welcome messages

Open a group's settings and tap **الترحيب** to choose **الترحيب الافتراضي** (the existing greeting) or **الترحيب المخصص**. The selected greeting type and message delivery are separate states; pressing **تفعيل الترحيب الافتراضي/المخصص** selects the type and enables delivery, while the clearly labelled **إيقاف استقبال الترحيب** button pauses it. Custom greetings support Telegram message entities such as bold, italic, underline, strikethrough, spoiler, code, and links when the template is sent from Telegram with those formatting options applied. The custom-welcome settings include an in-bot **شرح المتغيرات مع أمثلة** screen. Placeholders are literal tokens and must be copied exactly:

| Token | Meaning and example |
|---|---|
| `{{time}}` | Join time in Saudi Arabia time, 12-hour format; e.g. `02:35 م`. |
| `{{date}}` | Join date as day/month/year; e.g. `31/10/2026`. |
| `{{day}}` | Arabic weekday; e.g. `السبت`. |
| `{{name}}` | Display name without a link; e.g. `محمد علي`. |
| `{{username}}` | `@username` if available; otherwise `بدون يوزر`; e.g. `@mohamed_ahmed`. |
| `{{mention}}` | Display name linked to the user's Telegram profile; e.g. `محمد علي` (clickable). |
| `{{id}}` | Numeric Telegram user ID; e.g. `123456789`. |
| `{{group}}` | Group title; e.g. `جروب العيلة`. |

Example template: `أهلاً {{mention}}! نورت {{group}}. دخلت يوم {{day}} الموافق {{date}} الساعة {{time}}.` Custom media can be a fixed uploaded photo/image URL, the joining member's profile photo when available, an uploaded MP4 video, an uploaded GIF/Telegram animation, or no media. Select **الوسيط** in the custom-welcome menu and send the requested media to the bot in the private chat; video and GIF are stored separately per group and sent with the welcome text, formatting entities, and inline buttons. Up to eight inline buttons can be configured with no color or a supported button style, and each can open a URL or do nothing. Welcome settings are stored separately per group.

## Dashboard privacy

Each user's regular settings panel lists only the channels and groups they added. Owner-only tools remain restricted to the configured owner.

## Included

- Bot source
- Public flag data and image/font assets
- Python dependency list

## Intentionally excluded

This archive does not include the bot token, `.env`, cookies, saved Telegram assistant sessions, `bot_state.json`, legacy V2 database data, or lock/cache files. The bot creates fresh local state when it starts.

Do not commit or share `bot_state.json`: it contains bot configuration and assistant-account session data.

The voice/video call player needs a separately configured Telegram assistant account. No assistant session is bundled.
