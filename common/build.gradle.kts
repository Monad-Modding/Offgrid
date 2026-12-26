plugins {
    id("offgrid.common")
    id("net.fabricmc.fabric-loom")
}

dependencies {
    minecraft("com.mojang:minecraft:$mcVersion")
    compileOnly("net.fabricmc:fabric-loader:${setting("fabric.loader")}")
    compileOnly("folk.sisby:kaleido-config:${setting("kaleido")}")
    integration("clutternomore", "fabric")?.let { compileOnly("maven.modrinth:clutternomore:$it") { isTransitive = false } }
    integration("sodium")?.let { compileOnly("net.caffeinemc:sodium-fabric:$it") { isTransitive = false } }
    integration("resourcefullib", "fabric")?.let { compileOnly("maven.modrinth:resourceful-lib:$it") { isTransitive = false } }
    integration("lithium", "fabric")?.let { compileOnly("maven.modrinth:lithium:$it") { isTransitive = false } }
    integration("fastitemframes", "fabric")?.let { compileOnly("maven.modrinth:fast-item-frames:$it") { isTransitive = false } }
    integration("jade", "fabric")?.let { compileOnly("maven.modrinth:jade:$it") { isTransitive = false } }
    integration("iris", "fabric")?.let { compileOnly("maven.modrinth:iris:$it") { isTransitive = false } }
    integration("moonrise", "fabric")?.let { compileOnly("maven.modrinth:moonrise-opt:$it") { isTransitive = false } }
    forgeIntegration("additionalplacements")?.let { compileOnly("maven.modrinth:additional-placements:$it") { isTransitive = false } }
    integration("connectiblechains", "fabric")?.let { compileOnly("maven.modrinth:reconnectible-chains:$it") { isTransitive = false } }
}

loom {
    accessWidenerPath = accessWidener
}
