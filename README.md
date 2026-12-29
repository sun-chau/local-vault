# Local Vault

A **100% offline, single-user private Reddit-style Android app** built with Kotlin, Jetpack Compose (Material 3 Dark Mode), Room, AndroidX Media3, and Biometric/PIN security.

Save videos, animated GIFs, multi-photo galleries, web links, and Markdown notes inside private sandboxed communities—completely hidden from Android's Gallery/MediaStore and **strictly free of any network permissions**.

---

## Strict Offline & Privacy Guarantees

- **Zero Network Permissions:** Both `android.permission.INTERNET` and `android.permission.ACCESS_NETWORK_STATE` are explicitly stripped in [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) with `tools:node="remove"` (preventing transitive injection from libraries like Media3).
- **Zero Cloud / Analytics / Trackers:** No Retrofit, OkHttp, Coil 2.x, Firebase, Crashlytics, or login systems.
- **Hidden Sandboxed Storage:** All media lives under `context.filesDir/` with randomized UUID filenames and `.nomedia` files:
  - `vault_videos/` — saved videos (MP4 and imported video formats)
  - `vault_images/` — saved images and animated GIFs (native `ImageDecoder` / `BitmapFactory`)
  - `vault_thumbs/` — auto-extracted JPEG video thumbnails (≤ 720 px)
  - `vault_avatars/` — custom community profile pictures (DPs)
- **No Auto-Backup:** `android:allowBackup="false"` prevents Android from syncing app data to cloud backups.
- **Screen Capture Protection:** `WindowManager.LayoutParams.FLAG_SECURE` is unconditionally enforced on `MainActivity` and `ShareReceiverActivity` to block screenshots, screen recording, and Recents previews.
- **Encrypted Credentials & History:** Real PIN, optional Decoy PIN (salted PBKDF2WithHmacSHA256, 120,000 iterations), lock preferences, cooldown timestamp, and recent search history (last 8 queries) are stored inside `EncryptedSharedPreferences` backed by Android Keystore (`AES256_GCM` / `AES256_SIV`).

### Final Merged Release Permissions
The merged release manifest declares **only**:
- `android.permission.USE_BIOMETRIC`
- `android.permission.USE_FINGERPRINT`
- `com.localvault.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`

---

## Key Features

- **Reddit-Style Communities & Flairs:** Create/edit/delete communities with accent colors, descriptions, optional circular profile pictures (DPs), **Pin / Unpin to top**, Decoy Mode visibility toggles, **single-community `.zip` export**, and color-coded flairs.
- **4 Post Types:**
  - `VIDEO`: Dynamic aspect-ratio inline playback (clamped `0.75f–1.77f`), shared live `ExoPlayer` (`AppContainer`) with safe `TextureView` handoff for seamless **Feed ↔ Post Detail ↔ Fullscreen ↔ Back** continuity, persisted resume position & auto-watched at 90%, YouTube-style gestures (live horizontal drag scrub, double-tap ±10s, hold-for-2x), interactive `3.dp` progress bar (`28.dp` tap/drag hitbox with thumb dot), `48.dp` touch targets, `Loop` / `Auto-Next` / `Off` playback modes, orientation-aware fullscreen player, **offline Media3 Transformer video trimmer & resolution compressor (`Original` / `720p` / `480p`)**, **custom thumbnail frame capture**, and single-file export.
  - `IMAGE`: Single images, animated GIFs/WebPs, and **1-to-N multi-photo carousels** (`HorizontalPager` with `1 / N` counter, dots, pinch/double-tap zoom on detail, `"Save Current Image"`, and `"Save All as ZIP"`).
  - `LINK`: **1-to-N multi-link posts** (`PostLinkEntity`) with optional per-link captions, auto-prepends `https://`, extracts domain badges, stacked clickable domain cards, and opens links externally via `Intent.ACTION_VIEW` with safe-scheme checks.
  - `TEXT`: Lightweight native Compose Markdown renderer inside a distinct darker nested card (`#090B0E` with `1.dp` border inside feed cards) — tap inside to expand/collapse inline, tap outer card for detail, zero WebView overhead.
- **Universal Swipe Mode (`SwipePostsScreen`):** Vertical TikTok/Reels-style pager respecting active community/flair/search filters with quick-filter chips (`All`, `Videos`, `Photos`, `Links/Text`), auto-play/auto-release videos, horizontal carousel swiping, reader cards for links/text, and quick actions.
- **Rich Markdown & Timestamped Notes:**
  - Renders `# H1`, `## H2`, `### H3`, `**bold**`, `*italic*`, `~~strikethrough~~`, `` `code` ``, **pipe-delimited tables** (bordered Material 3 dark-mode tables with horizontal scroll), **`> ` blockquotes**, bullet lists (`- `), numbered lists (`1. `), checklists (`- [ ]` / `- [x]`), inline **`[Link Text](https://...)` links**, and auto-detected `http://` / `https://` links.
  - Compact horizontal **Markdown Toolbar** (`H`, `B`, `I`, `S`, `</>`, `>`, `🔗`, `⊞`, `•`, `1.`, `☑`) appears directly above the keyboard in Create/Edit Post and Post Detail.
  - Pin personal notes to exact video playback timestamps (`[01:23]`) to seek on tap, with **1-level nested replies**.
- **Drafts & Share Sheet (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`):**
  - Save unfinished posts as drafts (excluded from feeds/counts/duplicate checks) with a **Save Draft / Discard / Cancel** prompt on Back and a **Drafts** selector at the top of Create Post.
  - Lightweight translucent `ShareReceiverActivity` supports write-only Quick-Save for `text/plain`, `video/*`, and single/multiple `image/*` (with a toggle for `"1 multi-photo post"` vs `"separate posts"`), plus optional `"Delete original file after saving"`.
- **Bulk Multi-Select & Masonry Grid Browsing:** Long-press any card in Home, Community Detail, or Saved to enter selection mode with **Select All**, **Move to Community**, **Change Flair**, **Mark Watched / Unwatched**, **Bookmark / Remove Bookmark**, and **Delete Selected** (with full disk cleanup). Switch between classic list cards and a **staggered Pinterest-style 2-column masonry grid** preserving natural aspect ratios in Community Detail and Saved.
- **Security & Disguise:**
  - 4–6 digit PIN + Biometric unlock with configurable auto-lock timeout, **One-Tap Panic Lock**, optional **Instant Lock on Screen Off** (`ACTION_SCREEN_OFF`), and a persistent **30-second cooldown after 5 consecutive wrong PIN attempts**.
  - **Decoy / Guest PIN Mode:** Separate same-length PIN showing only communities flagged `isDecoyVisible = true` while hiding decoy/backup controls in Settings.
  - **App Icon & Name Disguise:** 4 `<activity-alias>` launcher entries (`Local Vault`, `Calculator`, `Quick Notes`, `Files`) switched via `PackageManager` with automatic vault lock.
- **Offline `.zip` Backup, Smart Merge & Trash Protection:** Packages the WAL-checkpointed Room SQLite database plus `vault_videos/`, `vault_images/`, `vault_thumbs/`, and `vault_avatars/` into a single Storage Access Framework `.zip` archive (full vault or single community). Supports **Merge with Existing** (smart duplicate skipping, note merging, watched/bookmarked preservation, Trash un-deletion) and **Replace All** (with red confirmation warning), plus a **Recently Deleted / Trash** safety net with Restore, Delete Permanently, and Empty Trash.

---

## Version History (v1.0 → v1.9.0)

### v1.9.0 (`versionCode = 14`) — Feature-Complete Pre-v2.0 Release (Milestones 1.9A & 1.9B)

**Milestone 1.9A — Saved Collections, `AUDIO` Posts & AES-256 Encrypted Backups**
- **Instagram-Style Saved Collections (`SavedCollectionEntity` & `CollectionPostCrossRef`):**
  - Added normalized `saved_collections` and `collection_post_cross_ref` tables (cascading FKs, Decoy-aware queries).
  - Updated `SavedScreen` with `Unwatched` | `All Saved` | `Collections` (2-column visual grid showing a `2×2` cover thumbnail collage and item count per collection, drill-in folder view, and delete controls).
  - Added `Add to Collection` menu action and `CollectionPickerDialog` across Home, Communities, Saved, and Post Detail with inline `+ New Collection` creation.
- **New `AUDIO` Post Type (`PostType.AUDIO`):**
  - Supports importing and Share-to-App (`ACTION_SEND` / `ACTION_SEND_MULTIPLE` for `audio/*`) for `.mp3`, `.m4a`, `.wav`, `.ogg`, and `.aac` files into `filesDir/vault_audio/` (with `.nomedia` and SHA-256 duplicate hash check).
  - Added `Audio` tab in `CreatePostScreen`, `Type: Audio` filter chip, sleek `InlineAudioPlayerCard` (play/pause, `HairlineVideoProgressBar` seek, duration, `1x–2x` speed, and timestamped notes in `PostDetailScreen`) powered by the shared `ExoPlayer`, single-file **Save to Device** export, trash/grid/classic rows, Storage Breakdown, orphan cleanup, and `.zip` backup support.
- **Optional Password-Protected Encrypted `.zip` Backups (`BackupCrypto`):**
  - Pure JDK `AES/GCM/NoPadding` (256-bit key via `PBKDF2WithHmacSHA256`, 120,000 iterations, random salt & IV) wrapping the inner `.zip` with an `encrypted.flag` marker and `payload.enc` entry—zero extra network libraries.
  - Added `"Encrypt backup with password"` toggle on Export `.zip` and automatic password unlock prompt on Import `.zip` (compatible with both Merge and Replace All).

**Milestone 1.9B — `#Hashtag` Related Posts, Creation Dates, Reader Controls & Vault Insights**
- **Global `#Hashtag` Index & Smart Related Posts:**
  - Clickable `#hashtags` in Markdown jump straight to Home and filter the feed to that tag via `LocalHashtagClickHandler`.
  - Added a compact **Related Posts** section at the bottom of `PostDetailScreen` showing the top 1–2 matching posts ranked by shared `#hashtag` overlap (with same community/flair fallback).
- **Community Creation Date:** Displays formatted creation dates (`"Created Dec 30, 2026"`) on `CommunitiesScreen` cards and inside `CommunityDetailScreen`'s collapsible banner header.
- **Reader Typography Controls (`Aa`):** Added a compact `Aa` popover in `PostDetailScreen`'s top bar to adjust Font Size (`Small`, `Normal`, `Large`) and Line Spacing (`Compact`, `Normal`, `Relaxed`), persisted in `SecurePreferences` and applied live to `TEXT` post bodies and personal notes.
- **Fast-Scroll Date Pill & Offline Vault Insights:** Added a floating month/year badge (`Dec 2026`) while fast-scrolling `Newest`/`Oldest` feeds in `HomeFeedScreen`, plus a **Vault Insights** summary card in `SettingsScreen` showing total posts by type, overall Watched completion % bar, and top 3 most active communities.
- **Room Migration `10 → 11`:** Added `saved_collections` and `collection_post_cross_ref` (schema exported at `11.json`, all existing user data preserved).
- **Security:** `FLAG_SECURE` remains unconditionally active on `MainActivity` and `ShareReceiverActivity`; zero network permissions.

### v1.8.0 (`versionCode = 13`) — Community Banners, Dark Theme Presets, Classic Density & Micro-Polish
- **Collapsible Community Banners (`CommunityEntity.bannerPath` & `CommunityDetailScreen`):**
  - Stored privately under `filesDir/vault_banners/<uuid>.<ext>` (with `.nomedia`), fully included in `.zip` Export, single-community export, Merge/Replace Restore, and orphan file cleanup.
  - Added banner picker & clear controls inside Create/Edit Community; defaults to a tasteful dark gradient derived from `accentColorHex`.
  - `CommunityDetailScreen` renders a `120.dp` banner header with a dark bottom scrim behind the circular DP, title, description, and stats, smoothly collapsing into the compact top bar on scroll.
- **Curated Dark Theme Presets (`AppThemePreset` & `SettingsScreen`):**
  - Added an **Appearance** selector persisted in `EncryptedSharedPreferences` with live instant switching across the entire app (including `ShareReceiverActivity`):
    1. **Midnight Slate** (Default): `#0E1014` background, `#161920` cards.
    2. **AMOLED Pure Black**: `#000000` background, `#111214` cards, `#1F2229` hairline borders.
    3. **Warm Charcoal**: `#141210` background, `#1E1B18` cards, `#2E2924` hairline borders.
- **Feed View Density Toggle (`Card` vs. `Classic`):** Added a compact density toggle icon in `HomeFeedScreen`'s filter strip (persisted in `SecurePreferences`). `Classic` mode renders compact horizontal rows (`CompactClassicPostRow`) with a `72.dp` rounded thumbnail/type-icon on the right for rapid scanning.
- **Tinted Community Pills & Spring Feedback:** Styled `CommunityPill` with a `14%` accent background tint and `40%` border, and added subtle spring scale bounce feedback on `Watched` and `Bookmark` toggles.
- **Room Migration `9 → 10`:** Added `communities.bannerPath` (schema exported at `10.json`, all existing user data preserved).
- **Security:** `FLAG_SECURE` remains unconditionally active on `MainActivity` and `ShareReceiverActivity`; zero network permissions.

### v1.7.0 (`versionCode = 12`) — Quality-of-Life Polish & Final `FLAG_SECURE` Lockdown
- **Reset Video Thumbnail to Default (`PostDetailScreen` & Overflow Menu):** Added **Reset Thumbnail** alongside **Set Frame as Thumbnail** for `VIDEO` posts. Re-runs `ThumbnailGenerator` on the stored `localVideoPath` using the default timestamp (`min(1_000_000L, durationUs / 4)`), overwrites `vault_thumbs/<uuid>.jpg`, bumps its mtime, evicts/refreshes `LocalThumbnailCache`, and updates the UI immediately via a reactive cache version flow.
- **Auto-Empty Trash Setting (`SettingsScreen`, `SecurePreferences` & `VaultRepository`):** Added an **Auto-Delete Trash** selector under **Recently Deleted** (`Never`, `After 7 days`, `After 30 days`) persisted in `EncryptedSharedPreferences`. Automatically purges expired Trash posts and deletes their media/thumbnail/gallery files from `filesDir` on app startup (and immediately when enabled).
- **Two-Tap "Move to Community" in Single-Post Menu (`PostCard` & `PostDetailScreen`):** Added a direct **Move to Community** overflow menu action across all post types opening the compact community picker dialog (`BulkMoveCommunityDialog`, highlighting the current community) and resetting `flairId` only when moving to a different community.
- **Sort Communities (`CommunitiesScreen`):** Added a compact **Sort** button in the top bar (**Recent Activity**, **Most Posts**, **Alphabetical A–Z**, persisted in `SecurePreferences`) powered by `lastActivityAt` (`COALESCE(MAX(p.createdAt), c.createdAt)`), while always keeping pinned communities anchored at the top.
- **Final Security Lockdown (`FLAG_SECURE` ON):** Re-enabled `WindowManager.LayoutParams.FLAG_SECURE` unconditionally on `MainActivity` and `ShareReceiverActivity`, updated the Settings security status indicator, and verified zero network permissions in the merged release manifest.
- Room database schema unchanged at **v9** (all existing user data preserved).

### v1.6.2.2 (`versionCode = 11`) — Home Tab Pop Fix & Consistent `TEXT` Post Collapse
- **Fixed Home Tab Stuck on Community Page (Opened via Post Pill):** When opening a community directly from a post's `r/Community` pill on **Home** (`[home, community/{id}]`), tapping **Home** called `navigate("home") { popUpTo(startDestination) { saveState = true }; restoreState = true }`, which saved `community/{id}` under the `home` key and immediately restored it back on top. Updated `LocalVaultApp.kt` so tapping **Home** calls `popBackStack("home", inclusive = false)` directly (with root fallback), always returning cleanly to the Home feed.
- **Fixed Collapsed `TEXT` Post Height Cap (`PostCard`):** Replaced per-block `maxLines = 8` (which expanded to 20+ lines whenever a post contained `---` dividers, quotes, or Markdown tables) with a `CollapsibleTextContainer` capped uniformly at `160.dp` (~8 lines) with a bottom fade gradient into `#090B0E` shown only when content actually overflows. Tapping anywhere inside the container smoothly expands/collapses the full formatted content.
- **Review Build Setting:** `FLAG_SECURE` remains disabled in `v1.6.2.2` per user request.
- Room database schema unchanged at **v9** (all existing user data preserved).

### v1.6.2.1 (`versionCode = 10`) — Video Continuity Lifecycle Fix, Upgraded Progress Bar & Aligned Markdown Tables
- **Root-Cause Fix: Seamless Video Playback Continuity:**
  - **Removed `NavBackStackEntry` `ON_STOP` killers:** In Jetpack Navigation Compose, `LocalLifecycleOwner.current` inside a screen composable is the `NavBackStackEntry`, which emits `ON_STOP` on every push/pop transition. Removed `ON_STOP` `stopAndRelease()` observers from `HomeFeedScreen`, `CommunityDetailScreen`, `SavedScreen`, `PostDetailScreen`, and `FullscreenPlayerScreen` — true app backgrounding remains handled by `ProcessLifecycleOwner` in `LocalVaultApp.kt`.
  - **Protected playback across fullscreen orientation rotation:** Guarded `LocalVaultApp`'s `onDispose` with `activity?.isChangingConfigurations != true` so rotating into/out of `FullscreenPlayerScreen` keeps the shared `ExoPlayer` alive.
  - **Guarded off-screen scroll cleanup & `TextureView` handoff:** Feed scroll-off-screen watchers now run only while the destination lifecycle is `STARTED`, removed forced `view.player = null` resets in `FullscreenPlayerScreen`, waited for `tv.isAvailable` before calling `setVideoTextureView`, and verified `controller.player === exitingPlayer` inside `onRelease`.
- **Upgraded Interactive Video Progress Bar (`HairlineVideoProgressBar`):**
  - Replaced `Spacer(weight(...))` thumb positioning with pixel-accurate, vertically-centered `offset` positioning and subtle outer halo ring inside a `32.dp` touch hitbox.
  - Added a **floating live preview timestamp bubble** (`05:12 / 10:00`) clamped cleanly above the thumb while dragging the bar.
  - Added **45ms live seek throttling** (preventing ExoPlayer stutter on high-bitrate local videos), **haptic feedback ticks** on tap-seek and drag start, and rounded track ends.
- **Markdown Table Alignment & Parser Fixes (`MarkdownText.kt`):**
  - **Pixel-aligned columns:** Replaced independent per-row `widthIn` sizing with `rememberTextMeasurer()` calculating a shared exact width per column (clamped `88–220.dp`) across the header and all body rows so vertical borders align straight from top to bottom.
  - **Column alignments:** Parsed and applied `:---`, `:---:`, and `---:` alignments (`Start`, `Center`, `End`).
  - **Hardened parser:** Normalized CRLF (`\r\n` / `\r`), supported single-dash separator rows (`| - | - |`), added escape-aware (`\|`) and backtick-aware (`` `x|y` ``) cell splitting, trimmed blank lines around rich blocks, and used inline-only formatting inside cells (with clickable links enabled).
- **Review Build Setting:** `FLAG_SECURE` remains disabled in `v1.6.2.1` per user request.
- Room database schema unchanged at **v9** (all existing user data preserved).

### v1.6.2 (`versionCode = 9`) — Seamless Video Handoff, Interactive Seek Bar, Darker Text Cards, Scroll Retention, Markdown Upgrades & Media Info Sheet
- **Root-Cause Fix: Seamless Video Playback Continuity (Feed ↔ PostDetail ↔ Back):**
  - Fixed `AndroidView.onRelease` lifecycle race in `InlineVideoPlayerBox` and `FullscreenPlayerScreen` by explicitly detaching only the exiting view's `TextureView` (`clearVideoTextureView`) and binding the entering view (`setVideoTextureView`) on the shared `AppContainer` `ExoPlayer`.
  - Eliminated the back-navigation scroll reset race that previously caused off-screen cleanup to kill playback when returning from `PostDetailScreen`.
- **Interactive Video Progress Bar (`HairlineVideoProgressBar`):** Kept the sleek `3.dp` hairline visual bar (`5.dp` while scrubbing) with an optional thumb dot, wrapped in a **`28.dp` tall touch hitbox** supporting direct **tap-to-seek** and **drag-to-seek** across inline, detail, fullscreen, and swipe players.
- **Distinct Darker Text Box for Tap-to-Expand (`PostCard`):** Removed `"Show more"` / `"Show less"` buttons on `TEXT` posts and placed the body inside a nested `#090B0E` surface container (`1.dp` border). Tapping inside expands/collapses inline; tapping the outer card opens `PostDetailScreen`.
- **Preserve Scroll Position & View Mode on Back Navigation:** Hoisted `LazyListState`, `LazyStaggeredGridState`, and `isGridView` into `HomeFeedViewModel`, `CommunityDetailViewModel`, and `SavedViewModel` so pressing Back returns to the exact scroll offset and grid/list state.
- **Clickable Community Pill (`PostDetailScreen`):** Tapping `r/Community` at the top of `PostDetailScreen` navigates directly to `CommunityDetailScreen`.
- **Markdown Table Sizing, Nested Formatting, Dividers & Inline Titles:**
  - Pipe-delimited Markdown tables render with balanced horizontal-scrolling columns (`widthIn(min = 88.dp, max = 220.dp)`) in **both** `PostCard` and `PostDetailScreen`.
  - Replaced regex inline parsing with a recursive character scanner supporting **nested inline formatting** (e.g., `` **`print()`** ``, `***bold italic***`, `**bold ~~strike~~**`) and standalone `---` / `***` / `___` lines as Material 3 `HorizontalDivider`s.
  - Added `MarkdownTitleText` for inline formatting (bold, italic, strikethrough, code — no `#` block headings) in post titles across `PostCard`, `PostDetailScreen`, and `SwipePostsScreen`.
- **Cursor Visibility Fix (`MarkdownOutlinedTextField`):** Measured inner viewport height and animated `innerScrollState` alongside `BringIntoViewRequester` so the active cursor line always remains visible above the keyboard and `MarkdownToolbar` inside constrained editor heights.
- **Offline Media Info Bottom Sheet (`MediaInfoBottomSheet`):** Added an Info (`ⓘ`) button in `PostDetailScreen` and `"Media Info"` in post overflow menus showing offline-extracted Resolution & Quality label (`1920 × 1080 (1080p)`, `1080 × 1920 (1080p Portrait)`), File Size, Duration, MIME Type, selectable SHA-256 fingerprint, and Date Added.
- **Review Build Setting:** `FLAG_SECURE` is temporarily disabled in `v1.6.2` (`MainActivity`, `ShareReceiverActivity`, and Settings status subtitle) per user request.
- Room database schema unchanged at **v9** (all existing user data preserved).

### v1.6.1 (`versionCode = 8`) — Fullscreen Fix, Markdown Tables, Multi-Link Posts & Masonry Grid
- **Fullscreen Black Video Frame Fix:** Added `res/layout/vault_player_view.xml` with `app:surface_type="texture_view"`, switched `InlineVideoPlayerBox` and `FullscreenPlayerScreen` to inflate it, and explicitly rebound `TextureView` on fullscreen entry so video frames render immediately alongside audio.
- **Markdown Tables, Quotes & Inline Links:** Upgraded `MarkdownText` to parse pipe-delimited Markdown tables as bordered, horizontally scrollable Material 3 dark-mode tables, render `> ` blockquotes with left accent bars, and handle clickable inline `[Link Text](https://...)` links across `TEXT` posts, `bodyText` notes, and `PostNote` comments.
- **Expanded Markdown Toolbar & Edit Box Fix:** Added **Quote (`> `)**, **Link (`🔗`)** (inserts `[Link Text](https://)` and selects `https://`), and **Table (`⊞`)** (inserts a 2x2 table template) buttons. Constrained Body Text (`140–280.dp`) and Notes (`100–220.dp`) in Create/Edit Post with internal scrolling so **Save Changes** stays reachable.
- **Multi-Link Posts (`PostLinkEntity`):** Added normalized `post_links` table (cascading FK) with `+ Add Another Link` editor and optional per-link captions, stacked clickable domain cards in `PostCard` and `PostDetailScreen`, duplicate URL detection, and full `.zip` Export/Merge/Restore support.
- **Staggered Masonry Grid View:** Switched `MediaThumbnailGrid` from a uniform grid to `LazyVerticalStaggeredGrid(StaggeredGridCells.Fixed(2))` preserving each photo/video's natural aspect ratio (portrait taller, landscape wider) with duration, `1/N`, and multi-select badges.
- **Room Migration `8 → 9`:** Added `post_links` table (indexed on `postId` and `url`) migrating existing `LINK` posts (schema exported at `9.json`).

### v1.6.0 (`versionCode = 7`) — Smart Merge Import, Community Export, Trash & Pinned Communities
- **Smart `.zip` Import (`Merge` vs. `Replace All`):** Choosing a backup `.zip` now offers **Merge with Existing (Recommended)** or **Replace All (Full Wipe & Restore)**:
  - Opens staged backup DB read-only (backward-compatible with older schemas via `PRAGMA table_info`).
  - Matches communities by case-insensitive name (creating new ones with avatars) and flairs per community.
  - Detects duplicate posts via `contentHash` (`VIDEO`/`IMAGE`), normalized URL (`LINK`), or exact `title + bodyText` (`TEXT`). On duplicate: skips duplicating post & media files, merges non-duplicate `PostNoteEntity` items (remapping `parentNoteId`), preserves `isWatched` / `isBookmarked` / `isPinned`, and un-deletes matches from Trash.
  - Displays a clear merge summary dialog (`"Imported X new posts • Merged Y notes • Skipped Z duplicates"`).
- **Single-Community `.zip` Export:** Added **Export Community (.zip)** to `CommunitiesScreen` and `CommunityDetailScreen` menus, exporting a standalone v8 SQLite DB containing only that community's flairs, active posts, `post_media`, notes, and referenced media files—100% compatible with Merge/Replace Import.
- **Recently Deleted / Trash Safety Net (`TrashScreen`):** Added `posts.deletedAt` soft-delete (excluded from feeds, counts, search, drafts, and Decoy mode; files protected from orphan cleanup). Single/bulk deletes move posts to Trash, accessible via **Settings → Recently Deleted** with **Restore**, **Delete Permanently** (removes media files from `filesDir`), and **Empty Trash**.
- **Pin Favorite Communities to Top:** Added `communities.isPinned` with **Pin / Unpin Community** in community overflow menus; pinned communities stay at the top of `CommunitiesScreen` and the `r/All ▾` filter list.
- **Room Migration `7 → 8`:** Added `communities.isPinned`, `posts.deletedAt`, and `index_posts_deletedAt` (schema exported at `8.json`).

### v1.5.0 (`versionCode = 6`) — Seamless Playback, Fluid Gestures & Storage Breakdown
- **Seamless Playback Continuity & Auto-Watched at 90%:** Added `posts.lastPlaybackPositionMs` (saved periodically, on pause/release, reset to `0` on completion) and automatically sets `isWatched = true` once playback crosses **90%** of `videoDurationMs`. Shared an app-scoped `FeedVideoController` in `AppContainer` so navigating **Home / Community Detail / Saved ↔ Post Detail ↔ Fullscreen ↔ Back** reuses the live `ExoPlayer` without interruption.
- **Fluid YouTube-Style Gestures (`VideoGestureOverlay`):** Added live horizontal finger drag scrubbing (throttled ~50ms with floating `05:12 / 10:00` timestamp badge), double-tap left/right for `-10s` / `+10s` with feedback pills, and press-and-hold temporary `2x Speed` (restoring previous speed on release) across inline, detail, fullscreen, and swipe players.
- **Minimalist Player Controls & Larger Touch Targets:** Replaced bulky seek bars with a sleek `2.5.dp` bottom-edge hairline progress bar (`5.dp` while scrubbing), auto-hide overlay buttons after **2.5s** of active playback, and enforced strict minimum **`48.dp × 48.dp`** touch targets with **`8.dp` spacing** on Mute, Speed, Loop, Fullscreen, Swipe rail buttons, and `PostCard`'s overflow menu.
- **Loop & Auto-Next Playback Toggle:** Added `PlaybackMode` (`OFF`, `LOOP`, `AUTO_NEXT`) in `SwipePostsScreen` (cycles modes in the top overlay bar; `AUTO_NEXT` advances `VerticalPager` on video finish) and a **Loop** toggle inside `PostDetailScreen` and `FullscreenPlayerScreen`.
- **Community Shuffle & Expandable Storage Breakdown:** Added a Random Post shuffle icon to `CommunityDetailScreen`'s top bar (prefers unwatched posts) and an expandable **Storage Breakdown** in `SettingsScreen` showing per-community byte totals and **Top 5 Largest Files**.
- **Room Migration `6 → 7`:** Added `posts.lastPlaybackPositionMs` (schema exported at `7.json`).

### v1.4.0 (`versionCode = 5`) — Visual Grid, Compression & Thumbnail Polish
- **Distinct Filter Chip Labels (`HomeFeedScreen` & `CommunityDetailScreen`):** Community selector now reads **`r/All ▾`** (with community icon) and post-type selector reads **`Type: All ▾`** (`Type: Videos ▾`, `Type: Photos ▾`, `Type: Links ▾`, `Type: Text ▾`) with matching icons and stronger accent container highlights when non-default filters are active.
- **Resolution Compression in Trim Screen (`VideoTrimScreen`):** Added `Original` / `720p` / `480p` output resolution chips powered by `media3-effect:1.6.1` (`Presentation.createForHeight(...)`) via `EditedMediaItem.setEffects(...)`, plus a live estimated output file size readout (`Est. ~XX MB`). Supports compressing without trimming.
- **Visual Media Grid Toggle (`CommunityDetailScreen` & `SavedScreen`):** Added a compact List / Grid toggle in the top bar switching between feed cards and a 2-column `MediaThumbnailGrid` showing video duration badges, play overlays, `1/N` multi-photo badges, pinned/watched status icons, mini link/text cards, and full long-press multi-select support.
- **Set Custom Thumbnail Frame (`PostDetailScreen`):** Added **Set Frame as Thumbnail** to the video overflow menu, capturing the current playback timestamp (`OPTION_CLOSEST` with `OPTION_CLOSEST_SYNC` fallback) via `MediaMetadataRetriever` into `vault_thumbs/<uuid>.jpg`, updating Room `posts.thumbnailPath`, removing the old thumbnail, and clearing `LocalThumbnailCache`.
- Room database schema unchanged at **v6** (all existing user data preserved).

### v1.3.0 (`versionCode = 4`) — Bulk Management, Video Trimming & Smart Filtering
- **Long-Press Bulk Multi-Select Mode** across `HomeFeedScreen`, `CommunityDetailScreen`, and `SavedScreen` with card checkboxes, `BackHandler` exit, and contextual top action bar (**Select All**, **Move to Community**, **Change Flair** / **Remove Flair**, **Mark Watched / Unwatched**, **Bookmark / Remove Bookmark**, and **Delete Selected** with cascading media file cleanup).
- **Offline Video Trimmer (`VideoTrimScreen`)** powered by AndroidX `media3-transformer:1.6.1`:
  - Live ExoPlayer preview looping between `RangeSlider` start/end timestamps.
  - Export progress indicator with cancel support and temp-file cleanup.
  - **Replace** current video (re-extracts duration, dimensions, JPEG thumbnail, and SHA-256 hash; deletes old files) or **Save New** post.
  - Accessible from the overflow menu on `VIDEO` posts and the cut action in `PostDetailScreen`.
- **Post-Type Quick Filter (`All`, `Videos`, `Photos`, `Links`, `Text`)** added to the single-row 40.dp filter strip on `HomeFeedScreen` and `CommunityDetailScreen`.
- **Instant Screen-Off Lock** toggle in Settings (`ACTION_SCREEN_OFF` broadcast receiver, registered non-exported on API 33+).
- **30-Second PIN Cooldown** after 5 consecutive wrong PIN attempts (persisted in `EncryptedSharedPreferences` so app restarts cannot bypass it), disabling the keypad with a live countdown banner and remaining-attempts indicator.
- Expanded Windows `ReadOnly` safeguard (`clearWindowsReadOnlyBuildDirs`) to also clear `app/build/kotlin` before Kotlin compilation.
- Room database schema unchanged at **v6** (all existing user data preserved).

### v1.2.0 (`versionCode = 3`) — Editor UX, Drafts & Community Avatars
- **Keyboard Overlap Fix (`CreatePostScreen` & `PostDetailScreen`):** Added `Modifier.navigationBarsPadding().imePadding()` and introduced `MarkdownOutlinedTextField` (Material 3 `OutlinedTextFieldDefaults.DecorationBox` backed by `BasicTextField`) with exact `TextLayoutResult` cursor tracking via `BringIntoViewRequester`.
- **Extended Markdown Renderer & Toolbar:** Added `# H1`, `## H2`, `### H3`, `~~strikethrough~~`, and `1. ` numbered lists alongside bold, italic, code, bullets, checklists, and clickable links, plus a compact horizontal `MarkdownToolbar` above the keyboard when Body Text or Notes is focused.
- **Save as Draft / Discard Prompt:** Added `isDraft` to `PostEntity` (excluded from feeds, counts, and duplicate detection), a **Drafts** selector bar at the top of `CreatePostScreen` to resume/delete saved drafts, and a **Save Draft / Discard / Cancel** dialog on Back.
- **Community Profile Pictures (DPs):** Added `avatarPath` to `CommunityEntity`, stored privately under `filesDir/vault_avatars/` (`.nomedia`), integrated into `.zip` Backup/Restore and orphan cleanup, with avatar pick/remove controls in Create/Edit Community and circular icons across `CommunityPill`, `CommunitiesScreen`, `CommunityDetailScreen`, `PostDetailScreen`, and `SwipePostsScreen`.
- **Feed Polish:** Tapping the already-selected **Home** or **Saved** bottom tab smoothly scrolls back to the top; `TEXT` posts exceeding **8 lines** collapse in the feed with a `"Show more"` / `"Show less"` toggle.
- **Room Migration `5 → 6`:** Added `communities.avatarPath`, `posts.isDraft`, and `index_posts_isDraft`.

### v1.1.0 (`versionCode = 2`) — Privacy, Disguise & Organization
- **App Icon & Name Disguise:** Added 4 `<activity-alias>` entries (`DefaultAlias` / `Local Vault`, `CalculatorAlias` / `Calculator`, `NotesAlias` / `Quick Notes`, `FilesAlias` / `Files`) toggled safely via `PackageManager.setComponentEnabledSetting(..., DONT_KILL_APP)` with immediate auto-lock on switch.
- **Decoy / Guest PIN Mode:** Added optional same-length Decoy PIN (PBKDF2-hashed) and `communities.isDecoyVisible`, scoping Home, Communities, Saved, Search, and Swipe Mode to guest-visible communities while hiding decoy and backup options in Settings.
- **One-Tap Panic Lock:** Lock icon button in `HomeFeedScreen` and `CommunityDetailScreen` top bars to immediately stop video playback and lock the vault.
- **Pin Posts to Top:** Added `posts.isPinned` with `"Pin to Top"` / `"Unpin"` overflow action and pinned badge on cards.
- **Duplicate Link & Media Detector:** Added SHA-256 `posts.contentHash` (computed in a single streaming pass during import) and normalized URL checks, warning before saving duplicates.
- **Smarter Random Unwatched Picker:** Shuffle button on `SavedScreen` picks an unwatched bookmarked post first, falling back to any unwatched post across the visible vault (with snackbar notification) before showing `"All caught up!"`.
- **Polish Fixes:** Filtered raw hash/UUID auto-generated filenames on shared/imported media (leaving titles blank and hiding blank title blocks, or `"Gallery (N)"` for multi-photo posts), and added smooth `Crossfade` transition over `VaultBackground` when unlocking into Full or Decoy Mode.
- **Room Migration `4 → 5`:** Added `communities.isDecoyVisible`, `posts.isPinned`, `posts.contentHash`, and `index_posts_contentHash`.

### v1.0.0 (`versionCode = 1`) — Initial Offline Vault
- **Core App Architecture:** 100% Kotlin, Jetpack Compose (Material 3 Dark Mode), MVVM, Coroutines/StateFlow, manual DI (`AppContainer`), Room (`local_vault.db`), Media3 ExoPlayer, Biometric + `EncryptedSharedPreferences`, strict zero-internet manifest, and `FLAG_SECURE`.
- **Initial Features:** Communities & color-coded flairs, `VIDEO` / `LINK` / `TEXT` posts, inline single-active video player, orientation-aware fullscreen player, auto-prepend `https://` URL parser, timestamped personal notes, translucent `ACTION_SEND` Quick-Save Share Sheet, optional `"Delete original file after saving"`, storage stats + orphan cleanup, and offline `.zip` Backup/Restore.
- **Major Pre-1.0 Milestones & Schema Upgrades:**
  - `1 → 2`: Added `IMAGE` / animated GIF support (`vault_images/`, `localImagePath`, `mimeType`), batch `ACTION_SEND_MULTIPLE` share, single-media `"Save to Device"` export, and vertical Swipe mode.
  - `2 → 3`: Normalized `post_media` table (`PostMediaEntity`) for multi-photo carousel posts (`HorizontalPager`, `1 / N` badge, pinch-to-zoom, `"Save Current Image"`, `"Save All as ZIP"`), batch share mode toggle, and universal `SwipePostsScreen`.
  - `3 → 4`: Dynamic clamped portrait/landscape video aspect ratios (`videoWidth`, `videoHeight`), native Compose Markdown + clickable URLs, 1-level nested note replies (`post_notes.parentNoteId`), and encrypted recent search history (max 8 queries).
  - UI overhaul: Compact 4-item bottom nav bar (`Home`, `Communities`, `+ Create` pill, `Saved`), collapsible `enterAlwaysScrollBehavior()` top bar, single slim 40.dp filter strip, and edge-to-edge feed cards with `1.dp` dividers.
  - R8 minification, resource shrinking, ProGuard rules, and local release signing configuration.

---

## Tech Stack

| Layer | Technology / Library | Version |
| --- | --- | --- |
| Language & UI | Kotlin / Jetpack Compose BOM (Material 3) | `2.2.10` / `2025.05.00` |
| Build | Android Gradle Plugin / KSP | `9.1.1` / `2.3.5` |
| SDK Targets | `minSdk = 26` (Android 8.0), `targetSdk = 36`, `compileSdk = 36.1` | — |
| Navigation | `androidx.navigation:navigation-compose` | `2.9.0` |
| Persistence | Room (`runtime`, `ktx`, `compiler`, `testing`) | `2.7.0` |
| Media & Editing | AndroidX Media3 (`exoplayer`, `ui`, `transformer`, `effect`) | `1.6.1` |
| Security | `androidx.biometric` / `androidx.security:security-crypto` | `1.1.0` / `1.1.0-alpha06` |
| Async & Tests | Kotlinx Coroutines / JUnit 4 | `1.10.2` / `4.13.2` |

---

## Room Schema Progression

Schemas are exported under [`app/schemas/com.localvault.app.data.local.db.LocalVaultDatabase/`](app/schemas/com.localvault.app.data.local.db.LocalVaultDatabase/):

| Schema | Migration | Key Changes |
| --- | --- | --- |
| `v1` | — | `communities`, `flairs`, `posts`, `post_notes` |
| `v2` | `1 → 2` | `posts.localImagePath`, `posts.mimeType` |
| `v3` | `2 → 3` | New `post_media` table (cascading FK) + single-image backfill |
| `v4` | `3 → 4` | `posts.videoWidth`, `posts.videoHeight`, `post_notes.parentNoteId` (table rebuild w/ FK) |
| `v5` | `4 → 5` | `communities.isDecoyVisible`, `posts.isPinned`, indexed `posts.contentHash` |
| `v6` | `5 → 6` | `communities.avatarPath`, indexed `posts.isDraft` |
| `v7` | `6 → 7` | `posts.lastPlaybackPositionMs` |
| `v8` | `7 → 8` | `communities.isPinned`, indexed `posts.deletedAt` |
| `v9` | `8 → 9` | New `post_links` table (cascading FK) + single-link backfill |
| `v10` | `9 → 10` | `communities.bannerPath` (`vault_banners/`) |
| `v11` | `10 → 11` | New `saved_collections` & `collection_post_cross_ref` tables; `PostType.AUDIO` (`vault_audio/`) |

---

## Project Structure

```text
app/src/main/java/com/localvault/app/
├── data/
│   ├── local/db/          # Entities, DAOs, TypeConverters, Models, LocalVaultDatabase & Migrations
│   ├── repository/        # VaultRepository (decoy-aware queries, bulk ops), BackupRepository (.zip)
│   ├── security/          # AppLockManager, AppDisguiseManager, PinCrypto, SecurePreferences, LockTimeoutOption
│   └── storage/           # MediaStorageManager, ThumbnailGenerator, OriginalFileDeleter, UrlMetadataParser, FormatUtils
├── di/                    # AppContainer (manual DI)
└── ui/
    ├── components/        # PostCard, MarkdownText, MarkdownToolbar, MediaInfoBottomSheet, BulkSelectionComponents, MediaThumbnailGrid, MediaCarousel, VideoPlayer, VideoGestureOverlay, PinPad
    ├── navigation/        # LocalVaultApp NavHost & compact 4-item bottom bar
    ├── screens/
    │   ├── communities/   # CommunitiesScreen, CommunityDetailScreen
    │   ├── create/        # CreatePostScreen (drafts, media pickers, Markdown editor)
    │   ├── detail/        # PostDetailScreen (timestamped notes & nested replies)
    │   ├── feed/          # HomeFeedScreen (search, history, filters, bulk actions)
    │   ├── lock/          # PinSetupScreen & LockScreen (cooldown & biometrics)
    │   ├── player/        # FullscreenPlayerScreen, SwipePostsScreen, VideoTrimScreen
    │   ├── saved/         # SavedScreen (Watch Later, smart random picker, bulk actions)
    │   └── settings/      # SettingsScreen (security, disguise, storage breakdown, .zip backup/merge), TrashScreen
    └── theme/             # Dark Material 3 color palette & typography
```

---

## Building From Source

### Prerequisites
- Android Studio (with JDK 17+ / JBR)
- Android SDK `36` (`minSdk 26`, `targetSdk 36`)

### Debug Build
```bash
./gradlew :app:assembleDebug
```

### Unit Tests
```bash
./gradlew :app:testDebugUnitTest
```
Includes unit tests for:
- `BackupCryptoTest` (2 tests — AES-256-GCM round-trip encryption/decryption & wrong password rejection)
- `FormatUtilsTest` (4 tests — duration, relative time, formatting, hash/UUID filename filtering)
- `MarkdownParserTest` (9 tests — headings, bold/italic/strikethrough/code, nested formatting, `---` dividers, inline titles, `#hashtags`, lists, checklists, tables with alignments/CRLF/escaped pipes/inline code, quotes, inline `[text](url)` & bare links, toolbar helpers)
- `PinCryptoTest` (3 tests — PBKDF2 hashing, verification, validation)
- `UrlMetadataParserTest` (4 tests — `https://` auto-prepend, domain extraction, safe schemes, shared text parsing)

### Signed Release Build
Release signing credentials are **not** committed to Git (ignored via `.gitignore`). To build your own signed release APK:

1. Generate a keystore locally (example):
   ```bash
   keytool -genkeypair -v -keystore keystore/local-vault-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias localvault
   ```
2. Create `keystore.properties` in the project root:
   ```properties
   storeFile=keystore/local-vault-release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=localvault
   keyPassword=YOUR_KEY_PASSWORD
   ```
3. Compile the minified release APK:
   ```bash
   ./gradlew :app:assembleRelease
   ```
   Output: `app/build/outputs/apk/release/app-release.apk`

> **Windows Note:** `app/build.gradle.kts` includes a `clearWindowsReadOnlyBuildDirs` task that clears the DOS `ReadOnly` attribute inside `app/build/` sub-directories before build/test/compile tasks to avoid `Unable to delete directory` errors when the project lives inside `Downloads/`.
