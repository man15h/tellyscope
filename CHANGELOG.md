# Changelog

What changed in each Tellyscope release, newest first. Each entry is written
for the people using the app. Headings are `## <version> — <date>`, where
`<version>` is the release's `versionName`. One line per change:
**New:**, **Improved:** or **Fixed:**, in that order within a section, then a
plain line of at most about twelve words, ending with a link to its PR.

Pull requests don't edit this file. Each one puts its line in its
description instead, as `Changelog: **Fixed:** …`. The `[release]` pull
request for an alpha copies the lines of the pull requests merged since the
last release under `## Unreleased`, and changes nothing else. A release
renames that heading to its version and date. A pull request into `main`
fails CI until this file has a section for its version.

## 0.18.0 — 2026-12-15

- **New:** The Remote shows what's playing on the TV as a strip that opens a full player in the cover's colour, with a search box and the app buttons a swipe away; it plays, pauses and skips Spotify, YouTube, YouTube Music and VLC, even behind another app. [#497](../../pull/497), [#505](../../pull/505), [#510](../../pull/510)
- **New:** Cast your phone's screen and sound to the TV; the phone stays quiet while the TV plays. [#500](../../pull/500), [#509](../../pull/509)
- **New:** In Files, an app file (.apk, .apkm, .apks, .xapk) offers Install on TV. [#499](../../pull/499)
- **New:** Czech support, translated by @MufCZ. [#493](../../pull/493)
- **New:** Bangla support, machine-made; corrections welcome. [#507](../../pull/507)
- **New:** Arabic support, translated by @Kin7000k. [#513](../../pull/513), [#516](../../pull/516)
- **Improved:** Tellyscope is on Google Play for everyone, and the README links straight to it. [#476](../../pull/476)
- **Improved:** Buttons on alert cards match the card's colour in light and dark themes. [#515](../../pull/515)
- **Improved:** Buttons sit in the bottom bar on more screens, the Download directly dialog can be cancelled, and the controller's Stick / D-pad switch and the guide's next steps are easier to read. [#518](../../pull/518)
- **Fixed:** The search finds a TV on the phone's own hotspot, and connecting to it no longer waits for Wi-Fi. [#485](../../pull/485)
- **Fixed:** A volume tap on the Remote now moves the TV's volume one step; holding the key still moves it quickly. [#492](../../pull/492)
- **Fixed:** Make Home no longer gives up on TVs that take a moment to switch. [#481](../../pull/481)
- **Fixed:** Add your TV no longer shows an empty band at the top on first setup. [#498](../../pull/498)
- **Fixed:** Debloat finds the right lists for TVs and projectors that report a full company name or a vague model, using the device name from the TV's About page too, and offers every list that fits when several do. [#504](../../pull/504), [#506](../../pull/506)

## 0.17.0 — 2026-11-25

- **New:** In Files, tapping a video, song or picture offers Open on TV, which uses the TV's player, gallery or browser and installs VLC only when none can, and every file offers Delete on TV, after asking first. [#449](../../pull/449), [#462](../../pull/462), [#467](../../pull/467)
- **New:** A mode button beside ⋮ switches the Remote between D-pad, Touchpad, a pointer on the TV and a classic game controller. [#443](../../pull/443), [#462](../../pull/462), [#463](../../pull/463)
- **New:** Shell output can be selected and copied, apps that take something with them show what breaks wherever they can be disabled, and Debloat can stop suggesting the apps you leave unticked. [#437](../../pull/437)
- **New:** Turkish support, translated by @Dikistutmaz-Sabri. [#436](../../pull/436)
- **New:** Brazilian Portuguese support, translated by @mafhper. [#441](../../pull/441)
- **Improved:** Every screen now uses the same Material 3 style for headers, cards, buttons, confirmations, bottom bars, status pictures, search and margins. [#460](../../pull/460), [#461](../../pull/461)
- **Improved:** Debloat and Reset TV stay open until they finish, and Stop ends one after the current app. [#439](../../pull/439)
- **Improved:** The TV gets fewer background requests: network details are read only while Advanced is open. [#431](../../pull/431)
- **Improved:** Reopening the app shows your TV's apps and debloat list straight away, then updates them, and Debloat has a Refresh button. [#473](../../pull/473)
- **Improved:** The project page on GitHub explains every feature, with screenshots. [#464](../../pull/464)
- **Fixed:** Switching back to the app no longer shows the TV offline and the lists' Try again for a few seconds; the last state stays up while the app checks the TV. [#468](../../pull/468), [#470](../../pull/470)
- **Fixed:** What's new and the update dialog show every PR link on a line instead of raw text for all but the last. [#466](../../pull/466)
- **Fixed:** Restore everything puts Home back after Reset TV. [#453](../../pull/453)
- **Fixed:** Shell's first command after returning to the app no longer fails. [#453](../../pull/453)
- **Fixed:** On the Play build, pairing with a code no longer fails on Android 16; it now needs Android 12 or newer on the phone. [#452](../../pull/452)
- **Fixed:** When a home screen switch can't be undone all the way, Tellyscope now says so instead of reporting the old home screen is back. [#448](../../pull/448)
- **Fixed:** Installs on TVs that won't take an APK streamed to them (some Android 9 sets) now copy the APK over and install from there. [#444](../../pull/444)
- **Fixed:** The TV menu scrolls all the way to Forget this TV, and Advanced shows the TV's address in full. [#442](../../pull/442)
- **Fixed:** Shell no longer closes the app on an unexpected error from the TV, and no longer freezes on fast output like logcat. [#433](../../pull/433)
- **Fixed:** Debloat lists show loading and failed states with Try again, Restore everything and Reset name what didn't go back, History says why a row has no Undo, the own-lists dialog checks the address before closing, Report a problem asks before discarding, one name per action (Disable/Enable, Restore, Memory, Restart TV), and long text wraps at large font sizes. [#432](../../pull/432), [#435](../../pull/435)
- **Fixed:** Tapping the TV you're on, or the TV reconnecting, no longer cancels a Debloat or Reset that's running. [#393](../../pull/393)
- **Fixed:** Add your TV lets you reopen finished steps and no longer skips ahead by itself. [#430](../../pull/430)
- **Fixed:** TVs stay connected while the app is in the background. [#428](../../pull/428)
- **Fixed:** A tampered list index can no longer pass the signature check or block later list updates. [#427](../../pull/427)

## 0.16.0 — 2026-11-06

- **New:** The Remote has an Apps key that shows the streaming apps installed on the TV. [#373](../../pull/373), [#384](../../pull/384)
- **New:** More home screens to choose from, on Fire TV too. [#367](../../pull/367), [#381](../../pull/381)
- **New:** Apps has a row that opens the TV's app store: Play Store, or Appstore on Fire TV. [#385](../../pull/385)
- **New:** Remote quick actions support more streaming apps, including regional, music and self-hosted ones. [#384](../../pull/384)
- **Improved:** On Fire TV, the Android card shows the Fire OS version, and Check for updates opens About or Fire TV Settings with directions to the update screen. [#365](../../pull/365)
- **Improved:** The Remote now has its own round button, in a notch in the middle of the bottom bar, on every tab. [#368](../../pull/368), [#388](../../pull/388)
- **Improved:** "Get a better home screen" moved from Apps to the Overview page. [#368](../../pull/368)
- **Improved:** One tap on the Remote's volume keys moves the volume in a single jump, without the lag of several key presses. [#372](../../pull/372)
- **Improved:** The home screen suggestion now appears after the TV is debloated, not on first connect. [#374](../../pull/374)
- **Improved:** Tweaks › Home screen always offers Change home screen, and the picker opens on your current launcher. [#386](../../pull/386)
- **Improved:** Each app on Apps shows Open and Stop by state, and one remove button. [#403](../../pull/403)
- **Fixed:** On Fire TV, Tweaks › Home screen no longer offers Firehomestarter as a launcher. [#409](../../pull/409), [#411](../../pull/411)
- **Fixed:** Screenshots and files saved from the TV no longer fail when you rename them in the save picker. [#369](../../pull/369)
- **Fixed:** A dropped connection no longer logs you out of a TV. [#402](../../pull/402)
- **Fixed:** A TV added by IP:port is found again after its port changes. [#402](../../pull/402)
- **Fixed:** Pairing gives up after 30 seconds instead of hanging. [#402](../../pull/402)
- **Fixed:** Tweaks › Private DNS: a provider that doesn't work is undone. [#400](../../pull/400)
- **Fixed:** History keeps a Home switch or reset even if the TV drops mid-way. [#399](../../pull/399)
- **Fixed:** An unsigned list never replaces Tellyscope's signed one. [#392](../../pull/392)

## 0.15.1 — 2026-11-06

- **Improved:** Reset TV to how it shipped also puts Private DNS back to Automatic and animations back to normal speed, when they've been changed. Undo puts them back too. [#360](../../pull/360)
- **Fixed:** Fire TVs no longer offer Faster animations, which broke their side menu. [#359](../../pull/359)
- **Fixed:** Started off Wi-Fi, the Remote's app buttons now load once the phone is back online, without a restart. [#341](../../pull/341)
- **Fixed:** Forgetting your last TV starts looking for TVs right away. [#358](../../pull/358)
- **Fixed:** With a VPN on, the scan says so instead of "not on Wi-Fi". [#354](../../pull/354)
- **Fixed:** TVs on wireless debugging reconnect on their own after their port changes. [#353](../../pull/353)
- **Fixed:** History's Restore everything count now matches what Restore actually turns back on. [#336](../../pull/336)
- **Fixed:** Restore everything puts the TV back as it was before Tellyscope's first change: apps on or off however often they flipped, Home, Private DNS and animation speed. A step the TV refuses no longer stops the rest. [#340](../../pull/340)

## 0.15.0 — 2026-11-04

- **New:** Advanced has a Shell for any `adb shell` command; changes ask first. [#314](../../pull/314)
- **New:** The Remote has a touchpad: swipe to move, tap for OK. [#312](../../pull/312)
  - Switch between it and the D-pad in the Remote's ⋮ menu.
- **Improved:** Advanced is split into four tabs: This TV, CPU, RAM and Network. [#314](../../pull/314)
  - This TV shows CPU, memory and storage rings, network speed, Wi-Fi, signal and MAC.
  - CPU, RAM and Network open with a summary over a list of apps.
  - Tap an app to see its processes and connections.
  - Tap This TV's memory ring or network graph to open its tab.
  - Swipe sideways to switch tabs on Advanced and Apps.
- **Improved:** On the Remote, the text box hides until you tap the keyboard key. [#312](../../pull/312)
- **Improved:** Launchers, app names and streaming services come from Tellyscope's own signed list. [#323](../../pull/323)
  - If the list can't be verified, you confirm it; installing a launcher shows the list and its signer.
  - The signed list decides which launchers get accessibility access; if it can't be verified, none do.
  - A copy of a launcher too old to have one is skipped.
- **Fixed:** Off Wi-Fi or offline, Tellyscope now says why instead of blaming the TV. [#313](../../pull/313)
  - Off Wi-Fi, screens and failed sends say the phone isn't on Wi-Fi.
  - Reconnect on Overview opens the Wi-Fi panel.
  - Installed and Built-in say why they're empty, not "Nothing here yet."
  - Reconnecting to a TV no longer leaves every action saying it's offline.
- **Fixed:** Installing or sending a file from phone storage no longer drops the TV. [#301](../../pull/301)
  - Picking an app right after the link dropped no longer fails partway through.
  - A file the phone can't read, or a TV that doesn't answer, says which.
  - The install dialog no longer closes by itself after picking an app.
- **Fixed:** On fixed-volume Fire TVs and HDMI boxes, mute and volume gray out. [#307](../../pull/307)
  - A line says to use the TV's own remote instead.
- **Fixed:** On the Remote, a perfectly still tap on empty space closes the keyboard. [#300](../../pull/300)
- **Fixed:** Apps without a name no longer show a Java class name. [#303](../../pull/303)
- **Fixed:** Philips Help stays on; turning it off broke the HDMI input picker. [#299](../../pull/299)
- **Fixed:** On Android 7 and older, Clear caches says it needs Android 8, not an error. [#304](../../pull/304)

## 0.14.0 — 2026-10-30

- **New:** Hindi, Chinese, Japanese, Russian and Spanish support, machine-made; corrections welcome. [#272](../../pull/272)
- **New:** Settings › What's new shows each version's changes, and what an update brings. [#271](../../pull/271)
- **Improved:** The update dialog offers Download APK, which gets the new version straight from its release. [#271](../../pull/271)
- **Improved:** Tweaks shows the same TV-offline screen as Files. [#273](../../pull/273)
- **Improved:** Remote volume moves the full range in about 15 taps, without lag. [#267](../../pull/267)
- **Improved:** The Temp reading is gone, since many TVs don't let apps read it. [#268](../../pull/268)
- **Fixed:** With the TV away, app rows grey out and won't open. [#273](../../pull/273)
- **Fixed:** Connect says when the phone has dropped off Wi-Fi, and Try again waits for Wi-Fi instead of failing at once. [#274](../../pull/274)
- **Fixed:** On Fire TV, making Projectivy Home now opens it straight away, without a Home press. [#263](../../pull/263)
- **Fixed:** On Fire TV, Reset TV now puts Amazon's launcher back when Projectivy holds Home, by turning its accessibility service off. Undo turns it back on. [#263](../../pull/263)
- **Fixed:** Who has access hides leftover connections when only this phone is allowed. [#269](../../pull/269)

## 0.13.0 — 2026-10-29

- **New:** Remote buttons open Netflix, YouTube, Plex and 20 more streaming apps. [#224](../../pull/224)
  - Hold a button to pick up to three.
- **New:** On Fire TV, Tellyscope downloads Projectivy, checks its signature and installs it. [#232](../../pull/232)
- **New:** On Android TV, Projectivy can also be downloaded directly, after a warning. [#236](../../pull/236)
- **New:** Who has access shows the TV's Allow prompt, and answers it from the phone. [#253](../../pull/253)
- **Improved:** New launchers and streaming apps arrive without an app update. [#225](../../pull/225)
- **Improved:** On the Remote, tap empty space to close the keyboard. [#222](../../pull/222)
- **Improved:** Debloat ticks a whole group of apps in one tap, from its heading. [#219](../../pull/219)
- **Improved:** Install a home screen offers Projectivy and FLauncher, and marks ones already installed. [#223](../../pull/223)
- **Improved:** While you type on the Remote, the D-pad gets more room. [#229](../../pull/229)
- **Improved:** Find your TV looks again every 10 seconds, and has a Rescan button. [#234](../../pull/234)
- **Improved:** Switching TVs shows each TV's apps straight away. [#242](../../pull/242)
- **Improved:** Install apps opens in Downloads, showing only apps. [#253](../../pull/253)
- **Fixed:** On Fire TV, a debugging prompt hidden behind the remote alert shows on the phone. [#237](../../pull/237)
- **Fixed:** On Fire TV, Apps › Open now opens the app. [#248](../../pull/248)
- **Fixed:** Apps without a name of their own no longer show a class name. [#249](../../pull/249)

## 0.12.0 — 2026-10-28

- **New:** Reset TV, in ⋮: turn your TV back to how it shipped, with one Undo. [#192](../../pull/192)
  - Turns preinstalled apps back on and brings back uninstalled ones; apps the maker shipped off stay off.
  - Makes the TV's own launcher Home again; launchers you installed stay installed.
- **New:** Debloat shows each app as it turns off, then what worked and what didn't. [#214](../../pull/214)
- **Improved:** The Remote opens as a sheet over your TV and never scrolls. [#198](../../pull/198)
  - Screen off and Restart TV sit beside the handle; the header shows the TV's state.
  - Dock apps get equal, well-spaced slots, so a tap can't hit the wrong app.
  - On short phones, mute and volume move beside the D-pad; while typing, the D-pad shrinks to fit.
- **Fixed:** Reset TV's buttons sit above the navigation bar, not under it. [#207](../../pull/207)
- **Fixed:** Turning on an app the TV switched off says why, not a raw error. [#205](../../pull/205)
- **Fixed:** Make home and Reset TV go straight to the new home screen. [#208](../../pull/208)
- **Fixed:** After Reset TV, Debloat counts and lists the apps it turned back on. [#209](../../pull/209)
- **Fixed:** Tapping a dock app on the Remote vibrates, like the keys do. [#213](../../pull/213)

## 0.11.3 — 2026-10-28

- **Fixed:** The TV's page shows the result of a change right away. [#202](../../pull/202)
  - A stopped or turned-off app leaves Running at once, and an opened one joins it.
  - Free storage updates right after clearing caches, installing, uninstalling or uploading.
  - A change that fails partway shows what the TV has now.
  - A device you allow shows under access straight away.

## 0.11.2 — 2026-10-28

- **Improved:** The Share message now says what Tellyscope does, in a friendlier voice. [#197](../../pull/197)
- **Fixed:** An unpaired TV on wireless debugging asks for the pairing code, not "didn't answer". [#200](../../pull/200)

## 0.11.1 — 2026-10-27

- **New:** Share Tellyscope, in ⋮ and in Settings, sends a friend the GitHub link. [#191](../../pull/191)

## 0.11.0 — 2026-10-27

- **New:** A Home screen card in Tweaks: pick your TV's home screen in one place. [#186](../../pull/186)
  - Switch between Projectivy, FLauncher and the TV's own launcher with one tap.
  - Launchers you installed stay on. Only the TV's built-in one is turned off, and Undo brings it back.
- **Improved:** The ⋮ menu is now a bottom sheet with bigger rows. [#188](../../pull/188)
  - History (every change, with Undo and Restore everything) moved here from Tweaks.
  - A dot on ⋮ tells you when there's a new change in History.
  - Advanced is renamed Advanced monitor.
- **Improved:** The Remote's dock moves to the bottom; Screen off and Restart go under ⋮. [#182](../../pull/182)
- **Improved:** Debloat says when the list is all done, and what to try next. [#181](../../pull/181)
- **Improved:** Every dialog uses one style, with the main action filled. [#180](../../pull/180)
- **Fixed:** Undo in History turns off a new home screen's accessibility service, as promised. [#185](../../pull/185)
- **Fixed:** Restore everything always ends on your TV's own home screen. [#184](../../pull/184)
- **Fixed:** The Remote's backspace no longer closes the TV app once the box is empty. [#183](../../pull/183)

## 0.10.1 — 2026-10-27

- **Improved:** Apps shows it's loading while the TV's app list is read. [#176](../../pull/176)
- **Improved:** Opening a TV reads its apps once, in one go, so Apps fills in sooner. [#173](../../pull/173)
- **Improved:** App icons load once per TV and no longer slow the screen down. [#175](../../pull/175)
- **Improved:** Tellyscope stops polling your TV while it's in the background. [#172](../../pull/172)
- **Improved:** The TV's page no longer redraws every app each second. [#174](../../pull/174)

## 0.10.0 — 2026-10-26

- **New:** Pick a better home screen, install it from the Play Store and switch to it. [#152](../../pull/152)
- **New:** Remove the home screen you're using; your TV switches back to its own first. [#158](../../pull/158)
- **Improved:** A launcher's accessibility service only turns on if you say yes. [#150](../../pull/150)
- **Improved:** The Remote's clear key deletes one letter; hold it to keep deleting. [#162](../../pull/162)
- **Improved:** On Fire TV, the Remote's Home button opens your chosen home screen (tester needed). [#153](../../pull/153)
- **Improved:** A USB camera shows up once, with a camera icon, under Input. [#154](../../pull/154)
- **Fixed:** Only the home screen you actually use is protected from removal. [#163](../../pull/163)
- **Fixed:** If your TV takes back this phone's access, you're logged out instead of asked again and again. [#149](../../pull/149)

## 0.9.0 — 2026-10-26

- **New:** A button on the Remote empties the TV's text box. [#144](../../pull/144)
- **New:** Screen off turns off the TV's picture from the Remote; any key wakes it. [#139](../../pull/139)
- **New:** See who has ADB access to your TV, and remove it in one tap. [#137](../../pull/137)
- **New:** Connected devices shows what's paired or plugged into the TV. [#137](../../pull/137)
- **Improved:** The warning about another computer shows without scrolling. [#143](../../pull/143)
- **Improved:** The dock picker leaves out built-in phone-style apps like Camera. [#138](../../pull/138)
- **Improved:** About links to the website, GitHub and the demo video. [#137](../../pull/137)
- **Fixed:** Remove all other access waits for this phone to be allowed again. [#141](../../pull/141)
- **Fixed:** The Remote no longer jumps while you type. [#141](../../pull/141)
- **Fixed:** Apps show their real icon, not a banner strip or letter. [#136](../../pull/136)

## 0.8.1 — 2026-10-25

- **New:** The Remote has icon keys like Google TV's phone remote, with Menu. [#132](../../pull/132)

## 0.8.0 — 2026-10-25

- **New:** Report a problem or help add your TV: GitHub opens with the report filled in. [#127](../../pull/127)
- **New:** About shows the app's version and its GitHub page. [#125](../../pull/125)
- **New:** Dock up to four apps on the Remote, one tap to open. [#120](../../pull/120)
- **New:** Get Tellyscope from Orion Store or Obtainium, with badges in the README. [#123](../../pull/123)
- **Improved:** TV-only apps get a clear letter tile in their banner's colours. [#131](../../pull/131)
- **Improved:** Restart TV sits in the Remote's top bar and waits with you. [#120](../../pull/120)
- **Improved:** Sleep and Menu leave the Remote, making room for the dock. [#120](../../pull/120)
- **Fixed:** Menus and the TV header no longer turn purple without dynamic colour. [#119](../../pull/119)

## 0.7.0 — 2026-10-25

- **New:** The Remote is back, and keys land in about 50 ms. [#111](../../pull/111)
- **New:** Projectivy, AT4K and Dispatch stay Home: Set as default turns on their service. [#108](../../pull/108)
- **Improved:** Typing from the Remote takes a fraction of a second. [#111](../../pull/111)
- **Improved:** The Remote opens from a button at the bottom of the TV page. [#113](../../pull/113)
- **Fixed:** Apps no longer crashes on TVs that list an app twice. [#109](../../pull/109)
- **Fixed:** An older "Switched home back" loses its Undo after a newer switch. [#108](../../pull/108)

## 0.6.3 — 2026-10-25

- **New:** An Other chip in the pairing guide, for TVs not listed. [#103](../../pull/103)
- **Improved:** Each screen reads only what it shows, at its own rate. [#101](../../pull/101)
- **Fixed:** A slow stats read no longer drops the TV mid-change. [#101](../../pull/101)

## 0.6.2 — 2026-10-25

- **Improved:** The README names the scan's lookup of each TV's name. [#93](../../pull/93)
- **Fixed:** App buttons and Undo wait while another change is running. [#92](../../pull/92)
- **Fixed:** Turning off a launcher mid-switch no longer crashes the Apps tab. [#92](../../pull/92)
- **Fixed:** A TV connecting mid-copy no longer hides the copy's dialog. [#93](../../pull/93)
- **Fixed:** Undo can't run twice on the same change. [#93](../../pull/93)
- **Fixed:** Fire TV and Philips Settings and the media storage service are protected. [#93](../../pull/93)
- **Fixed:** Debloat no longer crashes on a list that repeats an app. [#91](../../pull/91)
- **Fixed:** One bad entry no longer hides every debloat list. [#91](../../pull/91)
- **Fixed:** Sending a file never overwrites a hidden file on the TV. [#91](../../pull/91)
- **Fixed:** A failed Private DNS put-back is reported, with Undo in History. [#91](../../pull/91)
- **Fixed:** An empty scan now retries every 15 seconds. [#91](../../pull/91)

## 0.6.1 — 2026-10-25

- **Fixed:** Set as default launcher now works when Android TV Home is Home. [#84](../../pull/84)

## 0.6.0 — 2026-10-24

- **New:** Switch home back to the TV's own launcher in one tap; list keeps only warn. [#76](../../pull/76)
- **Improved:** The README now shows a real TV home screen after Tellyscope. [#79](../../pull/79)
- **Improved:** Debloat finds your TV's list itself, or its maker's, or lets you pick. [#70](../../pull/70)
- **Improved:** The TV tops every tab and folds into the bar as you scroll. [#71](../../pull/71)
- **Improved:** Apps splits into Running, Installed and Built-in tabs, with the apps the TV needs folded under System. [#72](../../pull/72)
- **Improved:** The TV's icon and name glide into the bar, Apps and Files pin their buttons, and empty pages say so. [#74](../../pull/74)
- **Improved:** Protected apps drop the lock icon; the line saying why stays. [#74](../../pull/74)
- **Improved:** Search apps sits under the Apps buttons and opens to every matching app, full screen. [#78](../../pull/78)
- **Improved:** The ⋮ menu names its TV and groups its items; Settings folds the list source under Advanced. [#78](../../pull/78)
- **Improved:** Messages at the bottom of the screen clear after 4 seconds, not 10. [#77](../../pull/77)
- **Fixed:** The upload icon draws properly again. [#74](../../pull/74)
- **Fixed:** Welcome and pairing buttons no longer hide under the phone's navigation buttons. [#69](../../pull/69)

## 0.5.0 — 2026-10-24

- **New:** The app opens on its logo, then a one-time welcome for first-time users. [#65](../../pull/65)
- **Improved:** Add your TV step by step, with a screen per TV showing this phone's key. [#66](../../pull/66)
- **Improved:** Overview puts the TV first, with chips to switch and debloat counts. [#64](../../pull/64)
- **Improved:** An offline TV keeps its maker and Android version after the app restarts. [#63](../../pull/63)

## 0.4.0 — 2026-10-24

- **Improved:** Each TV's page has four tabs: Overview, Apps, Files and Tweaks. [#60](../../pull/60)

## 0.3.0 — 2026-10-24

- **New:** Off Wi-Fi, the scan screen shows how to connect instead of an empty list. [#55](../../pull/55)
- **Improved:** Picking your TV: your match on its own, or search by maker. [#49](../../pull/49)

## 0.2.2 — 2026-10-23

- **Improved:** Checks for a new version every 30 minutes, not 6 hours. [#53](../../pull/53)
- **Fixed:** Pairing finds the port the TV shows now, after the dialog reopens. [#54](../../pull/54)

## 0.2.1 — 2026-10-23

- **Fixed:** Wireless-debugging TVs ask for the pairing code instead of looping on Allow. [#50](../../pull/50)

## 0.2.0 — 2026-10-23

- **New:** Uninstall apps you installed yourself; apps that came with the TV can only be disabled. [#33](../../pull/33)
- **New:** Block ads on the whole TV with Private DNS, AdGuard by default. [#35](../../pull/35)
- **New:** Faster animations: menus move at twice the speed. [#35](../../pull/35)
- **New:** Clear every app's cache in one tap; app data stays. [#35](../../pull/35)
- **New:** Save a screenshot of the TV to your phone. [#35](../../pull/35)
- **New:** Allow or deny another device's connection request from your phone. [#36](../../pull/36)
- **New:** Set another launcher, like Projectivy, as default; Undo restores yours. [#37](../../pull/37)
- **New:** Use your own fork of the debloat lists, set in Settings. [#40](../../pull/40)
- **New:** Hear when a new version is out; turn it off in Settings. [#43](../../pull/43)
- **Improved:** Apps that can't be changed fold into their own section below the list. [#33](../../pull/33)
- **Fixed:** App icons that failed to load once now come back, with a fallback to the banner. [#34](../../pull/34)

## 0.1.0 — 2026-10-23

- **New:** A new app icon: a telescope with a TV screen for a lens. [#28](../../pull/28)
- **New:** Install apps on the TV from an APK, split APKs or a bundle. [#9](../../pull/9)
- **New:** Send files to the TV's Download or Movies folder, and save them back. [#9](../../pull/9)
- **New:** Suggested apps to disable, from a tested list for your TV. [#11](../../pull/11)
- **New:** An icon shows whether each device is a TV, projector, Fire TV or stick. [#18](../../pull/18)
- **New:** Debloat in two steps: pick your TV, then review every app it turns off. [#23](../../pull/23)
- **Improved:** The confirm before disabling suggested apps names every app. [#19](../../pull/19)
- **Improved:** System updaters, Wi-Fi resources and Chrome's library are now protected. [#19](../../pull/19)
- **Improved:** The TV page leads with the TV, its vitals and big action buttons. [#23](../../pull/23)
- **Improved:** Undoing a Turn on in History asks before disabling the app. [#25](../../pull/25)
- **Fixed:** Processes, screen state, connections and data used now show on real TVs. [#17](../../pull/17)
- **Fixed:** A TV on Wi-Fi no longer shows its connection as Ethernet. [#17](../../pull/17)
- **Fixed:** Done and error messages stay on screen long enough to read. [#20](../../pull/20)
- **Fixed:** Undo and results always go to the TV the action ran on. [#20](../../pull/20)
- **Fixed:** Adding a TV with a port above 65535 shows a message, not a crash. [#25](../../pull/25)
- **Fixed:** Losing Wi-Fi while pairing shows a message, not a crash. [#25](../../pull/25)
- **Fixed:** A broken suggestions list can no longer crash the app. [#25](../../pull/25)
