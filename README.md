# TradeHours

A dead-simple hours tracker for people who work with their hands. Put your hours and jobsite in for each day, tap **COPY**, and paste the week into a text to your boss, foreman, or whoever needs it. No accounts, no internet, no payroll clutter.

---

### How it works

1. Open the app. You're looking at this week, Sunday through Saturday.
2. Type the **hours** and the **jobsite** on each day. It saves as you type.
3. Tap **COPY**, open your texts, and paste.

That's it. What gets pasted looks like this:

```
Sun  
Mon  8  Main St Hospital
Tue  9.5  Main St Hospital +Travel +Park $10
Wed  8  Airport Job
Thu  8  Airport Job
Fri  6  Shop
Sat
```

### Features

* **One-screen week:** every day in front of you, with today highlighted and a running **total hours** at the top.
* **Autosave:** nothing to press, nothing to lose.
* **Travel and parking:** tap a day's label to mark travel paid or add a parking amount. They show up in the copied text as `+Travel` and `+Park $10`.
* **Jobsite suggestions:** tap an empty site box and your recent sites pop up, with the day before's site first. Most days that's: type the hours, tap the site. Enter on the keyboard jumps to the next day.
* **Browse any week:** use the arrows at the top to go back and fix a past week, or jump back to this week.
* **History:** week, month, and year totals; every past week shows its hours, days worked and jobsites, with a copy button. Tap a week to open it.
* **Reminders (optional):** a daily nudge to log your hours (skipped if you already did) and a weekly "send your hours" reminder that shows your total so far. Set the times in Settings. Off until you turn them on.
* **Easy to read:** big, high-contrast text and buttons, no squinting. Pick Standard, Large or Biggest text in Settings, and Light, Dark or Auto mode.
* **Your pay week:** choose whether the week starts on Sunday, Monday or Saturday in Settings. Sunday is the default.
* **Copy, then send:** after COPY, tap **SEND** on the little bar at the bottom to drop the week straight into Messages, WhatsApp or email.
* **Clear week:** wipes the week you're looking at (it asks first, and you can **UNDO** right after).
* **Typo catcher:** more than 24 hours in a day turns red, so 85 instead of 8.5 doesn't slip into your week.
* **Export all hours:** Settings saves every day you've logged as a CSV for Excel or Google Sheets. Good for taxes, checking a paycheque, or a backup off your phone.
* **Import:** bring an exported file back in on a new phone. Days you've already filled in are never changed.
* **100% offline:** everything is stored on your phone. No internet permission at all.

---

### Tech stack

* Kotlin, Jetpack Compose (Material 3)
* MVVM with Kotlin Coroutines and StateFlow
* Room database for local storage
* `minSdk` 26 (Android 8.0)

### Building

Open the project in Android Studio and press Run, or from a terminal:

```
./gradlew assembleDebug
```
