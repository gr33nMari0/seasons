// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
description = "Seasons integrations: maps, Discord, PlaceholderAPI, LuckPerms, each enabled only when present"

base.archivesName = "seasons-integrations"

dependencies {
    implementation(project(":core"))
    compileOnly(libs.bluemap.api)
    compileOnly(libs.placeholderapi) { isTransitive = false }
    compileOnly(libs.luckperms.api)
    compileOnly(libs.squaremap.api)
    compileOnly(libs.pl3xmap) { isTransitive = false }
    // PlaceholderAPI's expansion is a Bukkit class.
    compileOnly(libs.paper.api)
    testImplementation(libs.slf4j.api)
    testImplementation(libs.bluemap.api)
    testImplementation(libs.squaremap.api)
    testImplementation(libs.luckperms.api)
}
