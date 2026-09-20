#!/bin/sh
set -eu

if [ "$#" -lt 1 ] || [ "$#" -gt 2 ] || [ -z "$1" ]; then
  echo "usage: $0 ClassName[,ClassName...] [compile|reuse]" >&2
  exit 2
fi

module="yudao-module-project/yudao-module-project-biz"
sources="/tmp/project-outsourcing-test-sources.txt"
classpath="/tmp/project-outsourcing-test-classpath.txt"
classes="$1"
compile_mode="${2:-compile}"

if [ "$compile_mode" != "compile" ] && [ "$compile_mode" != "reuse" ]; then
  echo "compile mode must be compile or reuse" >&2
  exit 2
fi

: > "$sources"
old_ifs=$IFS
IFS=','
for class_name in $classes; do
  matches=$(find "$module/src/test/java" -type f -name "$class_name.java")
  count=$(printf '%s\n' "$matches" | sed '/^$/d' | wc -l)
  if [ "$count" -ne 1 ]; then
    echo "expected one source for $class_name, found $count" >&2
    exit 3
  fi
  printf '%s\n' "$matches" >> "$sources"
done
IFS=$old_ifs

case ",$classes," in
  *,ProjectOutsourcingFlowMySqlIT,*)
    integrity_helper="$module/src/test/java/cn/iocoder/yudao/module/project/integration/ProjectOutsourcingDatabaseIntegrityAssertions.java"
    if [ ! -f "$integrity_helper" ]; then
      echo "missing flow integrity helper source: $integrity_helper" >&2
      exit 3
    fi
    printf '%s\n' "$integrity_helper" >> "$sources"
    ;;
esac

case ",$classes," in
  *,ProjectOutsourcingConcurrencyMySqlIT,*)
    case ",$classes," in
      *,ProjectOutsourcingFlowMySqlIT,*) ;;
      *)
        flow_test="$module/src/test/java/cn/iocoder/yudao/module/project/integration/ProjectOutsourcingFlowMySqlIT.java"
        if [ ! -f "$flow_test" ]; then
          echo "missing shared flow test source: $flow_test" >&2
          exit 3
        fi
        printf '%s\n' "$flow_test" >> "$sources"
        ;;
    esac
    lock_probe="$module/src/test/java/cn/iocoder/yudao/module/project/integration/ProjectOutsourcingConcurrencyLockProbe.java"
    if [ ! -f "$lock_probe" ]; then
      echo "missing concurrency lock probe source: $lock_probe" >&2
      exit 3
    fi
    printf '%s\n' "$lock_probe" >> "$sources"
    ;;
esac

if [ "$compile_mode" = "reuse" ]; then
  mvn -q -pl "$module" -DskipTests resources:testResources \
    dependency:build-classpath -Dmdep.includeScope=test -Dmdep.outputFile="$classpath"
else
  mvn -q -pl "$module" -am -Dmaven.test.skip=true install
  mvn -q -pl "$module" -DskipTests resources:testResources \
    dependency:build-classpath -Dmdep.includeScope=test -Dmdep.outputFile="$classpath"
fi

mkdir -p "$module/target/test-classes"
javac -J-Xmx1536m -encoding UTF-8 -source 8 -target 8 \
  -cp "$(cat "$classpath"):$module/target/classes" \
  -d "$module/target/test-classes" @"$sources"

mvn -q -pl "$module" "-Dtest=$classes" \
  -Dsurefire.failIfNoSpecifiedTests=false surefire:test
