# What the shrinker cannot see for itself. The libraries bring rules of their own.

# Crash reports that people send have to be readable. The names go, and mapping.txt puts them back.
-keepattributes SourceFile,LineNumberTable

# kotlinx-datetime names it for time zones that a program makes up. Android has no such class, and Flashdance no such zones.
-dontwarn java.time.zone.ZoneRulesProvider
