# ProGuard / R8 rules for Performance Calendar release builds.
# AndroidX, Compose, Coroutines, and kotlinx-datetime ship their own consumer rules.
# SQLite access uses explicit SQL queries with zero reflection.

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
