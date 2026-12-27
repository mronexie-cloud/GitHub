pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "Gomoku"
include(":app", ":xiangqi", ":sanguo", ":mahjong", ":chat", ":downloader", ":music", ":travel", ":wallet", ":deathclock", ":crosspay", ":video", ":english", ":stickfight", ":trader", ":trader3d", ":traderidle", ":earbuds", ":subs", ":pdfeditor", ":grammar", ":thinking", ":apkmanager")
