plugins {
    id("offgrid.common")
    id("net.fabricmc.fabric-loom-remap")
}

dependencies {
    minecraft("com.mojang:minecraft:$mcVersion")
    mappings(loom.layered {
        officialMojangMappings()
        parchment("org.parchmentmc.data:parchment-$mcVersion:${versioned("parchment")}@zip")
    })
    modCompileOnly("net.fabricmc:fabric-loader:${setting("fabric.loader")}")
    compileOnly("folk.sisby:kaleido-config:${setting("kaleido")}")
    integration("clutternomore", "fabric")?.let { modCompileOnly("maven.modrinth:clutternomore:$it") { isTransitive = false } }
    integration("sodium", "fabric")?.let { modCompileOnly("maven.modrinth:sodium:$it") { isTransitive = false } }
    integration("resourcefullib", "fabric")?.let { modCompileOnly("maven.modrinth:resourceful-lib:$it") { isTransitive = false } }
    integration("lithium", "fabric")?.let { modCompileOnly("maven.modrinth:lithium:$it") { isTransitive = false } }
    integration("fastitemframes", "fabric")?.let { modCompileOnly("maven.modrinth:fast-item-frames:$it") { isTransitive = false } }
    integration("jade", "fabric")?.let { modCompileOnly("maven.modrinth:jade:$it") { isTransitive = false } }
    integration("iris", "fabric")?.let { modCompileOnly("maven.modrinth:iris:$it") { isTransitive = false } }
    integration("moonrise", "fabric")?.let { modCompileOnly("maven.modrinth:moonrise-opt:$it") { isTransitive = false } }
    forgeIntegration("quark")?.let { compileOnly("maven.modrinth:quark:$it") { isTransitive = false } }
    forgeIntegration("zeta")?.let { compileOnly("maven.modrinth:zeta:$it") { isTransitive = false } }
    forgeIntegration("additionalplacements")?.let { compileOnly("maven.modrinth:additional-placements:$it") { isTransitive = false } }
    integration("connectiblechains", "fabric")?.let { modCompileOnly("maven.modrinth:reconnectible-chains:$it") { isTransitive = false } }
    integration("immersiveportals", "fabric")?.let { if (mcAtLeast("1.21")) modCompileOnly("maven.modrinth:immersiveportals:$it") { isTransitive = false } else modCompileOnly(nestedJars("maven.modrinth:immersiveportals:$it", "imm_ptl_core-*.jar")) }
    integration("create", "fabric")?.let { modCompileOnly("maven.modrinth:create-fabric:$it") { isTransitive = false } } ?: integration("create", "neoforge")?.let { compileOnly("maven.modrinth:create:$it") { isTransitive = false } }
    integration("flywheel", "fabric")?.let { modCompileOnly("dev.engine-room.flywheel:flywheel-fabric-$mcVersion:$it") { isTransitive = false } } ?: integration("flywheel", "neoforge")?.let { compileOnly("dev.engine-room.flywheel:flywheel-neoforge-$mcVersion:$it") { isTransitive = false } }
    integration("sable")?.let { compileOnly("dev.ryanhcode.sable:sable-common-$mcVersion:$it") { isTransitive = false } }
    integration("sable_companion")?.let { compileOnly("dev.ryanhcode.sable-companion:sable-companion-common-$mcVersion:$it") { isTransitive = false } }
}

loom {
    accessWidenerPath = accessWidener
}
