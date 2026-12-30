# Sourced from build.sh and tests/run.sh in the repository root.
P=${PRISM_HOME:-$HOME/.local/share/PrismLauncher}
D=${GTNH_INSTANCE:-$P/instances/GT_New_Horizons_2.8.4_Java_17-25}/.minecraft/mods
B=${MM_JDK:-$P/java/java-runtime-epsilon}/bin
asm=$(find "$P/libraries/org/ow2/asm" -name '*-9.10.1.jar' | sort | paste -sd:)
libs=$(find "$P/libraries" -name '*.jar' | sort | paste -sd:)
mkdir -p build
API=${MM_API:-build/api.jar}
if [[ -z ${MM_API:-} ]]; then
    version=1.7.10-10.13.4.1614-1.7.10
    client="$P/libraries/com/mojang/minecraft/1.7.10/minecraft-1.7.10-client.jar"
    forge="$P/libraries/net/minecraftforge/forge/$version/forge-$version-universal.jar"
    srg=${MCP_SRG_ZIP:-build/srg.zip}
    if [[ ! -f "$srg" && -z ${MCP_SRG_ZIP:-} ]]; then
        curl -fLsS https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp/1.7.10/mcp-1.7.10-srg.zip -o build/srg.zip.part
        mv build/srg.zip.part "$srg"
    fi
    printf '%s  %s\n' d49df5c445dcf00ada532ab3b0e4283bf4b05ac13f210647658dfd3cec8b34c2 "$srg" | sha256sum -c -
    if [[ ! -s "$API" || tools/SrgHeaders.java -nt "$API" || "$forge" -nt "$API" || "$client" -nt "$API" ]]; then
        unzip -p "$srg" joined.srg >build/joined.srg
        "$B/javac" -proc:none -cp "$asm" -d build tools/SrgHeaders.java
        "$B/java" -cp "build:$asm" SrgHeaders build/joined.srg build/api.jar.tmp "$client" "$forge"
        mv build/api.jar.tmp "$API"
    fi
fi
test -s "$API"
