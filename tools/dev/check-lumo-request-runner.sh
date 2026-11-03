#!/usr/bin/env bash
# Execute the production lifecycle tests without Android, a browser or cloud requests.
set -euo pipefail
iris_root=$(cd "$(dirname "$0")/../.." && pwd)
if [[ $# -gt 0 ]]; then
  iris_lib=$1
else
  iris_gradle_store=${GRADLE_USER_HOME:-$HOME/.gradle}
  iris_compilers=("$iris_gradle_store"/wrapper/dists/gradle-9.1.0-bin/*/gradle-9.1.0/lib/kotlin-compiler-embeddable-*.jar)
  [[ -f "${iris_compilers[0]}" ]] || { echo 'Run the Gradle wrapper first or pass its lib directory.' >&2; exit 1; }
  iris_lib=$(dirname "${iris_compilers[0]}")
fi
iris_stdl=("$iris_lib"/kotlin-stdlib-*.jar)
iris_coroutines=("$iris_lib"/kotlinx-coroutines-core-jvm-*.jar)
iris_classpath="${iris_stdl[0]}:${iris_coroutines[0]}"
iris_temp=$(mktemp -d)
trap 'rm -rf "$iris_temp"' EXIT
iris_java=${JAVA_HOME:+$JAVA_HOME/bin/}java
"$iris_java" -cp "$iris_lib/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$iris_classpath" \
  -d "$iris_temp/probe.jar" "$iris_root/dicio/app/src/main/kotlin/org/stypox/dicio/iris/lumo/LumoRequestRunner.kt" \
  "$iris_root/dicio/app/src/test/kotlin/org/stypox/dicio/iris/lumo/LumoRequestCases.kt" "$iris_root/tools/dev/LumoRequestProbe.kt"
"$iris_java" -cp "$iris_temp/probe.jar:$iris_classpath" org.stypox.dicio.iris.lumo.LumoRequestProbeKt
