---
layout: default
---

# HoosFree

**Plan events with your groups.** HoosFree is an Android app for getting friends together:
make an invite-only group, see when everyone is free, schedule an event, and talk it over
in the group chat — all synced live through Firebase.

[Download the APK](https://github.com/sgw5ne/CS4720-sgw5ne/releases/latest) ·
[Source code](https://github.com/sgw5ne/CS4720-sgw5ne/tree/main/finalproject) ·
[Pitch slides](https://docs.google.com/presentation/d/1HqYSHYxWmk_ozmss40YrW4aPFKIu_SQ6R6v9XTRsU74/edit?usp=sharing)

![HoosFree welcome screen](images/welcome.png){: width="300" }

## The idea

Planning anything with a group means a long group chat: who's free when, where are we
going, who's actually coming. HoosFree puts the group, its calendar, everyone's
availability, and the chat in one place.

- **Groups:** invite-only, with owners and admins. Admins can require approval for invites.
- **Events:** group or personal events with a date, time, and location. Join, leave, or
  request to join, and add photos.
- **Availability:** everyone marks when they're busy, and the group page suggests times that
  work for everyone.
- **Messages:** group chats and direct messages with text, photos, and voice notes.
- **Friends:** find people by username, send friend requests, and invite friends to groups.

## Team

| Member      | Role                                                         |
| ----------- | ------------------------------------------------------------ |
| William Lee | Solo project: design, Android app, Firebase backend, testing |

## Milestones

### Pitch — October 27

Pitched HoosFree as a group-planning app: groups, shared events, and chat in one place.

### Show & Tell 1 — week of November 9

Presented wireframes for every screen (Log In Menu, Log In, Sign Up, Home, Event Details,
Profile, Messages, Groups, Search), a sketch of the Firestore collections (users, groups,
events, with messages and responses inside them), and a security-rule plan for each
collection. [View the Show & Tell 1 wireframes and plans (PDF)](show-and-tell-1.pdf).

### Show & Tell 2 — November 19

During Show & Tell 2, I demoed the working login page and the multiple pages that had been set up. This included the home page, profile page, messaging page, and groups page, although some issues did arise with fetching data from Firebase during the demo.

### Demo Day — December 3

The finished app. Since Show & Tell 1 the design grew in a few ways:

- Groups became invite-only, with friend requests and admin-approved invites, instead of
  public groups anyone can join.
- Added availability and suggested times, a calendar view, and event categories.
- Chat gained photos (taken with the in-app camera) and voice notes.
- Added Google sign-in, settings (theme, first day of the week, which events Home shows),
  and offline support: changes save on the phone and sync when the connection is back.

## Features beyond the basics

| Feature                          | XP  |
| -------------------------------- | --- |
| Camera used directly in the app  | 25  |
| In-app messaging between users   | 25  |
| Microphone / voice notes         | 25  |
| 3+ settings saved with DataStore | 15  |
| Google sign-in                   | 10  |

## Built with

Kotlin, Jetpack Compose (Material 3), Firebase Authentication, Cloud Firestore (with
security rules), DataStore, and CameraX.

## Screenshots

|                                                                              |                                                     |                                                                            |
| :--------------------------------------------------------------------------: | :-------------------------------------------------: | :------------------------------------------------------------------------: |
|              ![Your groups](images/groups.png){: width="240" }               | ![A group's page](images/group.png){: width="240" } |     ![When's everyone free?](images/availability.png){: width="240" }      |
|                                  **Groups**                                  |                   **Group page**                    |                         **When's everyone free?**                          |
| ![Adding an event with suggested times](images/addevent.png){: width="240" } |  ![Messages](images/messages.png){: width="240" }   | ![Group chat with a voice note and photo](images/chat.png){: width="240" } |
|                       **Add event (suggested times)**                        |                    **Messages**                     |                    **Chat: text, voice notes, photos**                     |
|                ![Profile](images/profile.png){: width="240" }                |                                                     |                                                                            |
|                                 **Profile**                                  |                                                     |                                                                            |
