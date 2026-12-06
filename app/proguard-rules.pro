# kotlinx.serialization ships its own R8 rules for @Serializable classes and their serializers.
# Navigation finds routes by class, so keep the route classes and the API models whole as well,
# which costs a few hundred bytes and rules out a route that works in debug but not in release.
-keep @kotlinx.serialization.Serializable class com.dinesh.raindrop.ui.navigation.** { *; }
-keep @kotlinx.serialization.Serializable class com.dinesh.raindrop.data.model.** { *; }
