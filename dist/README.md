# Setup APK download

`matcher.apk` is the phone setup app (v1.5). GitHub's API here only accepts
text files, so the APK is stored base64-encoded as `matcher.apk.b64`.

## Easiest: one-click download page

Open the download page and tap the button - it rebuilds the real
`matcher.apk` in your browser:

https://htmlpreview.github.io/?https://raw.githubusercontent.com/mohittt-vermaa/airtel-extreme-launcher/main/dist/download.html

## Manual decode

```bash
base64 -d matcher.apk.b64 > matcher.apk
sha256sum matcher.apk
# 12a8e82625ab557b44505d3a11825ee3a41f8460fd5fe6ee6df452b149bb6bda
```

APK size: 45825 bytes. SHA-256: `12a8e82625ab557b44505d3a11825ee3a41f8460fd5fe6ee6df452b149bb6bda`
