# Test signing key

`test.keystore` signs debug builds, and release builds made without the private release key
(pull requests and local builds). It is a throwaway key with a public password (`android`), the
same as Android's own debug key, so **never** ship an APK signed with it.

Builds of `main` are signed with the private release key, which lives only in GitHub Actions
secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`) and never in this repository.
See "Updates" in the main README.
