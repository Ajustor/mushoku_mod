plugins {
	id("net.fabricmc.fabric-loom") version "1.18.3"
}

version = "${property("mod_version")}+${property("minecraft_version")}"
group = property("maven_group").toString()

base {
	archivesName = property("archives_base_name").toString()
}

loom {
	splitEnvironmentSourceSets()

	mods {
		register("mushoku") {
			sourceSet(sourceSets["main"])
			sourceSet(sourceSets["client"])
		}
	}
}

// Tests client en jeu (./gradlew runClientGameTest) : ils ouvrent un monde, y placent les personnages
// et prennent des captures d'écran (run/screenshots) pour vérifier modèles et animations.
fabricApi {
	configureTests {
		createSourceSet = true
		modId = "mushoku-gametest"
		enableGameTests = false
		enableClientGameTests = true
		eula = true
	}
}

repositories {
	maven("https://maven.terraformersmc.com/releases/") { name = "TerraformersMC" }
	// Hearthborn, publié en local (./gradlew publishToMavenLocal dans ../Hearthborn) tant qu'il n'est pas en ligne.
	mavenLocal {
		content { includeGroup("com.ajustor.hearthborn") }
	}
	// Fantasy (Nucleoid) : les dimensions temporaires des donjons.
	exclusiveContent {
		forRepository { maven("https://maven.nucleoid.xyz/") { name = "Nucleoid" } }
		filter { includeGroup("xyz.nucleoid") }
	}
	// Create Fly (le portage Fabric de Create), pris sur Modrinth : seulement lui, rien d'autre de ce dépôt.
	exclusiveContent {
		forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
		filter { includeGroup("maven.modrinth") }
	}
}

dependencies {
	minecraft("com.mojang:minecraft:${property("minecraft_version")}")
	implementation("net.fabricmc:fabric-loader:${property("loader_version")}")
	implementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}")

	// Vosk : reconnaissance vocale hors ligne, côté client seulement. Embarqué dans le jar du mod
	// (jar-in-jar). JNA est déjà fourni par Minecraft : on ne l'embarque pas une deuxième fois.
	val vosk = "com.alphacephei:vosk:${property("vosk_version")}"
	"clientImplementation"(vosk) { exclude(group = "net.java.dev.jna") }
	include(vosk)

	// Fantasy : les donjons sont des dimensions créées puis effacées à la volée. Embarqué dans le jar du mod.
	val fantasy = "xyz.nucleoid:fantasy:${property("fantasy_version")}"
	implementation(fantasy)
	include(fantasy)

	// Mod Menu n'est pas requis : son entrée (client/config/ModMenuIntegration) n'est chargée que s'il est là.
	"clientCompileOnly"("com.terraformersmc:modmenu:${property("modmenu_version")}")

	// Hearthborn n'est pas requis : son plugin (compat/hearthborn) n'est appelé que s'il est là.
	compileOnly("com.ajustor.hearthborn:hearthborn:${property("hearthborn_version")}")
	"gametestCompileOnly"("com.ajustor.hearthborn:hearthborn:${property("hearthborn_version")}")
	// -PmushokuHearthborn : les tests en jeu se jouent avec Hearthborn installé (CompanionBondTest va plus loin).
	if (project.hasProperty("mushokuHearthborn")) {
		"gametestRuntimeOnly"("com.ajustor.hearthborn:hearthborn:${property("hearthborn_version")}")
	}

	// Create Fly n'est pas requis : le moteur de mana (compat/create) n'est enregistré que s'il est là.
	val create = "maven.modrinth:create-fly:${property("create_fly_version")}"
	compileOnly(create)
	"clientCompileOnly"(create)
	"gametestCompileOnly"(create)
	// -PmushokuCreate : les tests en jeu se jouent avec Create installé (ManaMotorTest va plus loin).
	if (project.hasProperty("mushokuCreate")) {
		"gametestRuntimeOnly"(create)
	}

	// -PmushokuSodium : les tests en jeu se jouent avec Sodium, qui remplace le rendu du terrain (passages, bascule de monde).
	if (project.hasProperty("mushokuSodium")) {
		"gametestRuntimeOnly"("maven.modrinth:sodium:${project.property("mushokuSodium").toString().ifEmpty { "mc26.3-0.9.4-fabric" }}")
	}

	testImplementation(platform("org.junit:junit-bom:5.13.4"))
	testImplementation("org.junit.jupiter:junit-jupiter")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

val minecraftCompat = property("minecraft_compat").toString()
tasks.processResources {
	val props = mapOf("version" to version.toString(), "minecraft" to minecraftCompat)
	inputs.properties(props)
	filesMatching("fabric.mod.json") { expand(props) }
}

tasks.withType<JavaCompile>().configureEach {
	options.release = 25
	options.encoding = "UTF-8"
}

java {
	withSourcesJar()
	sourceCompatibility = JavaVersion.VERSION_25
	targetCompatibility = JavaVersion.VERSION_25
}

// Les tests voient aussi le client, pour ses parties sans Minecraft (la reconnaissance des incantations).
sourceSets.test {
	compileClasspath += sourceSets["client"].output
	runtimeClasspath += sourceSets["client"].output
}

tasks.test {
	useJUnitPlatform()
	systemProperty("mushoku.resources", file("src/main/resources").absolutePath)
	testLogging {
		events("failed")
		exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
	}
}
