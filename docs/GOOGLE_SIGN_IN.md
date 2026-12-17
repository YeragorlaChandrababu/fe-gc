# Google sign-in and repeatable debug APKs

The account picker is not proof of authentication. The app must receive a Google ID token, exchange it for a Firebase session, and then load the cricket profile independently.

## Verify the installed build
1. In Account, choose Google sign-in help and use the separate Copy SHA-1 and Copy SHA-256 buttons. Paste the values directly into Firebase. SHA-1 must have 20 two-digit groups (59 characters with separators); SHA-256 must have 32 groups (95 characters). Alternatively use the signing report from the exact APK's Android CI artifact.
2. Open Firebase Console > Project settings > Your apps. Select the Android app with package `com.fegc.gullycricket`. Register the exact signing certificate fingerprints.
3. In Authentication > Sign-in method, ensure Google is enabled and its support email is configured.
4. Download a fresh google-services.json and replace the GitHub Actions secret FIREBASE_GOOGLE_SERVICES_JSON. For local builds use app/google-services.json (not committed).
5. Rebuild with the same signing key and retry. Check the inline error if the account picker closes without signing in.

## Stable development signing (optional, free)
GitHub-hosted runners may generate a fresh debug keystore for each run. For repeatable APK upgrades and OAuth configuration, use a developer-controlled persistent debug keystore. Prefer the original key used for existing installations, if available. On your trusted machine, the standard debug keystore is typically ~/.android/debug.keystore (Windows: %USERPROFILE%\.android\debug.keystore). The optional workflow expects the standard debug alias androiddebugkey and debug store/key password android.

In PowerShell, copy its base64 encoding to your clipboard:
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\.android\debug.keystore")) | Set-Clipboard
```
Set the repository's Actions secret ANDROID_DEBUG_KEYSTORE_BASE64 to that value, then clear the clipboard. Never commit or share keystore contents or base64 in chat. Keep an offline backup of the key. This is for development only, not production distribution.

Without the optional secret, signing remains unchanged and fingerprints can vary. Changing the signer of an installed APK prevents in-place updates. Do not uninstall an existing app just to fix Google login; first preserve local data. No Firebase billing upgrade is necessary.
