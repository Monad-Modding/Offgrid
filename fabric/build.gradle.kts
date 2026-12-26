plugins {
    id("offgrid.loader")
    id("net.fabricmc.fabric-loom")
}

dependencies {
    minecraft("com.mojang:minecraft:$mcVersion")
    implementation("net.fabricmc:fabric-loader:${setting("fabric.loader")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${versioned("fabric_api")}")
    implementation("folk.sisby:kaleido-config:${setting("kaleido")}")
    include("folk.sisby:kaleido-config:${setting("kaleido")}")
    integration("clutternomore")?.let { compileOnly("maven.modrinth:clutternomore:$it") { isTransitive = false } }
    integration("snowrealmagic")?.let { compileOnly("maven.modrinth:snow-real-magic:$it") { isTransitive = false } }
    integration("kiwi")?.let { compileOnly("maven.modrinth:kiwi:$it") { isTransitive = false } }
    integration("sodium")?.let { compileOnly("net.caffeinemc:sodium-fabric:$it") { isTransitive = false } }
    integration("resourcefullib")?.let { compileOnly("maven.modrinth:resourceful-lib:$it") { isTransitive = false } }
    integration("lithium")?.let { compileOnly("maven.modrinth:lithium:$it") { isTransitive = false } }
    integration("fastitemframes")?.let { compileOnly("maven.modrinth:fast-item-frames:$it") { isTransitive = false } }
    integration("jade")?.let { compileOnly("maven.modrinth:jade:$it") { isTransitive = false } }
    integration("scalablelux")?.let { compileOnly("maven.modrinth:scalablelux:$it") { isTransitive = false } }
    integration("moonrise")?.let { compileOnly("maven.modrinth:moonrise-opt:$it") { isTransitive = false } }
    integration("iris")?.let { compileOnly("maven.modrinth:iris:$it") { isTransitive = false } }
    integration("connectiblechains")?.let { compileOnly("maven.modrinth:reconnectible-chains:$it") { isTransitive = false } }
}

loom {
    accessWidenerPath = accessWidener
    runs {
        register("data") {
            inherit(getByName("server"))
            displayName = "Data Generation"
            jvmArguments.addAll("-Dfabric-api.datagen", "-Dfabric-api.datagen.output-dir=${generatedResources.absolutePath}", "-Dfabric-api.datagen.modid=${mod("id")}")
            runDirectory = layout.projectDirectory.dir("build/datagen")
        }
    }
}

tasks.named<ProcessResources>("processResources") {
    from(accessWidener) {
        rename { "${mod("id")}.accesswidener" }
    }
}
