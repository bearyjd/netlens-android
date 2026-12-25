# NetLens website

Two static pages with no trackers, cookies, frameworks or outside requests.

```bash
python3 site/build.py            # writes build/site
python3 -m http.server -d build/site 8000
```

- `index.html` and `style.css` are written by hand. Colours and fonts follow the app.
- `privacy.html` is generated from `docs/PRIVACY_POLICY.md`, and the pictures are copied from
  `fastlane/metadata/android/en-US/images`. Change those originals, not the built files.
- The site's address is `BASE` in `build.py`.
- When a tool, a Pro feature or an outside service changes, update `index.html` too. It must agree
  with the README and the privacy policy.
