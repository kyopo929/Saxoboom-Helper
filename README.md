# Saxoboom Helper

A sleepy cartoon saxophone for Android. It naps on the screen and wakes up when a [Tally](https://github.com/kyopo929/tally) task or event is due. It uses no AI to run.

**Install:** https://github.com/kyopo929/saxoboom-helper/releases/download/android/saxoboom.apk

- **Tap:** today's list, with a box to add a task ("call Bruno tomorrow 3pm").
- **Double-tap:** a solo. **Touch and hold:** send it away for a while. **Drag:** move it.
- **Wakes up** for tasks with a time or reminder, and 15 minutes before timed events. Items marked **Wake Saxoboom** in Tally get the full jump.
- Stays asleep in quiet hours, and hides while an app is full screen.

## How it's built
Plain Java, no libraries. `app/src/main/java/com/kyopo929/saxoboom/`:
- `Art.java`: the drawing. Costumes go here.
- `SaxView.java`: breathing, waving, dancing. `Buddy.java`: moving, reminders, taps, checking Tally. `Bubble.java`: the speech bubble.
- `Store.java`: what's kept on the phone. `Api.java`: Tally and the update check. `Solo.java`: the sound.

It talks to Tally's `/mcp` address (`saxoboom/feed`, `saxoboom/later`, `saxoboom/add` in Tally's `api/_mcp.js`) with a key of its own that reaches tasks and calendar only.

Every push to `main` builds it, tries it on an emulator (`tools/try.sh`, pictures under the run's **screenshots**), and publishes it. The app looks for a newer version twice a day and when it's opened.
