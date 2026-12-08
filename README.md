Name: William Lee
Computing ID: sgw5ne

# Homework 1
Homework 1 should be located in the folder labeled "BucketList" instead of "bucketlistsgw5ne" due to some file creation errors that occurred making it easier to just start over, but for now the 
old folder is still there just for the sake of commit history.

Homework 1 AI Usage: AI was primarily used to help with implementation of Date Picker, but also to help implementing Activities and certain screen formatting. All AI generated code was again hand reviewed as it was written
into the codebase, with testing by running code and ensuring all necessary functions were being fulfilled.

# Homework 2
Homework 2 should be located in the folder labeled "collegefootballscores".

Homework 2 AI Usage: AI was primarily used to help with the implementation of the database and to help with some syntax issues that came up while I was building this app. All AI generated code was again hand reviewed as it was written in, with testing done by running code and ensuring all necessary functions were being fulfilled.

# Homework 3

## Sampling Rate
I went with SENSOR_DELAY_GAME (about 50 readings a second) for the accelerometer because it's the slowest
setting that still catches each step clearly. A step happens roughly every half second, so at 50 Hz there
are enough readings per step to smooth out the noise without flattening the peak. SENSOR_DELAY_UI felt too
slow to reliably catch peaks, and FASTEST would just burn battery for such minimal gain. The hardware step counter
runs on a low-power chip, so it gets the slowest setting, and both listeners only run while the app is open.
For the threshold, a phone sitting still reads about 9.8 m/s^2 from gravity, so I started a bit above that at
11.0 and required steps to be at least 0.3 seconds apart. My unit tests showed it counts nothing when the
phone is still and counts normal walking correctly, though really gentle steps can get missed.


## Ethics Reflection
Daily step counts seem harmless, but after a few weeks they could hint at things like illness, depression,
a new schedule, or when someone usually isn't home. To keep things minimal, the app only saves one number per
day, throws away the raw sensor data right after using it, and never sends anything off the phone since it
doesn't have internet access. If someone says no to the permission, I don't sneak around it by counting steps
from the accelerometer anyway. Right now the history sticks around until the app is deleted, so I'd want to add
auto-deletion after a few months and a button to clear everything. For consent, the app only asks when you
actually go to use step counting, explains why in one sentence, and still works fine if you say no.

Homework 3 AI Usage: AI was primarily used with implementing the database and helping with debugging code as well as figuring out the workflow necessary for the app. All AI generated code was hand reviewed as it was written in, with written test cases made for this homework to ensure functionality.

# Final Project - HoosFree

HoosFree is an Android app for planning things with friends. You make invite-only groups, schedule group events for all members in a group, or personal events for yourself, see when everyone is free, and chat — all synced live through Firebase.

## Features

- **Accounts:** sign up and log in with email/password or Google; unique usernames; password reset; edit profile and profile photo; delete account.
- **Home:** upcoming events from your groups and personal schedule, plus pending approvals.
- **Groups:** create invite-only groups, invite friends, approve invites (optional admin approval), promote/remove admins, transfer ownership, rename, leave, delete.
- **Events:** create group or personal events with date/time pickers, join/leave, request to join, add photos to an event, categories, calendar view.
- **Availability:** add busy blocks, see a group's combined availability and suggested times.
- **Friends & search:** search users by username, send/accept friend requests, view profiles.
- **Messages:** group chats and direct messages with text, photos, and voice notes; unread indicators.
- **Alerts:** group invites, invites to approve, and incoming friend requests.
- **Settings:** theme, first day of the week, and which events Home shows.
- **Offline-friendly:** changes save on the device right away and sync when the connection returns; live screens reconnect on their own after a network drop.
- **Camera:** used directly in-app in event and chat photos
- **In app messaging:** group chats and DMs
- **Microphone:** audio recording (voice notes in chat)
- **DataStore Settings:** theme, week start, home events
- **Google sign-in:** present

## Firestore data

| Collection | Contents |
|---|---|
| `users/{uid}` | Profile (username, etc.); subcollections `blocks` (availability), `categories`, `chatReads` |
| `usernames/{name}` | Username claims, so names stay unique |
| `profilePhotos/{uid}` | Profile pictures |
| `groups/{groupId}` | Name, owner, admins, members, settings; subcollections `messages`, `messagePhotos`, `messageAudio`, `availability`, `sharedEvents` |
| `groupInvites/{inviteId}` | Pending invites and their approval status |
| `events/{eventId}` | Event details and member list; subcollections `media`, `mediaPhotos` |
| `friendRequests`, `friendships`, `friendLists` | Friend system |
| `directChats/{chatId}` | DMs; subcollections `messages`, `messagePhotos`, `messageAudio` |

Security rules (`finalproject/firestore.rules`) only let group members read a group and its chat, only admins manage a group, only the owner delete it, and only you edit your own profile, availability, and messages.

## AI usage

AI (Claude Code) was used throughout the final project: laying out the screens from my wireframes, setting up Firebase Auth and Firestore, writing the Firestore security rules and testing them in the Firebase emulator, and debugging (for example, permission errors from unpublished rules and requests hanging after the app was open for a long time). I directed the features and design, reviewed the generated code, and tested everything on the emulator as I went to ensure that features were being implemented correctly and good coding practices were being followed.
