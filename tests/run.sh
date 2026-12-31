#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077
source tools/setup.sh
: "${GTNH_TEST_SERVER:?Set GTNH_TEST_SERVER to the root of an initialized GTNH 2.8.4 test server}"
src=$GTNH_TEST_SERVER
name=GTNH-RangeControl-1.4.0.jar
test -s "build/$name"
lab=$(mktemp -d build/lab.XXXXXXXX)
server=$lab/server
mkdir "$server"
echo "Isolated test logs in $lab"
cp -a "$src"/{mods,config,scripts,libraries,java9args.txt,eula.txt} "$src"/*.jar "$server/"
if [[ -n "$(find "$server" -type l -print -quit)" ]]; then
    echo "Use a standalone test server directory without symlinks." >&2
    exit 1
fi
cp "build/$name" "$server/mods/"
"$B/javac" --release 8 -proc:none -Xlint:-options -cp "build/$name:$API:$D/*:$libs" -d "$lab/classes" tests/*.java
"$B/java" -cp "$lab/classes:build/$name:$API:$D/*:$libs" rangecontrol.GroupingTest
"$B/jar" cf "$server/mods/rclab.jar" -C "$lab/classes" .
cat > "$server/server.properties" <<'PROPS'
server-ip=127.0.0.1
level-name=lab
level-type=FLAT
spawn-protection=0
view-distance=3
generate-structures=false
enable-rcon=false
enable-query=false
PROPS
touch "$server/test.trigger"
for phase in fresh reload; do
    if [[ $phase == reload ]]; then touch "$server/test.reload"; fi
    timeout 420 bwrap --unshare-all --new-session --die-with-parent --hostname rclab --clearenv \
        --setenv PATH /jdk/bin:/usr/bin --setenv LANG C.UTF-8 --setenv HOME /lab \
        --ro-bind /usr /usr --symlink usr/bin /bin --symlink usr/lib /lib --symlink usr/lib /lib64 \
        --proc /proc --dev /dev --tmpfs /tmp --ro-bind /sys/devices/system/cpu /sys/devices/system/cpu \
        --ro-bind "$(realpath "$B/..")" /jdk --bind "$server" /lab/server --chdir /lab/server \
        /jdk/bin/java -Drc.disposableLab=true -Duser.home=/lab -Xms3G -Xmx6G -XX:+UseG1GC \
        -XX:+UseCompactObjectHeaders -Dfml.readTimeout=180 @java9args.txt \
        -jar lwjgl3ify-forgePatches.jar nogui >"$lab/$phase.log" 2>&1
    grep -E 'RCLAB (设备|batch data sticks OK|reload OK|OK|FAILED)|Caused by: java.lang.AssertionError' "$lab/$phase.log"
    grep -q 'RCLAB OK' "$lab/$phase.log"
done
grep -q 'RCLAB batch data sticks OK' "$lab/fresh.log"
grep -q 'RCLAB reload OK' "$lab/reload.log"
