# Nodieu (Android app)

The Nodieu logo is a tilted neon-blue notebook with a black-and-violet screen and a violet play sign.

A black home screen with premium violet folder cards, and a dark poster-style library for your videos. Published videos get an emerald border; drafts get an amber "Draft" badge.

## Features
## New in 2.0
- **Transcriber** (swipe left on home, or tap the Transcriber card): get the script of any video.
  - **YouTube links**: read from the video's captions (free). Pick the caption language, let YouTube translate it to Tagalog or English.
  - **Facebook, TikTok, Instagram and other links**: Nodieu gets the video, takes out the audio and turns the speech into text with **ElevenLabs Speech to Text** (add your ElevenLabs API key once; it stays on the phone and isn't backed up). If a site keeps its video private, save the video to your phone and tap **Pick a video from my phone**, or share the video file to Nodieu.
  - Show timestamps, Copy, Share, save as `.txt` / `.srt`, or **Save to Studio** as a video's script or dub lines. Recent transcripts are kept (speech-to-text ones are stored, so opening them again costs nothing).
- **Production board**: every video moves through *Script → Translate → Record dub → Edit → Thumbnail → Ready → Posted*. Open it from the board button in a folder, the home **Production** card, or ⋮ → Production board. Tap → to move a video on; long-press to pick any stage. Videos from before 2.0 start as *Ready*; new ones start at *Script*.
- **Studio** (Studio button in a video's quick panel or details): stage, original script and your dub/translation (word count and reading time), publishing kit (episode, YouTube title/description/tags with character counters, Facebook caption, Copy buttons, *Fill from folder template*), thumbnail frame picker (use as poster or save as an image) and growth numbers.
- **Calendar** (calendar button on home): month view with planned and posted dots; tap a day to see it, plan a video on it, long-press to move it. **Auto-schedule** a folder on the weekdays you post. A week strip on the home screen shows this week.
- **Captions & templates** per folder: YouTube title, description, tags and Facebook caption with `{title}`, `{n}` (episode) and `{folder}`.
- **Growth**: views, likes and comments per platform; Statistics shows totals, views per platform and folder, top videos, and a **monthly goal** ring. The daily reminder nudges you 1 and 7 days after posting.
- **Widget**: long-press your phone's home screen → Widgets → Nodieu for the Up next video, videos due today and your streak.
- **Archive** folders (long-press a folder), **Trash** with 30 days to restore (⋮ → Trash), **search everywhere** (search button on home), a **welcome tour**, publish sounds and haptics (⋮ → Sounds) and confetti when a folder hits 100%.

- **Premium home screen**: the header blends into your home color; a greeting with today's date; an overview card with a progress ring (published of total), posts this week, your streak and videos due today (tap it for Statistics); a big **Up next** card that opens your next video in one tap; and glass folder cards with a soft glow in each folder's color, a progress ring and the folder's next video.
- **Folders**: the home screen shows your folders as wide cards with their names. **Tagalog Dub** folders are premium blue, **English Dub** folders are premium red, and **Geography** folders are green with a globe logo (a *Geography* folder is created for you once). Tap one to see its videos; ← goes back. Create with **+ New folder** or the folder button; long-press (or ⋮) a folder to rename, change type, or delete it (its videos move to *Unsorted*, nothing is deleted). Move a video with **Folder** in its detail sheet or *Move to folder* in its quick menu.
- **Rainbow sphere**: a softly turning, glowing rainbow sphere floats in the bottom-left of the home screen. Tap it and three numbered spheres fly out:
  1. **Facebook links** – its own screen with your Facebook pages, groups and profiles. Tap one (or **Open**) to open it in Facebook; tap the circle to tick it off; long-press to edit or remove; **+ Add link** to add more.
  2. **Code box set up** – its own screen with numbered boxes. Paste a text into each one and tap **Copy** to copy it back anytime. Saved automatically; **+ Add box** for more, long-press a number to remove a box.
  3. **Customization color** – no screen of its own: a color row floats on the main screen. Pick Default (black), Red, Orange, Green, Blue, Violet or Pink to tint the home screen.
- **Poster grid**: 3 columns on phones (4–6 on tablets). The header button switches between poster grid, large grid and list.
- **Bottom navigation**: All / Not Yet / Published, each with a live count.
- **+ button**: add any video from your phone. There is **no size limit** (500 MB, 2 GB…), because the app links to the video instead of copying it.
- **Tap a poster** to open the detail sheet: play the video, see status, platform, planned date, notes, added/posted dates and file size, mark published / not published, edit, share, move earlier/later, open in your video player, or delete.
- **Swipe up on a poster** to open the violet **Platforms** panel: one box per platform. A red ✗ means not uploaded there yet; tap it after you upload and it becomes a green ✓ (with the date). When every platform is ✓, the video is marked published. Add platforms with the chips at the bottom; long-press a row to remove one.
- **Post directly**: every video starts with Facebook and YouTube in its swipe-up panel. Tap **Post** on a row and Nodieu opens that app with the video already attached; when you come back it asks if you posted it and ticks the box.
- **Up next**: following your arranged order, the first unpublished video in each folder gets a violet **Up next** badge. The panel shows *Video 3 of 7* and a **Next video ›** button that jumps to the next one, so you never hunt through your files.
- **Long-press a poster** (or tap its ⋮) to open the clean blue **quick panel**: it shows if the video is *Up next* and *Video n of m*, two big **Facebook** and **YouTube** cards (tap to post straight to that app; the small ✗/✓ box marks it posted), a **Next video ›** button, and Publish / Details / Edit / Folder / Share / Remove.
- **More menu (⋮ on the home screen)**:
  - **Statistics** – posts this week, your posting streak (and best streak), posts per platform and progress per folder.
  - **Daily reminder** – a phone notification at the time you choose (9:00 AM by default) listing videos planned for today and overdue ones. Turn it off or change the time here, or tap *Show today's plan now*.
  - **App lock** – a 4–8 digit PIN (plus fingerprint on Android 9+). Lock the whole app, or only Facebook links & Code box. The PIN is never put in backups.
  - **Back up to a file / Restore from a backup** – saves videos, folders, captions, Facebook links, code boxes, colors and settings to one `.json` file (e.g. in Downloads) and loads it back. Your video files are never touched.
- **Captions & hashtags per folder**: long-press a folder (or ⋮) → *Caption & hashtags*. When you tap **Post** on a video in that folder, the caption is copied so you just paste it. `{title}` is replaced with the video's title.
- **Add many videos at once**: in the file picker, long-press to select several videos; they're all added to the folder in the order picked.
- **Folder cards** show the *Up next* video (or *All published*) under the progress bar, and take on your home screen color.
- **Sphere shortcut**: long-press the rainbow sphere to jump straight to the Code box.
- **Home screen shortcuts**: long-press the Nodieu app icon for *Up next*, *Code box* and *Facebook links*.
- **Search** titles, and **sort** by my order, date added, date posted, planned date, name or file size.
- **Undo** after adding, removing, or changing published status.
- **Platform** (TikTok, YouTube, Facebook, Instagram, X, Snapchat, or your own) and **planned posting date** with Today / Tomorrow / Overdue reminders.
- Removing a video never deletes the file from your phone.

## Build it with AIDE
1. Download this folder to your phone (GitHub → Code → Download ZIP), then unzip it.
2. In AIDE, open `VideoNotebook/app` and tap **Open Android App Project**.
3. Tap **Run** (▶). AIDE builds the app and installs it.

Requirements: Android 5.0 or newer. No extra libraries are used.
