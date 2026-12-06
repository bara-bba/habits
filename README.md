# Habits

A minimal, Notion-style habit tracker for Android (Kotlin + Jetpack Compose), a sibling of [Maily](https://github.com/bara-bba/maily).

- **Habit types**: yes/no or counts (e.g. 8 glasses of water), every day or N days a week.
- **Reduce** habits for cutting down (e.g. cigarettes): log each one with +1; the weekly budget shrinks by a relative % every week (e.g. 1%: 140 → 138 → 137 …). Red when over the day's limit, trend chart vs budget, change vs your starting level.
- **Money** (optional, any habit): price for N units (e.g. €6 for 20). Reduce habits show spent this week/month and **saved** vs your starting level; other habits show the value of what you did. Currency in Settings.
- **Today** screen: one tap to check off, tap the counter for +1 (long-press for −1), last 7 days next to every habit.
- **Detail**: current and best streak, 30-day on-target rate, and a 20-week history grid. Tap any past day to fix it.
- **Widgets**:
  - *Today's habits*: all habits, tap one to check it off right from the home screen.
  - *Habit button*: one habit as a 1×1 tap button with its streak (pick the habit when you add it).
- **Reminders** at a time you choose, only when the habit still needs doing, with a **Done / +1** button in the notification.
- **Backup**: export and import a JSON file (Settings).

All data stays on the phone.

## Install
Obtainium → Add App → `https://github.com/bara-bba/habits`.

## Signing
Release builds use the same `SIGNING_KEYSTORE_B64`, `SIGNING_PASSWORD` and `SIGNING_ALIAS` repo secrets as Maily.
Without them the build is signed with a throwaway debug key, and Obtainium updates will fail.
