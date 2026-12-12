import mezz.jei.gradle.dependencyInfo
import mezz.jei.gradle.mezzConfigDependency
import mezz.jei.gradle.mezzConfigGuiDependency
import mezz.jei.gradle.mezzConfigGuiRuntimeDependency
import mezz.jei.gradle.UnpackArchives
import mezz.jei.gradle.gradleProperty
import mezz.jei.gradle.isolatedProjectDirectory
import mezz.jei.gradle.optionalGradleProperty
import net.fabricmc.loom.task.ManifestModificationAction
import net.fabricmc.loom.task.service.JarManifestService
import org.gradle.api.publish.maven.internal.publication.MavenPublicationInternal
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import java.time.Duration

plugins {
    java
    idea
    `maven-publish`
    id("net.fabricmc.fabric-loom")
    id("net.mezzdev.modshade")
    id("me.modmuss50.mod-publish-plugin")
}

val mezzConfigApiDependency = mezzConfigDependency("config-api")
val mezzConfigGuiApiDependency = mezzConfigGuiDependency("config-gui-api")
val mezzConfigGuiFabricRuntime = mezzConfigGuiRuntimeDependency("fabric")

// gradle.properties
val curseHomepageUrl = gradleProperty("curseHomepageUrl")
val curseProjectId = gradleProperty("curseProjectId")
val fabricApiVersion = gradleProperty("fabricApiVersion")
val fabricLoaderVersion = gradleProperty("fabricLoaderVersion")
val minecraftVersionRangeStart = gradleProperty("minecraftVersionRangeStart")
val minecraftVersion = gradleProperty("minecraftVersion")
val modId = gradleProperty("modId")
val modGroup = gradleProperty("modGroup")
val modJavaVersion = gradleProperty("modJavaVersion")
val modrinthId = gradleProperty("modrinthId")
val mezzConfigCurseForgeProjectSlug = gradleProperty("mezzConfigCurseForgeProjectSlug")
val mezzConfigModrinthProjectId = gradleProperty("mezzConfigModrinthProjectId")
val mezzConfigGuiCurseForgeProjectSlug = gradleProperty("mezzConfigGuiCurseForgeProjectSlug")
val mezzConfigGuiModrinthProjectId = gradleProperty("mezzConfigGuiModrinthProjectId")
val luceneVersion = gradleProperty("luceneVersion")
val amecsDependency = "de.siphalor.amecs.amecs-key-modifiers:amecs-key-modifiers-mc26.4.0:1.0.3"
val amecsKeyMappingMatchersDependency = "de.siphalor.amecs.amecs-key-mapping-matchers:amecs-key-mapping-matchers-mc26.4.0:1.0.0"

repositories {
    maven("https://maven.siphalor.de/") {
        content {
            includeGroup("de.siphalor.amecs.amecs-key-modifiers")
            includeGroup("de.siphalor.amecs.amecs-key-mapping-matchers")
        }
    }
}

// set by ORG_GRADLE_PROJECT_modrinthToken in Jenkinsfile
val modrinthToken = optionalGradleProperty("modrinthToken")
// set by ORG_GRADLE_PROJECT_curseforgeApikey in Jenkinsfile
val curseforgeApikey = optionalGradleProperty("curseforgeApikey")

val baseArchivesName = "${modId}-${minecraftVersion}-fabric"
val apiArchivesName = "${modId}-${minecraftVersion}-fabric-api"
base {
    archivesName.set(baseArchivesName)
}

val dependencyProjectPaths = listOf(":Common", ":Library", ":Gui")
val commonProjectDirectory = isolatedProjectDirectory(":Common")
val debugProjectDirectory = isolatedProjectDirectory(":Debug")

val commonClientTestFixturesSource = commonProjectDirectory.dir("src/clientTestFixtures/java")
val clientGameTestRunDirectory = layout.buildDirectory.dir("run/clientGameTest")
val clientGameTestWithoutAmecsRunDirectory = layout.buildDirectory.dir("run/clientGameTestWithoutAmecs")

val apiSourceSet = sourceSets.create("api") {
    resources.setSrcDirs(emptyList<String>())
    output.setResourcesDir(layout.buildDirectory.dir("classes/java/api"))
}
val debugSourceSet = sourceSets.create("debug") {
    java.srcDir(debugProjectDirectory.dir("src/main/java"))
    resources.srcDir(debugProjectDirectory.dir("src/main/resources"))
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += output + compileClasspath
}

afterEvaluate {
    configurations.named(apiSourceSet.compileClasspathConfigurationName) {
        extendsFrom(configurations.getByName("minecraftNamedCompile"))
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(modJavaVersion))
    }
    withSourcesJar()
}

val changelogHtml = configurations.create("changelogHtml") {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named<Usage>("changelogHtml"))
    }
}

val changelogMarkdown = configurations.create("changelogMarkdown") {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named<Usage>("changelogMarkdown"))
    }
}

val dependencyClasses = configurations.create("dependencyClasses") {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.CLASSES))
    }
}

val dependencyResources = configurations.create("dependencyResources") {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.RESOURCES))
    }
}

val dependencySources = configurations.create("dependencySources") {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.DOCUMENTATION))
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(DocsType.DOCS_TYPE_ATTRIBUTE, objects.named(DocsType.SOURCES))
    }
}

fun Configuration.singleFileContents(): Provider<String> =
    incoming
        .files
        .elements
        .map { elements -> elements.single() }
        .map { it.asFile.readText() }

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    javaToolchains {
        compilerFor {
            languageVersion.set(JavaLanguageVersion.of(modJavaVersion))
        }
    }
}

dependencies {
    compileOnly(amecsDependency) { isTransitive = false }
    compileOnly(amecsKeyMappingMatchersDependency) { isTransitive = false }
    compileOnly(mezzConfigApiDependency)
    runtimeOnly(mezzConfigDependency("fabric"))
    compileOnly(mezzConfigGuiApiDependency)
    mezzConfigGuiFabricRuntime?.let { add("localRuntime", it) }
    minecraft("com.mojang:minecraft:${minecraftVersion}")
    implementation("net.fabricmc:fabric-loader:${fabricLoaderVersion}")
    implementation("net.fabricmc.fabric-api:fabric-api:${fabricApiVersion}")
    implementation(apiSourceSet.output)
    implementation(project(path = ":Common", configuration = "apiClassesElements"))
    add(apiSourceSet.implementationConfigurationName, "net.fabricmc:fabric-loader:${fabricLoaderVersion}")
    add(apiSourceSet.implementationConfigurationName, "net.fabricmc.fabric-api:fabric-api:${fabricApiVersion}")
    add(apiSourceSet.implementationConfigurationName, "org.jetbrains:annotations:26.1.0")
    add(apiSourceSet.implementationConfigurationName, project(path = ":Common", configuration = "apiClassesElements"))
    dependencyProjectPaths.forEach {
        implementation(project(it))
        dependencyClasses(project(it)) {
            isTransitive = false
        }
        dependencyResources(project(it)) {
            isTransitive = false
        }
        dependencySources(project(it)) {
            isTransitive = false
        }
    }
    dependencyClasses(project(path = ":Common", configuration = "apiClassesElements")) {
        isTransitive = false
    }
    dependencySources(project(path = ":Common", configuration = "apiSourcesElements")) {
        isTransitive = false
    }
    modShadeImplementation("org.apache.lucene:lucene-core:${luceneVersion}") {
        isTransitive = false
    }
    changelogHtml(project(":Changelog"))
    changelogMarkdown(project(":Changelog"))
}

fabricApi {
    configureTests {
        createSourceSet = true
        modId = "${modId}-test"
        enableGameTests = true
        enableClientGameTests = true
        eula = true
    }
}

// Fabric selects client GameTests by mod id. Input tests run against both key mapping backends.
val gametestInputSourceSet = sourceSets.create("gametestInput")
val gametestWithoutAmecsSourceSet = sourceSets.create("gametestWithoutAmecs") {
    runtimeClasspath += sourceSets.named("gametest").get().runtimeClasspath.filter {
        !it.name.startsWith("amecs-key-modifiers-") && !it.name.startsWith("amecs-key-mapping-matchers-")
    }
}

dependencies {
    "gametestRuntimeOnly"(gametestInputSourceSet.output)
    "gametestCompileOnly"(amecsDependency) { isTransitive = false }
    if (!providers.gradleProperty("amecsTestJar").isPresent) {
        "gametestRuntimeOnly"(amecsDependency) { isTransitive = false }
    }
    "gametestRuntimeOnly"(amecsKeyMappingMatchersDependency) { isTransitive = false }
    "gametestImplementation"(testFixtures(project(":Common")))
    "gametestCompileOnly"(mezzConfigGuiDependency("fabric"))
    mezzConfigGuiFabricRuntime?.let { "gametestRuntimeOnly"(it) }
}

// Run with -PamecsTestJar=/path/to/amecs.jar to test the optional AMECS integration.
val amecsTestJar = providers.gradleProperty("amecsTestJar")
// Supply a local AMECS build for the target Minecraft version, or set -PamecsRuntimeJar=/path/to/amecs.jar.
val amecsRuntimeJar = file(providers.gradleProperty("amecsRuntimeJar")
    .getOrElse("run/amecs/amecs-key-modifiers-${minecraftVersion}.jar"))
tasks.named<JavaExec>("runClientGameTest") {
    if (amecsTestJar.isPresent) {
        jvmArgs("-Dfabric.addMods=${file(amecsTestJar.get()).absolutePath}")
    }
}

loom {
    mods {
        create("jei") {
            sourceSet(sourceSets.main.get())
            sourceSet(apiSourceSet)
        }
    }

    runs {
        // loom 1.11 runDir takes a directory relative to the root directory
        val loomRunDir = File("run")

        named("client") {
            client()
            displayName.set("Fabric Client")
            generateRunConfig.set(true)
            runDirectory.set(loomRunDir.resolve("client"))
            jvmArguments.addAll(
                "-Dfabric.log.level=info"
            )
        }
        create("clientWithAmecs") {
            client()
            displayName.set("Fabric Client With AMECS")
            generateRunConfig.set(true)
            runDirectory.set(loomRunDir.resolve("clientWithAmecs"))
            jvmArguments.addAll(
                "-Dfabric.log.level=info",
                "-Dfabric.addMods=${amecsRuntimeJar.absolutePath}"
            )
            task {
                inputs.file(amecsRuntimeJar).withPropertyName("amecsRuntimeJar")
            }
        }
        named("server") {
            server()
            displayName.set("Fabric Server")
            generateRunConfig.set(true)
            runDirectory.set(loomRunDir.resolve("server"))
            jvmArguments.addAll(
                "-Dfabric.log.level=info"
            )
        }
        create("client debug") {
            client()
            displayName.set("Fabric Client Debug")
            generateRunConfig.set(true)
            runDirectory.set(loomRunDir.resolve("client"))
            jvmArguments.addAll(
                "-Dfabric.log.level=debug"
            )
        }
        create("server debug") {
            server()
            displayName.set("Fabric Server Debug")
            generateRunConfig.set(true)
            runDirectory.set(loomRunDir.resolve("server"))
            jvmArguments.addAll(
                "-Dfabric.log.level=debug"
            )
        }
        named("gameTest") {
            val gameTestJunitReportFile = layout.buildDirectory.file("test-results/gameTest/TEST-fabric-game-tests.xml")
            systemProperties.put("fabric-api.gametest.report-file", gameTestJunitReportFile.get().asFile.absolutePath)
        }
        named("clientGameTest") {
            programArguments.add("--offlineDeveloperMode")
            environmentVars.put("SDL_MAC_BACKGROUND_APP", "1")
            environmentVars.put("SDL_WINDOW_ACTIVATE_WHEN_SHOWN", "0")
            environmentVars.put("SDL_WINDOW_ACTIVATE_WHEN_RAISED", "0")
            systemProperties.put("fabric.client.gametest.modid", "${modId}-test,${modId}-test-input")
        }
        create("clientGameTestWithoutAmecs") {
            inherit(named("clientGameTest").get())
            displayName.set("Fabric Client GameTest Without AMECS")
            sourceSet.set(gametestWithoutAmecsSourceSet.name)
            runDirectory.set(clientGameTestWithoutAmecsRunDirectory.get().asFile)
            systemProperties.put("fabric.client.gametest.modid", "${modId}-test-input")
            systemProperties.put("jei.test.variant", "without-amecs")
        }
    }

    accessWidenerPath.set(file("src/main/resources/jei.accesswidener"))
}

sourceSets {
    named("main") {
        resources.srcDir(dependencyResources)
    }
    named("gametest") {
        java.srcDir(commonClientTestFixturesSource)
    }
}

tasks.named("runClientGameTestWithoutAmecs") {
    dependsOn(sourceSets.named("gametest").get().classesTaskName)
}

tasks.named<Delete>("deleteGameTestRunDir") {
    // Extend Loom's cleanup from clientGameTest to clientGameTestWithoutAmecs so retained overlay settings
    // cannot hide the bookmark panel during tests.
    delete(clientGameTestWithoutAmecsRunDirectory)
}

fun registerWriteClientGameTestOptionsTask(name: String, runDirectory: Provider<Directory>) =
    tasks.register<Copy>(name) {
        from(layout.projectDirectory.file("src/gametest/templates/options.txt"))
        into(runDirectory)
        mustRunAfter("deleteGameTestRunDir")
    }

val writeClientGameTestOptions = registerWriteClientGameTestOptionsTask(
    "writeClientGameTestOptions",
    clientGameTestRunDirectory
)
val writeClientGameTestWithoutAmecsOptions = registerWriteClientGameTestOptionsTask(
    "writeClientGameTestWithoutAmecsOptions",
    clientGameTestWithoutAmecsRunDirectory
)

// A retained workspace must only report cases that ran in the current invocation of each variant.
val clientReports = fileTree(layout.buildDirectory.dir("test-results"))
val cleanClientGameTestReports = tasks.register<Delete>("cleanClientGameTestReports") {
    delete(clientReports.matching {
        include("fabric-client-*/TEST-*.xml")
        exclude("fabric-client-*-without-amecs/**")
    })
}
val cleanClientGameTestWithoutAmecsReports = tasks.register<Delete>("cleanClientGameTestWithoutAmecsReports") {
    delete(clientReports.matching { include("fabric-client-*-without-amecs/TEST-*.xml") })
}

tasks.named("runClientGameTest") {
    timeout.set(Duration.ofMinutes(10))
    dependsOn(writeClientGameTestOptions, cleanClientGameTestReports)
}

tasks.named("runClientGameTestWithoutAmecs") {
    timeout.set(Duration.ofMinutes(10))
    dependsOn(writeClientGameTestWithoutAmecsOptions, cleanClientGameTestWithoutAmecsReports)
}

val debugClassesTask = tasks.named(debugSourceSet.classesTaskName)
val debugModPath = layout.buildDirectory.dir("resources/${debugSourceSet.name}").get().asFile.absolutePath
val debugRunTasks = setOf("runClient", "runServer", "runClientDebug", "runServerDebug")
tasks.matching { it.name in debugRunTasks }.configureEach {
    dependsOn(debugClassesTask)
    if (this is org.gradle.api.tasks.JavaExec) {
        classpath(debugSourceSet.output)
        jvmArgs("-Dfabric.addMods=$debugModPath")
    }
}

tasks.jar {
    from(sourceSets.main.get().output)
    from(apiSourceSet.output)
    from(dependencyClasses)
    from(dependencyResources)
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.processResources {
    from(dependencyResources)
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

val unpackDependencySources = tasks.register<UnpackArchives>("unpackDependencySources") {
    archives.from(dependencySources)
    excludedPatterns.add("META-INF/MANIFEST.MF")
    outputDirectory.set(layout.buildDirectory.dir("generated/dependencySources"))
}

tasks.named<Jar>("sourcesJar") {
    from(sourceSets.main.get().allJava)
    from(apiSourceSet.allSource)
    from(unpackDependencySources)
    exclude("**/Readme.md")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    archiveClassifier.set("sources")
}

val shadedJar = modShade.shadeJar()
apply(from = "../gradle/verify-jar-bytecode.gradle")
val shadedSourcesJar = modShade.shadeSourcesJar()

val apiJarTask = tasks.register<Jar>("apiJar") {
    archiveBaseName.set(apiArchivesName)
    from(apiSourceSet.output)
    manifest {
        attributes["Implementation-Title"] = "jar"
        attributes["Fabric-Loom-Remap"] = true
    }
    val manifestService = JarManifestService.get(project)
    doLast(ManifestModificationAction(
        manifestService,
        "official",
        providers.provider { loom.areEnvironmentSourceSetsSplit() },
        providers.provider { emptyList() }
    ))
    usesService(manifestService)
}

configurations.create("apiJarElements") {
    isCanBeConsumed = true
    isCanBeResolved = false
    outgoing.artifact(apiJarTask)
}

val apiSourcesJarTask = tasks.register<Jar>("apiSourcesJar") {
    archiveBaseName.set(apiArchivesName)
    archiveClassifier.set("sources")
    from(apiSourceSet.allSource)
    manifest {
        attributes["Implementation-Title"] = "sourcesJar"
        attributes["Fabric-Loom-Remap"] = true
    }
}

publishMods {
    file.set(shadedJar.flatMap { it.archiveFile })
    changelog.set(provider { file("../Changelog/changelog.md").readText() })
    type = BETA
    modLoaders.add("fabric")
    displayName.set("${project.version} for Fabric $minecraftVersion")
    version.set(project.version.toString())

    curseforge {
        projectId = curseProjectId
        projectSlug = curseHomepageUrl.substringAfterLast("/")
        accessToken.set(curseforgeApikey ?: "0")
        requires(mezzConfigCurseForgeProjectSlug)
        optional(mezzConfigGuiCurseForgeProjectSlug)
        changelog.set(changelogHtml.singleFileContents())
        changelogType = "html"
        minecraftVersionRange {
            start = minecraftVersionRangeStart
            end = minecraftVersion
        }
        javaVersions.add(JavaVersion.toVersion(modJavaVersion))
        client = true
        server = true
        dryRun = curseforgeApikey == null
    }

    modrinth {
        projectId = modrinthId
        accessToken = modrinthToken
        requires(mezzConfigModrinthProjectId)
        optional(mezzConfigGuiModrinthProjectId)
        changelog.set(changelogMarkdown.singleFileContents())
        minecraftVersionRange {
            start = minecraftVersionRangeStart
            end = minecraftVersion
        }
        dryRun = modrinthToken == null
    }
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    include("mezz/jei/test/**")
    exclude("mezz/jei/test/lib/**")
    outputs.upToDateWhen { false }
    testLogging {
        events = setOf(TestLogEvent.FAILED)
        exceptionFormat = TestExceptionFormat.FULL
    }
}

tasks.assemble {
    dependsOn(tasks.named("sourcesJar"), apiJarTask, apiSourcesJarTask)
}

publishing {
    publications {
        register<MavenPublication>("fabricApi") {
            // Project dependencies should resolve to the main publication's coordinates.
            (this as MavenPublicationInternal).isAlias = true
            artifactId = apiArchivesName
            @Suppress("UnstableApiUsage")
            loom.disableDeprecatedPomGeneration(this)
            artifact(apiJarTask)
            artifact(apiSourcesJarTask)

            val dependencyInfos = listOf("common-api").map {
                mapOf(
                    "groupId" to modGroup,
                    "artifactId" to "${modId}-${minecraftVersion}-$it",
                    "version" to project.version
                )
            }

            pom.withXml {
                val dependenciesNode = asNode().appendNode("dependencies")
                dependencyInfos.forEach {
                    val dependencyNode = dependenciesNode.appendNode("dependency")
                    it.forEach { (key, value) ->
                        dependencyNode.appendNode(key, value)
                    }
                }
            }
        }
        register<MavenPublication>("fabricJar") {
            artifactId = baseArchivesName
            from(components["java"])

            mezzConfigGuiFabricRuntime?.let { guiDependency ->
                val guiDependencyInfo = dependencyInfo(guiDependency) + ("optional" to "true")
                pom.withXml {
                    val dependenciesNode =
                        (asNode().get("dependencies") as groovy.util.NodeList).first() as groovy.util.Node
                    val dependencyNode = dependenciesNode.appendNode("dependency")
                    guiDependencyInfo.forEach { (key, value) ->
                        dependencyNode.appendNode(key, value)
                    }
                }
            }
        }
    }
    repositories {
        val deployDir = project.findProperty("DEPLOY_DIR")
        if (deployDir != null) {
            maven(deployDir)
        }
    }
}

idea {
    module {
        for (fileName in listOf("build", "run", "out", "logs")) {
            excludeDirs.add(file(fileName))
        }
    }
}
