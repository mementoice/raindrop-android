# Test signing key

`test.keystore` signs the debug and release APKs that CI builds, so every build carries the same
key and installs over the one before it. Without it, each CI run makes a fresh debug key, and
Android refuses to install a build over one signed with a different key.

It is a throwaway key for testing, with a public password (`android`), the same as Android's own
debug key. **Never publish an app signed with it.** For the Play Store or any public release,
create a real upload key, keep it out of this repository, and pass it to the build from CI secrets.
