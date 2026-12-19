import com.github.gradle.node.npm.task.NpmTask
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

plugins {
	kotlin("jvm") version "2.4.21"
	kotlin("plugin.spring") version "2.4.21"
	id("org.springframework.boot") version "4.2.0"
	id("io.spring.dependency-management") version "1.1.7"
	kotlin("plugin.jpa") version "2.4.21"
	id("org.openapi.generator") version "7.28.0"
	id("com.github.node-gradle.node") version "7.1.0"
}

group = "org.wirca"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(25)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-web")
	implementation("org.springframework.boot:spring-boot-starter-thymeleaf")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.springframework.boot:spring-boot-starter-mail")
	// Swagger UI for openapi.yaml, shown only in the dev and acceptance profiles
	implementation("org.webjars:swagger-ui:5.36.0")
	implementation("org.webjars:webjars-locator-lite")
	implementation("org.flywaydb:flyway-core")
	implementation("org.hibernate.validator:hibernate-validator")
	implementation("org.jetbrains.kotlin:kotlin-reflect")
	runtimeOnly("org.flywaydb:flyway-database-postgresql")
	runtimeOnly("org.postgresql:postgresql")
	testImplementation("com.h2database:h2")
	testImplementation("org.springframework.boot:spring-boot-starter-test")
	testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")

	developmentOnly("org.springframework.boot:spring-boot-devtools")
	implementation(kotlin("stdlib"))
}

// The JSON API is defined by hand in openapi.yaml; the controller interfaces and models are generated from it.
val openApiSpec = layout.projectDirectory.file("src/main/resources/openapi/openapi.yaml")
val openApiOutput = layout.buildDirectory.dir("generated/openapi")
val frontendOutput = layout.buildDirectory.dir("generated/frontend")

openApiGenerate {
	generatorName = "kotlin-spring"
	inputSpec = openApiSpec
	outputDir = openApiOutput
	apiPackage = "org.wirca.arca.api"
	modelPackage = "org.wirca.arca.api.model"
	// These have their own classes, which the spec describes.
	schemaMappings = mapOf(
		"ClassificationDimension" to "org.wirca.arca.classification.ClassificationDimensionId",
		"CauseStatus" to "org.wirca.arca.cause.StatusOfCause",
		"CorrectionStatus" to "org.wirca.arca.cause.StatusOfCorrection",
		"ClassificationRelationMapData" to "org.wirca.arca.classification.ClassificationRelationMapData",
		"ClassificationTableData" to "org.wirca.arca.classification.ClassificationTableData",
	) + listOf(
		// The event stream publishes these as maps. The browser uses their types.
		"CaseChange", "CauseAdded", "CauseRenamed", "CauseMoved", "CauseDeleted", "CauseLikesChanged",
		"CauseClassified", "CorrectionAdded", "RelationAdded", "RelationDeleted",
		"ClassificationAdded", "ClassificationChanged", "ClassificationDeleted",
		// Parts of ClassificationRelationMapData
		"RelationMap", "RelationData", "DiagramClassification", "DiagramCause", "DiagramNeighbour",
		// A part of ClassificationTableData
		"ClassificationTableCell",
	).associateWith { "kotlin.Any" }
	globalProperties = mapOf("apis" to "", "models" to "", "supportingFiles" to "false", "modelDocs" to "false", "apiDocs" to "false")
	configOptions = mapOf(
		"interfaceOnly" to "true",
		"skipDefaultInterface" to "true",
		"useSpringBoot4" to "true",
		"useTags" to "true",
		"useResponseEntity" to "false",
		"documentationProvider" to "none",
		"annotationLibrary" to "none",
		"useBeanValidation" to "true",
		"enumPropertyNaming" to "original",
		"requestMappingMode" to "api_interface",
	)
}

sourceSets {
	main {
		kotlin.srcDir(openApiOutput.map { it.dir("src/main/kotlin") })
		resources.srcDir(files(frontendOutput).builtBy("buildFrontend"))
	}
}

// The React pages in frontend/. The Node plugin downloads Node itself, so it does not have to be installed.
node {
	download = true
	// Node 26 needs libatomic, which the Java image of the Dockerfile does not have
	version = "24.24.0"
	npmInstallCommand = "ci"
	nodeProjectDir = layout.projectDirectory.dir("frontend")
}

val generateFrontendTypes by tasks.registering(GenerateTask::class) {
	description = "Generates the TypeScript types of the JSON API."
	generatorName = "typescript-fetch"
	inputSpec = openApiSpec
	outputDir = layout.projectDirectory.dir("frontend/src/api")
	// This generator writes all models into an index.ts, which it counts as a supporting file
	globalProperties = mapOf("models" to "", "supportingFiles" to "index.ts", "modelDocs" to "false")
	configOptions = mapOf("withoutRuntimeChecks" to "true", "stringEnums" to "false", "enumPropertyNaming" to "original")
}

fun NpmTask.usesFrontendSources() {
	dependsOn(tasks.npmInstall, generateFrontendTypes)
	inputs.dir("frontend/src")
	inputs.files("frontend/package-lock.json", "frontend/tsconfig.json", "frontend/vite.config.ts")
}

val buildFrontend by tasks.registering(NpmTask::class) {
	description = "Builds the React pages into the resources of the application."
	usesFrontendSources()
	args = listOf("run", "build")
	outputs.dir(frontendOutput)
}

val checkFrontend by tasks.registering(NpmTask::class) {
	description = "Checks the types and runs the tests of the React pages."
	group = "verification"
	usesFrontendSources()
	inputs.dir("src/main/resources/templates")
	inputs.files("src/main/resources/messages.properties", "src/main/resources/messages_fi.properties")
	args = listOf("run", "check")
	outputs.upToDateWhen { true }
}

tasks.check {
	dependsOn(checkFrontend)
}

tasks.named("compileKotlin") {
	dependsOn("openApiGenerate")
}

kotlin {
	compilerOptions {
		freeCompilerArgs.add("-Xjsr305=strict")
	}
}

tasks.withType<Test> {
	useJUnitPlatform()
}
