# Releasing NOVA PILL

A release is a GitHub release made from a tag. The workflow **Publish release** (`.github/workflows/release.yml`) does the work: it builds the APK, names it `NOVA-PILL-<version>.apk`, and publishes it with the notes from `docs/release-notes/<version>.md`. The app's *Updates* page reads these releases, so what you publish here is what people's phones are offered.

## Versions

| Where | Rule |
|---|---|
| `versionName` in `app/build.gradle.kts` | The version without the `v`: `3.0.0-beta.2`, `3.0.0`, `3.0.1`. |
| The tag | `v` plus `versionName`. The workflow stops if they differ. |
| `versionCode` in `app/build.gradle.kts` | Goes up with every published build. Android will not install a lower code over a higher one, and the Updates page refuses an older build ("This release is older than your app"). |
| Pre-release | Any version with a hyphen (`3.0.0-beta.1`) is published as a **pre-release**. A version without one is a normal release. |

Order of versions: `3.0.0-beta.1`, `3.0.0-beta.2`, `3.0.0`, `3.0.1`. A pre-release sorts before the final release it leads up to.

Suggested codes: beta.1 is 3, beta.2 is 4, and the final 3.0.0 is the next number after the last beta.

## Steps

1. **Choose the version.** Edit `versionName` and `versionCode` in `app/build.gradle.kts`.
2. **Write the notes** in `docs/release-notes/<version>.md` (see below). Without that file the release gets GitHub's generated notes.
3. **Commit and push the branch.** Wait for the *Android build* run to go green. It builds the debug and the release APK and runs the unit tests, so a problem is found before anything is published.
4. **Tag the commit and push the tag.**
   ```
   git tag v3.0.0-beta.2
   git push origin v3.0.0-beta.2
   ```
   The workflow can also be started by hand: *Actions, Publish release, Run workflow*, with the tag as input. That button only appears once `release.yml` is on the default branch.

   **If you cannot push tags** (some environments refuse it), make the release on the web page instead: *Releases, Draft a new release, Choose a tag*, type `v3.0.0-beta.2`, pick *Create new tag on publish*, set **Target** to the branch you built (not the default branch unless it holds this version), tick *Set as a pre-release* for a hyphenated version, and publish. Publishing the tag starts the workflow, which then adds the APK to that release and fills in what you left empty (see step 5).
5. **Watch the run** *Publish release*. It checks that the tag and `versionName` agree, runs the unit tests, builds the release APK, and creates the release. If a release with that tag already exists (for example one you made by hand), it adds the APK and fills in only what is missing: the notes when the text is empty, the title when it is just the tag, and the pre-release mark when the version has a hyphen. Text you wrote yourself is never overwritten.
6. **Check the release page:** the *Pre-release* label where it belongs, the file `NOVA-PILL-<version>.apk` under Assets, and the notes.
7. **Try it:** install the file on a phone. To try the in-app update, install the previous version first, then open *Settings, Updates, Check now*.

## Release notes

`docs/release-notes/<version>.md` is the text of the release page. Write it for the people who open that page: say what the release is, how to install it, what to try, how to report a problem.

The app shows a part of it too, on the Updates page. Mark that part with two lines (GitHub hides them):

```
<!-- app-notes:start -->
### New
- One short line per change.
<!-- app-notes:end -->
```

Only what lies between the markers is shown in the app, so the welcome, the install steps, the "please test" list and a translation can stay on the GitHub page only. Without the markers the app shows the whole text. Inside the markers, short one-line bullets read best on a phone. `3.0.0-beta.1.md` is an example.

## Signing

Every build, debug or release, is signed with one shared key kept in the repository (`app/debug.keystore`). That is why each build installs over the one before it, and why the Updates page can check that a download comes from the same key as the installed app. The key is public: it does not prove who built a file, and no secret is stored anywhere.

Two things follow from this:

- A build signed with another key (for example one made on another computer with a different debug key) cannot be installed over these. Uninstall first; the settings go with the old app.
- To publish in a store, sign with a key of your own, keep it out of the repository (use GitHub secrets), and expect people to uninstall once when they switch.

## If something goes wrong

- **"The tag says X but versionName is Y."** Change one of them, delete the wrong tag (`git push origin :refs/tags/v3.0.0-beta.2`) and tag again.
- **The workflow fails in the unit tests or the build.** No release is created. Fix the code, push, and tag again (delete the old tag first, as above).
- **The release exists but the file is wrong.** Run the workflow again for the same tag; it replaces the APK and keeps the notes. Edit the notes on the release page if needed.
- **The release page shows an old commit and no APK appears.** The tag was made on the default branch, which does not hold the workflow, so nothing ran. Delete the release, delete the tag on the *Tags* page, and create the release again with *Target* set to the branch you built. The *Target* button only shows for a **new** tag: if the form says "Existing tag", delete that tag first. For a version with a hyphen choose the *Pre-release* label. When it works, the release page shows the commit you built and, a few minutes later, the APK.
- **`git push` of the tag is refused (HTTP 403).** The environment you push from does not allow tag pushes. Make the release on the GitHub web page as described in step 4; the tag is created there.
- **The Updates page says "This release is older than your app".** The new APK has a lower `versionCode` than the installed app. Raise it and publish again.
- **People on a build with another signing key see "Signed with a different key".** They have to uninstall once; the page tells them how.
