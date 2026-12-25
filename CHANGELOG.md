# Changelog

What changed in each Tellyscope release, newest first, for the people using
the app. Headings are `## <version> — <date>`, where `<version>` is the
release's `versionName`.

How a line reads:

- One line per change: `- **New:**`, `**Improved:**` or `**Fixed:**`, in that
  order within a section, ending with links to its PRs.
- Short and to the point: about ten words, one plain sentence, no sub-points.
  The PR link carries the detail.
- Say what the user sees or can do, not how it works: "Remote volume covers
  the full range in about 15 taps", not "volume uses a single key event".
- Small UI tweaks share one line per release: `**Improved:** UI fixes and
  improvements.` with all their PR links.
- A fix or follow-up to something new in the same release folds into that
  feature's line as another link; it gets no line of its own.

Pull requests don't edit this file. Each one puts its line in its
description instead, as `Changelog: **Fixed:** …`. The `[release]` pull
request for an alpha copies the lines of the pull requests merged since the
last release under `## Unreleased`, and changes nothing else. A release
renames that heading to its version and date. A pull request into `main`
fails CI until this file has a section for its version.

## 0.18.0 — 2026-12-15

- **New:** The Remote shows what's playing, with a full player and search. [#497](../../pull/497), [#505](../../pull/505), [#510](../../pull/510), [#520](../../pull/520)
- **New:** Cast your phone's screen and sound to the TV. [#500](../../pull/500), [#509](../../pull/509)
- **New:** Install app files (.apk, .apkm, .apks, .xapk) on the TV from Files. [#499](../../pull/499)
- **New:** Czech support, translated by @MufCZ. [#493](../../pull/493)
- **New:** Bangla support, machine-made; corrections welcome. [#507](../../pull/507)
- **New:** Arabic support, translated by @Kin7000k. [#513](../../pull/513), [#516](../../pull/516)
- **Improved:** Tellyscope is on Google Play for everyone. [#476](../../pull/476)
- **Improved:** UI fixes and improvements. [#481](../../pull/481), [#498](../../pull/498), [#515](../../pull/515), [#518](../../pull/518)
- **Fixed:** Finds and connects to a TV on the phone's hotspot. [#485](../../pull/485)
- **Fixed:** A volume tap moves the TV's volume one step. [#492](../../pull/492)
- **Fixed:** Debloat finds the right lists for more TVs and projectors. [#504](../../pull/504), [#506](../../pull/506)
- **Fixed:** The Apps tab fills again after a brief network drop. [#520](../../pull/520)
- **Fixed:** A saved TV that asks for its pairing code again offers Pair. [#502](../../pull/502)

## 0.17.0 — 2026-11-25

- **New:** Files opens videos, songs and pictures on the TV, and deletes files. [#449](../../pull/449), [#462](../../pull/462), [#467](../../pull/467)
- **New:** Remote modes: D-pad, Touchpad, a pointer and a game controller. [#443](../../pull/443), [#462](../../pull/462), [#463](../../pull/463)
- **New:** Copy Shell output, see what an app takes with it, and skip apps in Debloat. [#437](../../pull/437)
- **New:** Turkish support, translated by @Dikistutmaz-Sabri. [#436](../../pull/436)
- **New:** Brazilian Portuguese support, translated by @mafhper. [#441](../../pull/441)
- **Improved:** One Material 3 style across every screen. [#460](../../pull/460), [#461](../../pull/461)
- **Improved:** Debloat and Reset TV stay open until done, and Stop works. [#439](../../pull/439)
- **Improved:** Fewer background requests to the TV. [#431](../../pull/431)
- **Improved:** Apps and the debloat list show at once on reopen; Debloat has Refresh. [#473](../../pull/473)
- **Improved:** The GitHub page explains every feature, with screenshots. [#464](../../pull/464)
- **Improved:** UI fixes and improvements. [#432](../../pull/432), [#435](../../pull/435), [#442](../../pull/442), [#466](../../pull/466)
- **Fixed:** Switching back to the app no longer flashes the TV offline. [#468](../../pull/468), [#470](../../pull/470)
- **Fixed:** Restore everything puts Home back after Reset TV. [#453](../../pull/453)
- **Fixed:** Shell's first command after returning to the app works. [#453](../../pull/453)
- **Fixed:** Play build pairs with a code on Android 16. [#452](../../pull/452)
- **Fixed:** A home screen switch that can't fully undo says so. [#448](../../pull/448)
- **Fixed:** Installs work on TVs that refuse streamed APKs. [#444](../../pull/444)
- **Fixed:** Shell no longer crashes on TV errors or freezes on fast output. [#433](../../pull/433)
- **Fixed:** A running Debloat or Reset survives switching or reconnecting the TV. [#393](../../pull/393)
- **Fixed:** Add your TV no longer skips ahead and lets you reopen steps. [#430](../../pull/430)
- **Fixed:** TVs stay connected while the app is in the background. [#428](../../pull/428)
- **Fixed:** A tampered list index can't pass the signature check. [#427](../../pull/427)

## 0.16.0 — 2026-11-06

- **New:** The Remote's Apps key shows the TV's streaming apps. [#373](../../pull/373), [#384](../../pull/384)
- **New:** More home screens to choose from, on Fire TV too. [#367](../../pull/367), [#381](../../pull/381)
- **New:** Apps opens the TV's app store. [#385](../../pull/385)
- **New:** Remote quick actions for more streaming apps. [#384](../../pull/384)
- **Improved:** Fire TV shows its Fire OS version and where to update. [#365](../../pull/365)
- **Improved:** A round Remote button in the bottom bar on every tab. [#368](../../pull/368), [#388](../../pull/388)
- **Improved:** One volume tap moves the volume in a single jump. [#372](../../pull/372)
- **Improved:** Home screen suggestions come after debloating, and the picker is easier. [#368](../../pull/368), [#374](../../pull/374), [#386](../../pull/386)
- **Improved:** UI fixes and improvements. [#403](../../pull/403)
- **Fixed:** Fire TV no longer offers Firehomestarter as a launcher. [#409](../../pull/409), [#411](../../pull/411)
- **Fixed:** Renaming a file in the save picker no longer fails. [#369](../../pull/369)
- **Fixed:** Connections recover better: no logouts, new ports found, pairing times out. [#402](../../pull/402)
- **Fixed:** A Private DNS provider that doesn't work is undone. [#400](../../pull/400)
- **Fixed:** History keeps a change even if the TV drops mid-way. [#399](../../pull/399)
- **Fixed:** An unsigned list never replaces the signed one. [#392](../../pull/392)

## 0.15.1 — 2026-11-06

- **Improved:** Reset TV also puts Private DNS and animations back. [#360](../../pull/360)
- **Fixed:** Fire TVs no longer offer Faster animations, which broke their menu. [#359](../../pull/359)
- **Fixed:** The Remote's app buttons load once the phone is back on Wi-Fi. [#341](../../pull/341)
- **Fixed:** Forgetting your last TV starts a new search at once. [#358](../../pull/358)
- **Fixed:** With a VPN on, the scan says so. [#354](../../pull/354)
- **Fixed:** Wireless-debugging TVs reconnect after their port changes. [#353](../../pull/353)
- **Fixed:** Restore everything brings back exactly what it promises. [#336](../../pull/336), [#340](../../pull/340)

## 0.15.0 — 2026-11-04

- **New:** A Shell in Advanced for any `adb shell` command. [#314](../../pull/314)
- **New:** A touchpad on the Remote. [#312](../../pull/312)
- **Improved:** Advanced has tabs for This TV, CPU, RAM and Network. [#314](../../pull/314)
- **Improved:** The Remote's text box shows only when you need it. [#312](../../pull/312)
- **Improved:** Launchers and app names come from a signed list. [#323](../../pull/323)
- **Fixed:** Off Wi-Fi, Tellyscope says so instead of blaming the TV. [#313](../../pull/313)
- **Fixed:** Installing or sending from phone storage no longer drops the TV. [#301](../../pull/301)
- **Fixed:** Volume greys out on fixed-volume TVs and boxes. [#307](../../pull/307)
- **Fixed:** Philips Help stays on, keeping the HDMI picker working. [#299](../../pull/299)
- **Fixed:** UI fixes. [#300](../../pull/300), [#303](../../pull/303), [#304](../../pull/304)

## 0.14.0 — 2026-10-30

- **New:** Hindi, Chinese, Japanese, Russian and Spanish, machine-made; corrections welcome. [#272](../../pull/272)
- **New:** What's new shows each version's changes. [#271](../../pull/271)
- **Improved:** Download updates straight from the update dialog. [#271](../../pull/271)
- **Improved:** Remote volume covers the full range in about 15 taps. [#267](../../pull/267)
- **Improved:** UI fixes and improvements. [#268](../../pull/268), [#273](../../pull/273)
- **Fixed:** Connect waits for Wi-Fi instead of failing at once. [#274](../../pull/274)
- **Fixed:** Fire TV: Projectivy opens at once and Reset TV restores Amazon's launcher. [#263](../../pull/263)
- **Fixed:** Who has access hides leftover connections. [#269](../../pull/269)

## 0.13.0 — 2026-10-29

- **New:** Remote buttons open Netflix, YouTube, Plex and 20 more apps. [#224](../../pull/224)
- **New:** Fire TV downloads, checks and installs Projectivy. [#232](../../pull/232)
- **New:** Android TV can download Projectivy directly, after a warning. [#236](../../pull/236)
- **New:** Answer the TV's Allow prompt from the phone. [#253](../../pull/253)
- **Improved:** New launchers and streaming apps arrive without an app update. [#225](../../pull/225)
- **Improved:** Debloat ticks a whole group in one tap. [#219](../../pull/219)
- **Improved:** Install a home screen offers Projectivy and FLauncher. [#223](../../pull/223)
- **Improved:** Find your TV rescans every 10 seconds. [#234](../../pull/234)
- **Improved:** UI fixes and improvements. [#222](../../pull/222), [#229](../../pull/229), [#242](../../pull/242), [#253](../../pull/253)
- **Fixed:** Fire TV: a debugging prompt hidden behind the remote alert shows on the phone. [#237](../../pull/237)
- **Fixed:** Fire TV: Apps › Open opens the app. [#248](../../pull/248)
- **Fixed:** Apps without a name no longer show a class name. [#249](../../pull/249)

## 0.12.0 — 2026-10-28

- **New:** Reset TV: back to how it shipped, with one Undo. [#192](../../pull/192)
- **New:** Debloat shows each app as it turns off, then the results. [#214](../../pull/214)
- **Improved:** The Remote opens as a sheet that never scrolls. [#198](../../pull/198)
- **Fixed:** After Reset TV, Debloat counts the apps it turned back on. [#209](../../pull/209)
- **Fixed:** Turning on an app the TV switched off says why. [#205](../../pull/205)
- **Fixed:** Make home and Reset TV go straight to the new home screen. [#208](../../pull/208)
- **Fixed:** UI fixes. [#207](../../pull/207), [#213](../../pull/213)

## 0.11.3 — 2026-10-28

- **Fixed:** The TV's page shows the result of a change right away. [#202](../../pull/202)

## 0.11.2 — 2026-10-28

- **Improved:** A friendlier Share message. [#197](../../pull/197)
- **Fixed:** An unpaired wireless-debugging TV asks for the pairing code. [#200](../../pull/200)

## 0.11.1 — 2026-10-27

- **New:** Share Tellyscope with a friend. [#191](../../pull/191)

## 0.11.0 — 2026-10-27

- **New:** Pick your TV's home screen in one place, in Tweaks. [#186](../../pull/186)
- **Improved:** ⋮ is a bottom sheet, with History moved into it. [#188](../../pull/188)
- **Improved:** UI fixes and improvements. [#180](../../pull/180), [#181](../../pull/181), [#182](../../pull/182)
- **Fixed:** Undo turns off a new home screen's accessibility service. [#185](../../pull/185)
- **Fixed:** Restore everything ends on the TV's own home screen. [#184](../../pull/184)
- **Fixed:** Backspace on an empty box no longer closes the TV app. [#183](../../pull/183)

## 0.10.1 — 2026-10-27

- **Improved:** Apps loads faster and Tellyscope uses less of the TV. [#172](../../pull/172), [#173](../../pull/173), [#174](../../pull/174), [#175](../../pull/175), [#176](../../pull/176)

## 0.10.0 — 2026-10-26

- **New:** Pick, install and switch to a better home screen. [#152](../../pull/152)
- **New:** Remove the home screen you're using safely. [#158](../../pull/158)
- **Improved:** A launcher's accessibility service turns on only if you agree. [#150](../../pull/150)
- **Improved:** Fire TV's Home button opens your chosen home screen. [#153](../../pull/153)
- **Improved:** UI fixes and improvements. [#154](../../pull/154), [#162](../../pull/162)
- **Fixed:** Only the home screen in use is protected from removal. [#163](../../pull/163)
- **Fixed:** A TV that revokes access logs you out instead of looping. [#149](../../pull/149)

## 0.9.0 — 2026-10-26

- **New:** Screen off from the Remote; any key wakes it. [#139](../../pull/139)
- **New:** See and remove who has ADB access to your TV. [#137](../../pull/137)
- **New:** See what's paired or plugged into the TV. [#137](../../pull/137)
- **New:** Clear the TV's text box from the Remote. [#144](../../pull/144)
- **Improved:** UI fixes and improvements. [#137](../../pull/137), [#138](../../pull/138), [#143](../../pull/143)
- **Fixed:** Remove all other access waits for this phone to be allowed again. [#141](../../pull/141)
- **Fixed:** The Remote no longer jumps while you type. [#141](../../pull/141)
- **Fixed:** Apps show their real icons. [#136](../../pull/136)

## 0.8.1 — 2026-10-25

- **New:** Icon keys on the Remote, like Google TV's, with Menu. [#132](../../pull/132)

## 0.8.0 — 2026-10-25

- **New:** Report a problem or help add your TV, through GitHub. [#127](../../pull/127)
- **New:** Dock up to four apps on the Remote. [#120](../../pull/120)
- **New:** Get Tellyscope from Orion Store or Obtainium. [#123](../../pull/123)
- **New:** About shows the version and GitHub page. [#125](../../pull/125)
- **Improved:** UI fixes and improvements. [#119](../../pull/119), [#120](../../pull/120), [#131](../../pull/131)

## 0.7.0 — 2026-10-25

- **New:** The Remote is back, with keys in about 50 ms. [#111](../../pull/111)
- **New:** Projectivy, AT4K and Dispatch stay Home once set as default. [#108](../../pull/108)
- **Improved:** Typing from the Remote is near-instant. [#111](../../pull/111)
- **Improved:** The Remote opens from a button on the TV page. [#113](../../pull/113)
- **Fixed:** Apps no longer crashes on TVs that list an app twice. [#109](../../pull/109)
- **Fixed:** An older home switch loses its Undo after a newer one. [#108](../../pull/108)

## 0.6.3 — 2026-10-25

- **New:** An Other option in the pairing guide. [#103](../../pull/103)
- **Improved:** Each screen reads only what it shows. [#101](../../pull/101)
- **Fixed:** A slow stats read no longer drops the TV. [#101](../../pull/101)

## 0.6.2 — 2026-10-25

- **Fixed:** Crashes in Apps and Debloat on repeated entries or launcher switches. [#91](../../pull/91), [#92](../../pull/92)
- **Fixed:** Actions and Undo can't overlap or run twice. [#92](../../pull/92), [#93](../../pull/93)
- **Fixed:** Fire TV and Philips Settings are protected. [#93](../../pull/93)
- **Fixed:** Sending a file never overwrites a hidden file. [#91](../../pull/91)
- **Fixed:** A failed Private DNS put-back is reported, with Undo. [#91](../../pull/91)
- **Fixed:** An empty scan retries every 15 seconds. [#91](../../pull/91)

## 0.6.1 — 2026-10-25

- **Fixed:** Set as default launcher works when Android TV Home is Home. [#84](../../pull/84)

## 0.6.0 — 2026-10-24

- **New:** Switch home back to the TV's own launcher in one tap. [#76](../../pull/76)
- **Improved:** Debloat finds your TV's list itself. [#70](../../pull/70)
- **Improved:** Apps splits into Running, Installed and Built-in. [#72](../../pull/72)
- **Improved:** Search apps opens every match, full screen. [#78](../../pull/78)
- **Improved:** UI fixes and improvements. [#69](../../pull/69), [#71](../../pull/71), [#74](../../pull/74), [#77](../../pull/77), [#78](../../pull/78), [#79](../../pull/79)

## 0.5.0 — 2026-10-24

- **New:** A logo screen and a one-time welcome. [#65](../../pull/65)
- **Improved:** Add your TV step by step. [#66](../../pull/66)
- **Improved:** Overview puts the TV first. [#64](../../pull/64)
- **Improved:** An offline TV keeps its details after a restart. [#63](../../pull/63)

## 0.4.0 — 2026-10-24

- **Improved:** Each TV has Overview, Apps, Files and Tweaks tabs. [#60](../../pull/60)

## 0.3.0 — 2026-10-24

- **New:** Off Wi-Fi, the scan shows how to connect. [#55](../../pull/55)
- **Improved:** Picking your TV: your match, or search by maker. [#49](../../pull/49)

## 0.2.2 — 2026-10-23

- **Improved:** Checks for a new version every 30 minutes. [#53](../../pull/53)
- **Fixed:** Pairing finds the TV's current port. [#54](../../pull/54)

## 0.2.1 — 2026-10-23

- **Fixed:** Wireless-debugging TVs ask for the pairing code instead of looping. [#50](../../pull/50)

## 0.2.0 — 2026-10-23

- **New:** Uninstall apps you installed yourself. [#33](../../pull/33)
- **New:** Block ads on the whole TV with Private DNS. [#35](../../pull/35)
- **New:** Faster animations, clear caches, and TV screenshots. [#35](../../pull/35)
- **New:** Answer another device's connection request from your phone. [#36](../../pull/36)
- **New:** Set another launcher as default, with Undo. [#37](../../pull/37)
- **New:** Use your own fork of the debloat lists. [#40](../../pull/40)
- **New:** Hear when a new version is out. [#43](../../pull/43)
- **Improved:** Apps that can't be changed fold into their own section. [#33](../../pull/33)
- **Fixed:** App icons that failed once now load. [#34](../../pull/34)

## 0.1.0 — 2026-10-23

- **New:** A new app icon. [#28](../../pull/28)
- **New:** Install APKs, split APKs and bundles on the TV. [#9](../../pull/9)
- **New:** Send files to the TV, and save them back. [#9](../../pull/9)
- **New:** Debloat in two steps, from a tested list for your TV. [#11](../../pull/11), [#23](../../pull/23)
- **New:** Icons for TVs, projectors, Fire TVs and sticks. [#18](../../pull/18)
- **Improved:** Safer debloating: every app named, more apps protected. [#19](../../pull/19), [#25](../../pull/25)
- **Improved:** The TV page leads with the TV and its vitals. [#23](../../pull/23)
- **Fixed:** TV stats show correctly on real TVs. [#17](../../pull/17)
- **Fixed:** Messages, Undo and results go to the right TV and stay readable. [#20](../../pull/20)
- **Fixed:** Bad input and lost Wi-Fi show a message, not a crash. [#25](../../pull/25)
