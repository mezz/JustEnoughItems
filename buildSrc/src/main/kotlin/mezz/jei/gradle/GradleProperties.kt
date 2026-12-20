package mezz.jei.gradle

import org.gradle.api.Project

fun Project.gradleProperty(name: String): String =
	providers.gradleProperty(name).get()

fun Project.optionalGradleProperty(name: String): String? =
	providers.gradleProperty(name).orNull

fun Project.addFabricMinecraftDependencies() {
	dependencies.add("minecraft", "com.mojang:minecraft:${gradleProperty("minecraftVersion")}")
	dependencies.add("implementation", "net.fabricmc:fabric-loader:${gradleProperty("fabricLoaderVersion")}")
	dependencies.add("compileOnly", "com.google.code.findbugs:jsr305:3.0.2")
}

fun Project.mezzConfigDependency(artifact: String): String =
	"${gradleProperty("configModGroup")}:${gradleProperty("configModId")}-${gradleProperty("mezzConfigMinecraftVersion")}-$artifact:${gradleProperty("mezzConfigVersion")}"

fun Project.mezzConfigGuiDependency(artifact: String): String =
	"${gradleProperty("configModGroup")}:${gradleProperty("configGuiModId")}-${mezzConfigGuiMinecraftVersion()}-$artifact:${gradleProperty("mezzConfigGuiVersion")}"

fun Project.mezzConfigGuiRuntimeDependency(artifact: String): String? =
	when (mezzConfigGuiMinecraftVersion()) {
		gradleProperty("minecraftVersion"), gradleProperty("minecraftVersionRangeStart") -> mezzConfigGuiDependency(artifact)
		else -> null
	}

private fun Project.mezzConfigGuiMinecraftVersion(): String =
	gradleProperty("mezzConfigGuiVersion").removePrefix("mc").substringBeforeLast('-')

fun dependencyInfo(notation: String): Map<String, String> {
	val (groupId, artifactId, version) = notation.split(":")
	return mapOf("groupId" to groupId, "artifactId" to artifactId, "version" to version)
}
