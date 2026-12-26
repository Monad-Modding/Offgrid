plugins {
    id("offgrid.loader")
    id("net.fabricmc.fabric-loom-remap")
}

dependencies {
    minecraft("com.mojang:minecraft:$mcVersion")
    mappings(loom.layered {
        officialMojangMappings()
        parchment("org.parchmentmc.data:parchment-$mcVersion:${versioned("parchment")}@zip")
    })
    modImplementation("net.fabricmc:fabric-loader:${setting("fabric.loader")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${versioned("fabric_api")}")
    implementation("folk.sisby:kaleido-config:${setting("kaleido")}")
    include("folk.sisby:kaleido-config:${setting("kaleido")}")
    integration("clutternomore")?.let { modCompileOnly("maven.modrinth:clutternomore:$it") { isTransitive = false } }
    integration("snowrealmagic")?.let { modCompileOnly("maven.modrinth:snow-real-magic:$it") { isTransitive = false } }
    integration("kiwi")?.let { modCompileOnly("maven.modrinth:kiwi:$it") { isTransitive = false } }
    integration("sodium")?.let { modCompileOnly("maven.modrinth:sodium:$it") { isTransitive = false } }
    integration("resourcefullib")?.let { modCompileOnly("maven.modrinth:resourceful-lib:$it") { isTransitive = false } }
    integration("lithium")?.let { modCompileOnly("maven.modrinth:lithium:$it") { isTransitive = false } }
    integration("fastitemframes")?.let { modCompileOnly("maven.modrinth:fast-item-frames:$it") { isTransitive = false } }
    integration("jade")?.let { modCompileOnly("maven.modrinth:jade:$it") { isTransitive = false } }
    integration("starlight")?.let { modCompileOnly("maven.modrinth:starlight:$it") { isTransitive = false } }
    integration("scalablelux")?.let { modCompileOnly("maven.modrinth:scalablelux:$it") { isTransitive = false } }
    integration("moonrise")?.let { modCompileOnly("maven.modrinth:moonrise-opt:$it") { isTransitive = false } }
    integration("iris")?.let { modCompileOnly("maven.modrinth:iris:$it") { isTransitive = false } }
    integration("connectiblechains")?.let { modCompileOnly("maven.modrinth:reconnectible-chains:$it") { isTransitive = false } }
    integration("immersiveportals", "fabric")?.let { if (mcAtLeast("1.21")) modCompileOnly("maven.modrinth:immersiveportals:$it") { isTransitive = false } else modCompileOnly(nestedJars("maven.modrinth:immersiveportals:$it", "imm_ptl_core-*.jar")) }
    integration("create")?.let { modCompileOnly("maven.modrinth:create-fabric:$it") { isTransitive = false } } ?: integration("create", "neoforge")?.let { compileOnly("maven.modrinth:create:$it") { isTransitive = false } }
    integration("flywheel")?.let { modCompileOnly("dev.engine-room.flywheel:flywheel-fabric-$mcVersion:$it") { isTransitive = false } } ?: integration("flywheel", "neoforge")?.let { compileOnly("dev.engine-room.flywheel:flywheel-neoforge-$mcVersion:$it") { isTransitive = false } }
    integration("sable")?.let { modCompileOnly("dev.ryanhcode.sable:sable-fabric-$mcVersion:$it") { isTransitive = false } }
    integration("sable_companion")?.let { compileOnly("dev.ryanhcode.sable-companion:sable-companion-common-$mcVersion:$it") { isTransitive = false } }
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
