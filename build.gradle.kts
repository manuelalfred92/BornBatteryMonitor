// Wurzel-Skript: haelt die Plugin-Versionen zentral, aktiviert wird nichts.
// Die Versionen sind bewusst dieselben wie in den anderen Apps dieses
// Workspaces (kreuzwort-app, notizen-app): sie liegen bereits im
// Gradle-Cache unter _tools\gradle-cache und haben dort funktioniert.
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
}
