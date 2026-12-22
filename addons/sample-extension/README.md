# Simple Extension

Reference extension add-on for Jump Browser. It injects a floating "Jump addon" button
into matching pages; tapping it shows the page title, URL and word count.

Build a local add-on repository with:

```bash
scripts/package-addon-repo.sh
```

Then serve `build/addon-repo/` over HTTP and add `http://<host>:<port>/repo.json` in
Jump's Add-ons page, or upload the generated ZIP/APK to GitHub Releases and point
`ADDON_BASE_URL` at the release download URL when running the script.
