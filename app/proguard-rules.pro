# kotlinx.serialization ships its own R8 rules for @Serializable classes and their serializers.
# Navigation finds routes by class, so keep the route classes and the API models whole as well,
# which costs a few hundred bytes and rules out a route that works in debug but not in release.
-keep @kotlinx.serialization.Serializable class com.dinesh.raindrop.ui.navigation.** { *; }
-keep @kotlinx.serialization.Serializable class com.dinesh.raindrop.data.model.** { *; }
-keep @kotlinx.serialization.Serializable class com.dinesh.raindrop.data.api.** { *; }
-keep @kotlinx.serialization.Serializable class com.dinesh.raindrop.data.cache.** { *; }

# Keep class and method names and line numbers in this test-stage release build, so a crash on a
# phone or in CI's emulator test reads plainly. R8 still shrinks and optimises everything.
# Remove -dontobfuscate before publishing, and keep the mapping file instead.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
