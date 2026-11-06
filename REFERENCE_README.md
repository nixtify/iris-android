# Kiyori source (reference copy, not part of Iris)

This branch holds an unmodified copy of https://github.com/animine-ai/anihyou (the Android app "Kiyori", GPL-3.0) at commit
c956190ffea91cc945924c0a72d8ebc87c148b48, copied so a session with access to the Kiyori repository can work on it from here.
It shares no history with the Iris branches and must never be merged into them. The original LICENSE (GPL-3.0) is included.

Why: Iris reads anime data from Kiyori's content provider today (read only). Writing back (progress, status) is only possible if Kiyori offers a
write API; whoever adds one should do it in the Kiyori repository itself and then adapt `TrackerService` in Iris.
