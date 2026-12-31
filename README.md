# MailDaemon for Android

The Android app of [MailDaemon](https://github.com/abnormisdictum/MailDaemon): a native companion app (Kotlin, Jetpack Compose, Android 8
or newer) that uses the same REST API as the web interface. It covers daily
mail work:

- Sign-in with a password, an authenticator or recovery code, or single
  sign-on. Accounts that must first change their password or set up
  two-factor sign-in are sent to the web app. Passkeys work in the web app
  only.
- The folder drawer with every account, its folders (create, rename and
  delete by long press, check for new mail) and tags.
- The message list, grouped into starred, important, other and low
  importance, with search, filters, sorting, pull to refresh, and long press
  for multi-select with bulk actions (read, star, importance, tags, move,
  delete here or also on the server), as in the web app.
- Reading: the server's sanitized HTML in a WebView with scripts off that
  can only reach the MailDaemon server (remote images only on request,
  through the server's proxy); links open in the browser. Attachments open
  in other apps or are saved.
- Writing, replying and forwarding with attachments, and an AI draft.
- Ask AI, with proposals to apply or cancel; AI summaries; rules, with
  preview and run; notification and automatic-tagging settings.

Swipe actions: swiping a message in the list does what you choose in
Settings → Swipe actions, separately for right and left: mark as read or
unread, star, archive, move to junk, delete (which asks whether to delete in
MailDaemon only or on the mail server too), or nothing. Right marks as read
and left archives until you change it.

Mail accounts, security and administration stay in the web app.

The app keeps its session cookie encrypted with a key in the Android
Keystore and excludes its data from backups. It requires `https://` unless
the user explicitly allows unencrypted connections for a server on their own
network. App sessions (the app sends `X-MailDaemon-App`) last *System
settings → Security → App session lifetime* (30 days by default); users end
them under *Account → Signed-in devices*.

Single sign-on from the app uses the browser: the app sends a hash of a
one-time secret with `POST /auth/oidc/start`, the identity provider sends the
browser back to MailDaemon, which redirects to `maildaemon://sso` with a
single-use code valid for 2 minutes. The app exchanges the code and the
secret for a session with `POST /auth/oidc/app`; another app that catches
the redirect has the code but not the secret.

## Network access and dependencies

The app connects to one server only: the MailDaemon server chosen at setup.
There is one exception, off until you turn it on: [updates](#updates).
- **Every request is checked:** each request the app sends is compared with
  that server's address (scheme, host and port) and refused otherwise,
  redirects included.
- **Email view:** loads only from the server (remote images through the
  server's proxy). The system WebView's Safe Browsing lookups and usage
  metrics are turned off.
- **Everything is in the APK:** every library, icon and font is packaged,
  and the app has no analytics or crash reporting.
- **No Google services:** the app does not use Google Play services or
  Firebase. The build fails if a dependency brings in Google Play services,
  Firebase, Google's HTTP client or a crash reporter. CI also checks the
  built APK's classes and manifest and lists its permissions.
- **Notifications** come through the UnifiedPush distributor app you choose
  (such as ntfy), which connects to your organization's push server; the
  MailDaemon app itself opens no connection for them.

Other apps do their own networking when you use them from MailDaemon: the
browser for single sign-on and for links you open, an app store when you
tap *Get ntfy*, and the distributor app. Android itself resolves the
server's name (DNS) and updates the system WebView.

It runs on Android 8.0 (API 26) and newer, on AOSP builds such as LineageOS
or GrapheneOS, without Google Play services, rooted or not. Where the phone
lacks a part it uses:
- no WebView: messages are shown as text;
- no browser: single sign-on says it needs one;
- a keystore that does not work: the session is kept in memory only, and
  you sign in again after a restart.

## Updates

**Settings → Updates** can look for a newer version of the app while you
use it, as often as you choose (every 15 minutes to every 5 days, or never),
or when you tap *Look now*. A dialog then offers it: *Update* downloads and
installs it, *Not today* leaves you alone for a day.

- **Off by default**, because it is a connection besides your server. It goes
  to this repository's releases on GitHub (`api.github.com`, `github.com` and
  GitHub's file storage) and nowhere else, over `https`. Nothing about you or
  your server is sent along.
- **Checked twice:** the APK must have the SHA-256 fingerprint GitHub gives
  for it, and Android only installs it over the app if it is the same app,
  signed with the same key.
- **Android asks once** whether MailDaemon may install apps. From Android 12
  on, a tap on *Update* is enough after that.

## Building the APK

The `ci` workflow lints, runs the tests and builds the signed release APK once
for every pull request. It is kept under the run's artifacts for 90 days.
Merging builds nothing: it uses that APK again, unless `main` changed in the
meantime. To publish a release, raise `versionName` in `gradle.properties` in
the pull request; merging it makes the tag and the GitHub release, with the
APK and its SHA-256 sum. Signing needs these repository secrets:

| Secret | Value |
|---|---|
| `MD_KEYSTORE_BASE64` | The keystore, as `base64 -w0 release.jks` |
| `MD_KEYSTORE_PASSWORD` | Its password |
| `MD_KEY_ALIAS` | The key's alias |
| `MD_KEY_PASSWORD` | The key's password |

```sh
keytool -genkeypair -v -keystore release.jks -keyalg RSA -keysize 4096 -validity 10000 -alias maildaemon
```

Locally, with the Android SDK: `./gradlew assembleDebug`, or
put `storeFile`, `storePassword`, `keyAlias` and `keyPassword` in
`keystore.properties` (ignored by git) for signed release builds.

## Notification buttons

Each mail notification has **Reply**, **Mark as read** and **Delete**, and,
when it is opened, a red **SPAM** button beside the subject. Reply opens the
app on a reply with the keyboard ready; the others work without opening it,
through the app's own session and only against your MailDaemon server. Delete
asks in a small dialog where to delete, unless Settings says so already. SPAM
marks the message as spam: it goes where your spam settings say, and your
filter learns from it. Delete and SPAM need the phone to be unlocked.

Android shows at most three buttons of its own, as plain text, and only when
the notification is opened. That is why SPAM is part of the notification
itself.

## Alfodr Launcher

[Alfodr Launcher](https://github.com/abnormisdictum/Alfodr-Launcher) and its
assistant can use your mail on the phone, if you let them: **Settings →
Alfodr Launcher** has a switch each for reading, pictures of emails, sending,
moving and deleting. All are off at first, and go off again when you sign out
or change servers. *Let AI use your mail* turns everything off at once and
keeps the positions of the others.

- **Closed by default:** while everything is off, Android offers the door
  (a content provider, `door/LauncherDoor`) to no app at all.
- **One app only:** each call is checked against the launcher's package name
  and the certificate its releases are signed with. This needs Android 9.
- **Only while the phone is unlocked.**
- **MailDaemon asks you** before it sends, moves or deletes anything, every
  time. The launcher shows or speaks the question and brings back your answer;
  the assistant sees neither. Before the assistant reads, you are asked once
  per chat, every time or never, as you choose.
- **What it did** lists what was asked, what you answered and what came of it.
  The list stays on the phone for 30 days and goes when you sign out.
- **Login codes** in a mail are hidden from the assistant.
- MailDaemon itself still connects to your MailDaemon server only. Mail the
  assistant reads goes to the AI you set up in the launcher.

The two apps pass each other messages in the format of
[MCP](https://modelcontextprotocol.io/specification/2026-07-28), version
2026-07-28, through Android itself. There is no port and no network
connection: nothing outside the phone can reach it, and it is not an MCP
server a computer could connect to.

The launcher finds the door by the action `io.github.abnormisdictum.TOOLS` and
calls `ContentResolver.call` on `content://io.github.abnormisdictum.maildaemon.launcher`
with the method `mcp` and one JSON-RPC request in the extras (`message`); the
result holds the answer (`message`). It understands `server/discover`,
`tools/list` (only what is switched on), `tools/call` and
`subscriptions/listen`. The tools for the assistant, defined in
`door/MailTool`:

| Tool | Values |
|---|---|
| `mail_accounts` | |
| `mail_folders` | `account`? |
| `search_mail` | `words`? `from`? `account`? `unread`? `since`? (at most 20 mails) |
| `read_mail` | `id` (the text up to 20,000 characters) |
| `see_mail` | `id` |
| `send_mail` | `to` `subject` `message` `cc`? `bcc`? `account`? |
| `reply_to_mail` | `id` `message` |
| `move_mail` | `id` `folder` |
| `delete_mail` | `id` `everywhere`? |

`read_mail` says `htmlOnly` when a mail has HTML and no plain text of its own.
`see_mail` draws such a mail on the phone, scripts off, and hands it over as at
most 5 JPEG pictures from top to bottom: open files (`ParcelFileDescriptor`)
under `files` in the result, already deleted from the phone's storage.
Pictures from the internet are left out unless their own switch is on, since
loading them can tell the sender that the mail was opened.

**The question** is MCP's own: the first `tools/call` changes nothing and is
answered with `input_required` and an elicitation, under a new random code.
The launcher sends the same call again with the user's answer under that code
in `inputResponses`. A code works once, for 5 minutes, for the same tool and
values, and only while the question would still be the same.

**When the switches change** and the launcher asked to hear of it, it gets
`notifications/tools/list_changed` through its own door, after its signing
certificate was checked.

**Older launchers** ask the user themselves. They use the tools `accounts`,
`folders`, `search`, `read`, `picture`, `send`, `move` and `delete`, marked
`use: launcher`, and send no `elicitation` capability but a mark for each yes,
`_meta["io.github.abnormisdictum/requestId"]`. The same mark again gives the
first outcome and changes nothing, while the app keeps running.

A tool that fails says why in a sentence, with a code in
`_meta["io.github.abnormisdictum/error"]`: `off` ("Access denied"),
`declined`, `no_answer`, `expired`, `changed`, `locked`, `signed_out`,
`bad_request`, `not_found`, `offline`, `failed`, and for a change also
`unsure`: the connection was lost and it may have happened.

## Spam

Every message in the list has a spam button, as have the selection bar and an
open message; a swipe can do it too (Settings). **Rules** has a heading *Spam*
with the filter's settings and your spam rules. The filter itself runs on the
server; see *Spam filter* in the MailDaemon repository.

## Development

The app is a single module: `data` (API client and models), `push`
(UnifiedPush receiver and notifications), `door`
(what Alfodr Launcher may use), `update` (new versions of the app), `ui`
(Compose screens) and `util`.
`./gradlew lintDebug testDebugUnitTest assembleDebug` builds and checks it;
`scripts/emulator-test.sh` runs the instrumented tests against a fake
MailDaemon server on an emulator (CI does this on every change).

The server side of the notifications (UnifiedPush topics, the gateway, what
is sent) is in the MailDaemon repository, under *Phone notifications*.

## License

GPL-3.0, see [LICENSE](LICENSE). Third-party components and their licenses are credited in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
