# Security

Fixes are made for the latest release only.

To report a vulnerability, use **Report a vulnerability** on this repository's [Security page](https://github.com/Monokayser/nova-voice-assistant/security), which keeps the report private. Please don't open a public issue. Include the Nova version, your Android version and the steps to reproduce it.

## Check a download

Official releases come only from this repository's releases page, with SHA-256 checksums in `SHA256SUMS.txt`. Every official APK is signed with the certificate whose SHA-256 fingerprint is

```
154ec73403abb68a3c72f965450320a4e6ba3fcb2f7cb2196cf019738e9e076c
```

Check it with `apksigner verify --print-certs Nova-1.3.0.apk`.
